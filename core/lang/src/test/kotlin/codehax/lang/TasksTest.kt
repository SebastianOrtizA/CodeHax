package codehax.lang

import kotlin.test.Test
import kotlin.test.assertEquals

class TasksTest {
    private fun out(source: String): String {
        val result = Hax.run(source.trimIndent())
        assertEquals(null, result.error, "unexpected error")
        return result.output
    }

    private fun code(source: String): ErrorCode =
        Hax.run(source.trimIndent()).error?.code ?: throw AssertionError("expected an error")

    private val work =
        """
        func work(name)
          print(name, 1)
          pause()
          print(name, 2)
          return name
        end
        """.trimIndent()

    private val bank =
        """
        class Account
          balance = 100
        end
        func deposit(account, amount)
          let seen = account.balance
          pause()
          account.balance = seen + amount
        end
        """.trimIndent()

    @Test
    fun aTaskStartsWhenTheOneRunningStopsAndGivesItsResult() {
        val source = "$work\nlet a = task work(\"a\")\nlet b = task work(\"b\")\nprint(\"go\")\nprint(await a, await b)"
        assertEquals("go\na 1\nb 1\na 2\nb 2\na b\n", out(source))
    }

    @Test
    fun tasksNobodyAwaitsStillRunAtTheEnd() {
        assertEquals("end\na 1\na 2\n", out("$work\ntask work(\"a\")\nprint(\"end\")"))
    }

    @Test
    fun aRaceHappensTheSameWayEveryTime() {
        val racing =
            "$bank\nlet a = Account()\nlet x = task deposit(a, 10)\nlet y = task deposit(a, 5)\n" +
                "await x\nawait y\nprint(a.balance)"
        repeat(20) { assertEquals("105\n", out(racing)) }
        val inTurn = "$bank\nlet a = Account()\nawait task deposit(a, 10)\nawait task deposit(a, 5)\nprint(a.balance)"
        assertEquals("115\n", out(inTurn))
    }

    @Test
    fun aLongerPauseEndsLater() {
        val source =
            """
            func say(word, after)
              pause(after)
              print(word)
            end
            task say("slow", 30)
            task say("fast", 10)
            task say("middle", 20)
            """
        assertEquals("fast\nmiddle\nslow\n", out(source))
    }

    @Test
    fun methodsAndCallbacksCanBeTasksAndCanWait() {
        val source =
            """
            class Door
              func open(n)
                pause()
                return n * 2
              end
            end
            let door = Door()
            let jobs = map([1, 2, 3], fn(n) -> task door.open(n))
            print(map(jobs, fn(j) -> await j))
            """
        assertEquals("[2, 4, 6]\n", out(source))
    }

    @Test
    fun anErrorInATaskArrivesWhereItIsAwaited() {
        val source =
            """
            func fail_now()
              throw Error("no")
            end
            let t = task fail_now()
            try
              await t
            catch e
              print("caught", e.message)
            end
            """
        assertEquals("caught no\n", out(source))
        assertEquals(ErrorCode.E_UNCAUGHT, code("func f()\n  throw Error(\"no\")\nend\ntask f()\nprint(1)"))
    }

    @Test
    fun tasksWaitingForEachOtherAreStopped() {
        val source =
            """
            func first()
              await b
            end
            func second()
              await a
            end
            let a = task first()
            let b = task second()
            await a
            """
        assertEquals(ErrorCode.E_TASK_DEADLOCK, code(source))
    }

    @Test
    fun theLimitsStillHoldInATask() {
        assertEquals(ErrorCode.E_STEP_LIMIT, code("func spin()\n  while true do\n  end\nend\nawait task spin()"))
        assertEquals(ErrorCode.E_RECURSION_DEPTH, code("func f()\n  f()\nend\ntask f()"))
        assertEquals(ErrorCode.E_TASK_LIMIT, code("func f()\nend\nrepeat 200 times\n  task f()\nend"))
        // Finished tasks make room for new ones.
        assertEquals("ok\n", out("func f()\nend\nrepeat 300 times\n  await task f()\nend\nprint(\"ok\")"))
    }

    @Test
    fun aRunThatEndsEarlyLeavesNoThreadBehind() {
        repeat(5) { code("$work\ntask work(\"a\")\nawait task work(\"b\")\nprint(1 / 0)") }
        Thread.sleep(200)
        assertEquals(0, Thread.getAllStackTraces().keys.count { it.name == "hax-task" && it.isAlive })
    }

    @Test
    fun onlyACallCanBeATaskAndOnlyATaskAwaited() {
        assertEquals(ErrorCode.E_TASK_NEEDS_CALL, code("let x = 1\nlet t = task x"))
        assertEquals(ErrorCode.E_NOT_A_TASK, code("let x = 1\nawait x"))
        assertEquals(ErrorCode.E_NOT_A_TASK, code("func f(x)\n  await x\nend\nf(1)"))
    }

    @Test
    fun aTaskKnowsWhatItWillGive() {
        val f = "func f(): number\n  return 1\nend"
        assertEquals(ErrorCode.E_WRONG_TYPE, code("$f\nlet t: text = await task f()"))
        assertEquals("1 task\n", out("$f\nlet t: task<number> = task f()\nprint(await t, type(t))"))
    }

    @Test
    fun taskAndAwaitAreStillOrdinaryNames() {
        assertEquals("1 2\n", out("let task = 1\nfunc await(x)\n  return x + 1\nend\nprint(task, await(task))"))
    }

    @Test
    fun aTestBlockWaitsForItsTasks() {
        val report =
            Hax.test(
                "$work\ntest \"both\"\n  task work(\"a\")\n  expect(await task work(\"b\")).toBe(\"b\")\nend",
            )
        assertEquals(null, report.tests.single().error)
        assertEquals("a 1\nb 1\na 2\nb 2\n", report.tests.single().output)
    }

    @Test
    fun theDebuggerFollowsTheCallsOfEachTask() {
        val compiled = Hax.compile("$work\nlet a = task work(\"a\")\nawait a")
        val trace = Hax.trace(compiled.program)
        assertEquals(null, trace.error)
        assertEquals(listOf("", "work(\"a\")"), trace.steps.first { it.calls.size > 1 }.calls)
        assertEquals(listOf(""), trace.steps.last().calls)
    }
}
