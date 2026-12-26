package codehax.tools

import java.io.File
import kotlin.system.exitProcess

/**
 * Stage 0 stub. Stage 3 replaces this with real validation:
 * schema check, reference solution passes, starter fails, hardcoded fake fails,
 * i18n keys complete, then encrypt into content.bin.
 */
fun main(args: Array<String>) {
    val command = args.firstOrNull()
    val dir = args.getOrNull(1)?.let(::File)
    if (command != "validate" || dir == null || !dir.isDirectory) {
        System.err.println("usage: content-compiler validate <content-dir>")
        exitProcess(2)
    }
    val challenges = dir.walkTopDown().count { it.name == "challenge.json" }
    println("Validated $challenges challenge(s) (stub: no checks implemented yet).")
}
