package codehax.lang

import java.util.concurrent.Semaphore

/** A call started with `task`. */
internal class Task(
    /** What it does; null for the program itself. */
    val body: (() -> Any?)?,
) {
    /** Released when it is this task's turn. */
    val turn = Semaphore(0)
    var thread: Thread? = null
    var done = false
    var result: Any? = null
    var error: Throwable? = null

    /** Somebody awaited it, so its error has been seen. */
    var observed = false
    var wakeAt = 0L
    val waiters = mutableListOf<Task>()
}

/** Unwinds a task whose program is over. */
private class Abandoned : Error()

/**
 * Takes turns between tasks in an order that never changes from one run to the next. Exactly one
 * task runs at a time, and it keeps running until it awaits, pauses or ends. Each has a thread
 * only so that it can stop in the middle of its calls and go on later.
 *
 * Everything here is touched only by the running task; passing the turn is what hands it over.
 *
 * @param keep returns what restores the interpreter's state for the task that is about to stop
 */
internal class Scheduler(
    private val limits: RunLimits,
    private val keep: () -> () -> Unit,
    private val begin: () -> Unit,
    private val cancel: () -> Nothing,
) {
    private val main = Task(null)
    private var current = main
    private val ready = ArrayDeque<Task>()
    private val sleeping = mutableListOf<Task>()
    private val started = mutableListOf<Task>()
    private var unfinished = 0

    /** Made-up time: it only moves when every task is waiting for it. */
    private var clock = 0L

    /** The program is waiting for the tasks it did not await. */
    private var draining = false

    /** Something that stops the whole program, raised in a task. */
    private var fatal: Throwable? = null

    @Volatile
    private var closed = false

    val isFull: Boolean get() = unfinished >= limits.maxTasks

    /** Puts a new task in line. It first runs when the current one stops. */
    fun start(body: () -> Any?): Task {
        val task = Task(body)
        unfinished++
        started += task
        ready.addLast(task)
        return task
    }

    /**
     * Gives the others a turn, and comes back once [task] is done.
     * Returns false when that can never happen, because every task is waiting for another.
     */
    fun await(task: Task): Boolean {
        val me = current
        if (task.done) {
            ready.addLast(me)
        } else {
            task.waiters += me
        }
        val next = next()
        if (next == null) {
            task.waiters -= me
            return false
        }
        switchTo(next)
        task.observed = true
        return true
    }

    fun pause(ticks: Long) {
        val me = current
        if (ticks <= 0) {
            ready.addLast(me)
        } else {
            me.wakeAt = clock + ticks
            sleeping += me
        }
        switchTo(requireNotNull(next()))
    }

    /** Lets every task that is left run to its end, then raises the first error nobody awaited. */
    fun drain() {
        check(current === main)
        val next = next()
        if (next != null) {
            draining = true
            switchTo(next)
            draining = false
        }
        started.firstOrNull { it.error != null && !it.observed }?.let { throw it.error!! }
    }

    /** Ends the threads of tasks that never finished. Only the program's own thread calls this. */
    fun close() {
        closed = true
        for (task in started) {
            val thread = task.thread ?: continue
            task.turn.release()
            thread.join(JOIN_MS)
        }
    }

    private fun next(): Task? {
        if (ready.isEmpty() && sleeping.isNotEmpty()) {
            clock = sleeping.minOf { it.wakeAt }
            val due = sleeping.filter { it.wakeAt <= clock }
            sleeping.removeAll(due)
            ready.addAll(due)
        }
        return ready.removeFirstOrNull()
    }

    private fun switchTo(next: Task) {
        val me = current
        if (next === me) return
        val restore = keep()
        resume(next)
        park(me)
        restore()
    }

    private fun resume(task: Task) {
        current = task
        if (task !== main && task.thread == null) {
            task.thread =
                Thread(null, { run(task) }, "hax-task", limits.taskStackBytes).also {
                    it.isDaemon = true
                    it.start()
                }
        }
        task.turn.release()
    }

    private fun park(task: Task) {
        try {
            task.turn.acquire()
        } catch (e: InterruptedException) {
            // Only the program's own thread is interrupted, when it has run out of time.
            closed = true
            cancel()
        }
        if (closed) throw Abandoned()
        if (task === main) fatal?.let { throw it }
    }

    private fun run(task: Task) {
        try {
            task.turn.acquire()
            if (closed) return
            begin()
            task.result = requireNotNull(task.body)()
        } catch (e: Abandoned) {
            return
        } catch (e: HaxException) {
            task.error = e
            if (!e.error.code.isCatchable) fatal = e
        } catch (e: Throwable) {
            // A stack or memory failure: nothing can go on after it.
            task.error = e
            fatal = e
        }
        finish(task)
    }

    private fun finish(task: Task) {
        task.done = true
        unfinished--
        ready.addAll(task.waiters)
        task.waiters.clear()
        if (fatal != null) {
            resume(main)
            return
        }
        // With nothing left to run, the turn goes back to the program, which is draining.
        resume(next() ?: main.also { check(draining) })
    }

    private companion object {
        const val JOIN_MS = 500L
    }
}
