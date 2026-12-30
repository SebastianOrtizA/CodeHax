package codehax.judge

import codehax.content.Challenge
import codehax.content.Contract
import codehax.content.Localized
import codehax.content.TestCase
import codehax.lang.ClassDecl
import codehax.lang.CompileOptions
import codehax.lang.CompileResult
import codehax.lang.EnumDecl
import codehax.lang.ErrorCode
import codehax.lang.FuncDecl
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.InterfaceDecl
import codehax.lang.Let
import codehax.lang.Program
import codehax.lang.SourceFile
import codehax.lang.Span
import codehax.lang.Stmt
import codehax.lang.TestBlock

/** The file name the code of an extension test is compiled under. */
private const val INJECTED_FILE = "<extension>"

/** The built-in the scripts check with. A player's own `expect` would let every test pass. */
internal const val EXPECT = "expect"

/** The variable a contract script finds the object to check in. */
private const val SUBJECT = "subject"

/**
 * Judges api challenges: each test is a Hax script, written by the challenge author, that uses the
 * player's classes and functions and checks them with `expect`. The script runs as a `test` block
 * of its own, so its variables cannot clash with the player's and no test affects another.
 * Extension tests also add code of their own to the program, and contracts are checked against every
 * class of their base type, both on "Submit" only.
 */
class ApiJudge(challenge: Challenge) : Judge(challenge) {
    /** Names the player cannot declare, because the tests declare or rely on them. */
    private val reserved: Set<String> by lazy {
        // The injected code uses the player's names, so it does not compile alone, but it parses.
        val injected = challenge.extensionTests.flatMap { Hax.compile(it.inject).program.body }
        val names = injected.mapNotNullTo(mutableSetOf(EXPECT)) { declaredName(it) }
        if (challenge.contracts.isNotEmpty()) names += SUBJECT
        names
    }

    override fun reject(program: Program): List<HaxError> =
        program.body.mapNotNull { stmt ->
            declaredName(stmt)
                ?.takeIf { it in reserved }
                ?.let { HaxError(ErrorCode.E_NAME_RESERVED, stmt.span, mapOf("name" to it)) }
        }

    private fun declaredName(stmt: Stmt) =
        when (stmt) {
            is Let -> stmt.name
            is FuncDecl -> stmt.name
            is ClassDecl -> stmt.name
            is InterfaceDecl -> stmt.name
            is EnumDecl -> stmt.name
            else -> null
        }

    override fun tests(
        player: List<SourceFile>,
        program: Program,
        submit: Boolean,
        seed: Long,
    ): List<Test> {
        fun of(
            kind: TestKind,
            tests: List<TestCase>,
        ) = tests.mapIndexed { i, test ->
            Test(kind, i + 1, test.category) { runScript(player, kind, i + 1, test) }
        }
        val visible = of(TestKind.VISIBLE, challenge.visibleTests)
        if (!submit) return visible
        val extensions =
            challenge.extensionTests.mapIndexed { i, extension ->
                Test(TestKind.EXTENSION, i + 1, extension.category) {
                    val injected = SourceFile(INJECTED_FILE, extension.inject)
                    val test = TestCase(script = extension.script, category = extension.category)
                    runScript(player, TestKind.EXTENSION, i + 1, test, listOf(injected))
                }
            }
        return visible + of(TestKind.HIDDEN, challenge.hiddenTests) + extensions + contractTests(player, program)
    }

    private fun contractTests(
        player: List<SourceFile>,
        program: Program,
    ): List<Test> {
        val classes = program.body.filterIsInstance<ClassDecl>().associateBy { it.name }
        val subjects =
            challenge.contracts.flatMap { contract ->
                classes.values.filter { isA(it, contract.of, classes) }.map { contract to it }
            }
        return subjects.mapIndexed { i, (contract, cls) ->
            // The class's name is the player's own, so it can be shown where test data cannot.
            val category = Localized(cls.name, cls.name)
            Test(TestKind.CONTRACT, i + 1, category) {
                runContract(player, i + 1, contract, cls, classes, category).copy(base = contract.of)
            }
        }
    }

