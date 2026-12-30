package codehax.lang

/** Resource budget for one run. Everything a player program can consume is capped here. */
data class RunLimits(
    /** Every statement, loop iteration and call counts as a step. */
    val maxSteps: Long = 1_000_000,
    val maxCallDepth: Int = 256,
    val maxCollectionSize: Int = 100_000,
    val maxTextLength: Int = 100_000,
    val maxOutputChars: Int = 64 * 1024,
    val maxOutputLines: Int = 10_000,
    val timeoutMs: Long = 2_000,
    /** Stack size of the thread the program runs on. */
    val stackBytes: Long = 16L * 1024 * 1024,
    /** Tasks that may be unfinished at once. Each has a thread of its own. */
    val maxTasks: Int = 100,
    val taskStackBytes: Long = 2L * 1024 * 1024,
) {
    companion object {
        /** The default budget for a program of [count] files: multi-file programs get more time. */
        fun forFiles(count: Int): RunLimits = if (count > 1) RunLimits(timeoutMs = 5_000) else RunLimits()
    }
}
