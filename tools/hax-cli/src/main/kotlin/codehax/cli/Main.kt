package codehax.cli

import codehax.i18n.Messages
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.RunLimits
import codehax.lang.SourceFile
import java.io.File
import java.util.Locale
import kotlin.system.exitProcess

private const val USAGE =
    """usage: hax run <file.hax>... [--lang en|es] [--steps]
       hax test <file.hax>... [--lang en|es]

`run` runs a Hax program. Output goes to stdout, errors to stderr (exit code 1).
`test` runs its `test` blocks and exits with code 1 unless every one passes.
Several files make one program; top-level code runs in the order they are listed."""

private class Arguments(
    val command: String,
    val files: List<File>,
    val locale: Locale,
    val showSteps: Boolean,
)

private fun usageError(message: String): Nothing {
    System.err.println(message)
    exitProcess(2)
}

private fun parseArguments(args: Array<String>): Arguments {
    val command = args.firstOrNull()?.takeIf { it == "run" || it == "test" } ?: usageError(USAGE)
    var language = "en"
    var showSteps = false
    val files = mutableListOf<File>()
    val rest = args.drop(1).iterator()
    while (rest.hasNext()) {
        when (val arg = rest.next()) {
            "--lang" -> language = if (rest.hasNext()) rest.next() else usageError(USAGE)
            "--steps" -> showSteps = true
            else -> files += File(arg)
        }
    }
    if (files.isEmpty()) usageError(USAGE)
    files.firstOrNull { !it.isFile }?.let { usageError("hax: cannot read ${it.path}") }
    // Errors say which file they are in by name, so names must be different.
    if (files.map { it.name }.distinct().size != files.size) usageError("hax: two files have the same name")
    return Arguments(command, files, Locale.forLanguageTag(language), showSteps)
}

fun main(args: Array<String>) {
    val arguments = parseArguments(args)
    val locale = arguments.locale
    val sources = arguments.files.map { SourceFile(it.name, it.readText()) }
    val limits = RunLimits.forFiles(sources.size)
    val describe = { error: HaxError -> describe(sources, error, locale) }

    val compiled = Hax.compile(sources)
    if (!compiled.ok) {
        compiled.errors.forEach { System.err.println(describe(it)) }
        exitProcess(1)
    }
    // `catch e` then shows e.message in the player's language.
    val message = { error: HaxError -> Messages.format(error, locale) }
    if (arguments.command == "test") {
        val report = Hax.runTests(compiled.program, limits, message)
        for (test in report.tests) {
            println("${if (test.passed) "PASS" else "FAIL"}  ${test.name}")
            print(test.output)
            test.error?.let { println(describe(it)) }
        }
        println("${report.tests.count { it.passed }}/${report.tests.size}")
        exitProcess(if (report.passed) 0 else 1)
    }
    val result = Hax.execute(compiled.program, limits = limits, describe = message)
    print(result.output)
    System.out.flush()
    if (arguments.showSteps) System.err.println("steps: ${result.steps}")
    result.error?.let {
        System.err.println(describe(it))
        exitProcess(1)
    }
}

/** `file:line:col: message`, then the source line with a caret under the problem. */
private fun describe(
    sources: List<SourceFile>,
    error: HaxError,
    locale: Locale,
): String {
    // Errors with no position of their own, such as a timeout, are shown against the first file.
    val source = sources.firstOrNull { it.name == error.span.file } ?: sources.first()
    val line = source.source.lines().getOrNull(error.span.line - 1)
    val header = "${source.name}:${error.span.line}:${error.span.col}: ${Messages.format(error, locale)}"
    if (line == null) return header
    val caret = " ".repeat(maxOf(0, error.span.col - 1)) + "^".repeat(maxOf(1, error.span.length))
    return "$header\n  $line\n  $caret"
}