    /** Whether [cls] is [base] itself, extends it or implements it, however far up. */
    private fun isA(
        cls: ClassDecl,
        base: String,
        classes: Map<String, ClassDecl>,
    ): Boolean =
        cls.name == base ||
            cls.interfaces.any { it.name == base } ||
            cls.superclass?.let { classes[it.name] }?.let { isA(it, base, classes) } == true

    private fun runContract(
        player: List<SourceFile>,
        number: Int,
        contract: Contract,
        cls: ClassDecl,
        classes: Map<String, ClassDecl>,
        category: Localized,
    ): CaseResult {
        // A class without an `init` of its own is built with its parent's.
        val init =
            generateSequence(
                cls,
            ) { c -> c.superclass?.let { classes[it.name] } }.firstNotNullOfOrNull { it.init }
        // A record has no `init`: it is given its fields.
        val arity = if (cls.isRecord) cls.fields.size else init?.params?.size ?: 0
        if (arity > contract.args.size) {
            return CaseResult(TestKind.CONTRACT, number, false, 0, category, ErrorCode.E_WRONG_ARG_COUNT)
        }
        val build = "let $SUBJECT = ${cls.name}(${contract.args.take(arity).joinToString()})"
        val test = TestCase(script = "$build\n${contract.script}", category = category)
        return runScript(player, TestKind.CONTRACT, number, test)
    }

    override fun traceVisible(
        player: List<SourceFile>,
        program: Program,
        number: Int,
        describe: (HaxError) -> String,
    ): Traced? {
        val test = challenge.visibleTests.getOrNull(number - 1) ?: return null
        val script = requireNotNull(test.script) { "an api test needs a script" }
        val compiled = compileScript(player, script)
        if (compiled.errors.isNotEmpty()) return null
        val body = own(compiled.program)
        val block = body.filterIsInstance<TestBlock>().single()
        val trace = Hax.trace(Program(body), test = block, limits = limits(player.size), describe = describe)
        val steps = trace.steps.map { if (it.file == SCRIPT_FILE) it.copy(line = it.line - 1) else it }
        return Traced(
            runScript(player, TestKind.VISIBLE, number, test),
            trace.copy(steps = steps, error = trace.error?.let { it.copy(span = authorSpan(it.span)) }),
            SourceFile(SCRIPT_FILE, script),
        )
    }

    /** The player's program with a test's [script] run as a `test` block. */
    private fun compileScript(
        player: List<SourceFile>,
        script: String,
        injected: List<SourceFile> = emptyList(),
    ): CompileResult {
        val wrapped = SourceFile(SCRIPT_FILE, "test \"script\"\n$script\nend")
        // Bans apply to the player only, who was already compiled with them: scripts may use any built-in.
        return Hax.compile(
            player + injected + wrapped,
            CompileOptions(tools = options().tools, hostFiles = setOf(SCRIPT_FILE, INJECTED_FILE)),
        )
    }

    /** The player's own `test` blocks are not part of the challenge. */
    private fun own(program: Program) = program.body.filter { it !is TestBlock || it.span.file == SCRIPT_FILE }

    private fun runScript(
        player: List<SourceFile>,
        kind: TestKind,
        number: Int,
        test: TestCase,
        injected: List<SourceFile> = emptyList(),
    ): CaseResult {
        val script = requireNotNull(test.script) { "an api test needs a script" }
        val compiled = compileScript(player, script, injected)
        var steps = 0L
        var output = ""
        var error = compiled.errors.firstOrNull()
        if (error == null) {
            val result = Hax.runTests(Program(own(compiled.program)), limits(player.size)).tests.single()
            steps = result.steps
            output = result.output
            error = result.error
        }
        val details =
            if (kind != TestKind.VISIBLE) {
                null
            } else {
                Details(
                    args = script,
                    expected = error?.args?.get("expected").orEmpty(),
                    actual = error?.args?.get("actual"),
                    output = output,
                    error = error?.copy(span = authorSpan(error.span)),
                    scriptLine = error?.span?.takeIf { it.file == SCRIPT_FILE }?.let { authorSpan(it).line },
                )
            }
        return CaseResult(kind, number, error == null, steps, test.category, error?.code, details)
    }

    /** Positions inside a script are reported as the author wrote it, without the line that wraps it. */
    private fun authorSpan(span: Span) = if (span.file == SCRIPT_FILE) span.copy(line = span.line - 1) else span
}
