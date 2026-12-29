package codehax.lang

/** What a change to the code came to. */
sealed interface Refactored {
    /**
     * @property places how many names were rewritten by a rename
     * @property takes the parameters of an extracted function
     * @property gives the value an extracted function returns, if any
     * @property forwards the methods an extracted class left behind to pass calls on
     */
    data class Done(
        val files: List<SourceFile>,
        val places: Int = 0,
        val takes: List<String> = emptyList(),
        val gives: String? = null,
        val forwards: Int = 0,
    ) : Refactored

    data class Refused(
        val why: Refusal,
        val names: List<String> = emptyList(),
    ) : Refactored
}

enum class Refusal {
    /** The code has errors, so nothing can be known about it. */
    BROKEN,

    /** Not letters, numbers and `_`. */
    BAD_NAME,

    /** A word of the language or one of its functions. */
    MEANS_SOMETHING,
    TAKEN,

    /** Something outside the code, such as a test, uses the old name. */
    KEPT,
    NOT_IN_FUNCTION,
    HALF_BLOCK,
    HAS_RETURN,
    LEAVES_LOOP,
    TWO_VALUES,
    NOTHING_PICKED,

    /** A method to move uses one that stays. */
    STAYS_BEHIND,

    /** A field would be needed on both sides. */
    SHARED,

    /** A method uses `self` as a whole. */
    WHOLE_SELF,
    HAS_CHILDREN,

    /** The result would not run. */
    WOULD_BREAK,
}

/** A class a new one can be taken out of, with the methods that could move. */
data class ClassOffer(
    val name: String,
    val methods: List<String>,
)

/**
 * Changes to a program that leave what it does alone: renaming, and taking out a function or a class.
 * Lines and offsets are those of [files]; a line counts from 1.
 *
 * @param kept names the program must go on offering, such as those its tests use
 * @param tools the tools the program may import, by name
 */
class Refactoring(
    private val files: List<SourceFile>,
    private val kept: Set<String> = emptySet(),
    private val tools: Map<String, String> = emptyMap(),
) {
    private class File(
        val name: String,
        val source: String,
    ) {
        val lines = source.split('\n')
        private val starts = lines.runningFold(0) { at, line -> at + line.length + 1 }
        val index = NameIndex()
        val tokens: List<Token>
        val ok: Boolean

        init {
            val lexed = Lexer(source, file = name).lex()
            tokens = lexed.tokens
            val parsed = Parser(tokens).also { it.index = index }.parse()
            ok = lexed.errors.isEmpty() && parsed.errors.isEmpty()
        }

        fun offset(token: Token) = starts[token.span.line - 1] + token.span.col - 1
    }

    private val parsed by lazy { files.map { File(it.name, it.source) } }

    private fun file(name: String) = parsed.first { it.name == name }

    private val broken get() = parsed.any { !it.ok }

    // ---- names ------------------------------------------------------------------------------

    /** Where a name comes from: a declaration in some scope, or a member of that name. */
    private data class Binding(
        val text: String,
        val scope: NameIndex.Scope?,
        val file: String?,
    ) {
        val member get() = scope == null
        val local get() = file != null
    }

    private fun declaredAt(
        file: File,
        name: NameIndex.Name,
    ): Binding? {
        val text = name.token.text
        if (name.member) return Binding(text, null, null).takeIf { declaredMember(text) }
        var scope: NameIndex.Scope? = name.scope
        while (scope != null && scope !== file.index.global) {
            val here = scope
            val found =
                file.index.names.any {
                    it.declares &&
                        !it.member &&
                        it.scope === here &&
                        it.token.text == text &&
                        file.offset(it.token) <= file.offset(name.token)
                }
            if (found) return Binding(text, here, file.name)
            scope = here.parent
        }
        // The top level of every file is one place.
        val global =
            parsed.any { other ->
                other.index.names.any {
                    it.declares &&
                        !it.member &&
                        it.scope === other.index.global &&
                        it.token.text == text
                }
            }
        return Binding(text, parsed.first().index.global, null).takeIf { global }
    }

    private fun declaredMember(text: String) =
        parsed.any { file ->
            file.index.names.any {
                it.member &&
                    it.declares &&
                    it.token.text == text
            }
        }

    private fun nameAt(
        file: File,
        offset: Int,
    ): NameIndex.Name? =
        file.index.names.firstOrNull { offset in file.offset(it.token)..file.offset(it.token) + it.token.text.length }

    /** The name at [offset] of [file] that the player could rename, or null. */
    fun nameAt(
        file: String,
        offset: Int,
    ): String? {
        if (broken) return null
        val source = file(file)
        val name = nameAt(source, offset) ?: return null
        return name.token.text.takeIf { declaredAt(source, name) != null }
    }

    private fun refusedName(to: String): Refactored.Refused? {
        val lexed = Lexer(to).lex()
        val words = lexed.tokens.filter { it.type != TokenType.NEWLINE && it.type != TokenType.EOF }
        return when {
            to in Hax.builtinNames || words.singleOrNull()?.let { Keywords.isKeyword(it.type) } == true ->
                Refactored.Refused(Refusal.MEANS_SOMETHING, listOf(to))
            lexed.errors.isNotEmpty() || words.singleOrNull()?.type != TokenType.IDENT || words.single().text != to ->
                Refactored.Refused(Refusal.BAD_NAME)
            to in tools.keys || parsed.any { file -> file.index.names.any { it.token.text == to } } ->
                Refactored.Refused(Refusal.TAKEN, listOf(to))
            else -> null
        }
    }

    /** Renames what is at [offset] of [file] everywhere it is meant, in every file. */
    fun rename(
        file: String,
        offset: Int,
        to: String,
    ): Refactored {
        if (broken) return Refactored.Refused(Refusal.BROKEN)
        val source = file(file)
        val picked = nameAt(source, offset) ?: return Refactored.Refused(Refusal.NOTHING_PICKED)
        val binding = declaredAt(source, picked) ?: return Refactored.Refused(Refusal.NOTHING_PICKED)
        refusedName(to)?.let { return it }
        if (!binding.local && binding.text in kept) return Refactored.Refused(Refusal.KEPT, listOf(binding.text))
        var places = 0
        val changed =
            parsed.map { one ->
                val hits =
                    one.index.names
                        .filter { it.token.text == binding.text && declaredAt(one, it) == binding }
                        .map { one.offset(it.token) }
                        .distinct()
                        .sortedDescending()
                places += hits.size
                val text = StringBuilder(one.source)
                hits.forEach { text.replace(it, it + binding.text.length, to) }
                SourceFile(one.name, text.toString())
            }
        return checked(Refactored.Done(changed, places = places))
    }

    /** The change, unless it leaves the program with more wrong than it had. */
    private fun checked(done: Refactored.Done): Refactored {
        fun errors(program: List<SourceFile>) = Hax.compile(program, CompileOptions(tools = tools)).errors.size
        return if (errors(done.files) > errors(files)) Refactored.Refused(Refusal.WOULD_BREAK) else done
    }

    // ---- extract function -------------------------------------------------------------------

    private fun code(line: String) = line.isNotBlank() && !line.trimStart().startsWith("#")

    /** The line a declaration starts on, counting the comments written just above it. */
    private fun File.withComments(line: Int): Int {
        var at = line
        while (at > 1 && lines[at - 2].trimStart().startsWith("#")) at--
        return at
    }

    /**
     * Moves lines [first] to [last] of [file] into a new function called [name]. Inside a method that
     * uses `self` the new one is a private method of the same class.
     */
    fun extractFunction(
        file: String,
        first: Int,
        last: Int,
        name: String,
    ): Refactored {
        if (broken) return Refactored.Refused(Refusal.BROKEN)
        val source = file(file)
        var from = first.coerceIn(1, source.lines.size)
        var to = last.coerceIn(from, source.lines.size)
        while (from < to && !code(source.lines[from - 1])) from++
        while (to > from && !code(source.lines[to - 1])) to--
        val statements = source.index.statements
        val wanted = (from..to).filter { code(source.lines[it - 1]) }
        if (wanted.isEmpty()) return Refactored.Refused(Refusal.NOTHING_PICKED)
        val picked =
            statements
                .filter { it.first.span.line >= from && it.last.span.line <= to }
                .groupBy { it.block }
                .toSortedMap()
                .values
                .firstOrNull { run -> wanted.all { line -> run.any { line in it.first.span.line..it.last.span.line } } }
        if (picked == null) {
            val header = wanted.any { line -> source.tokens.any { it.span.line == line && it.type in DECLARATIONS } }
            return Refactored.Refused(if (header) Refusal.NOT_IN_FUNCTION else Refusal.HALF_BLOCK)
        }
        val top =
            statements.firstOrNull {
                it.block == 0 && from > it.first.span.line && to < it.last.span.line
            } ?: return Refactored.Refused(Refusal.NOT_IN_FUNCTION)
        val method =
            when (top.stmt) {
                is FuncDecl -> null
                is ClassDecl ->
                    source.index.members.firstOrNull {
                        it.method && from > it.first.span.line && to < it.last.span.line
                    }
                        ?: return Refactored.Refused(Refusal.NOT_IN_FUNCTION)
                else -> return Refactored.Refused(Refusal.NOT_IN_FUNCTION)
            }
        if (picked.any { it.block == 0 }) return Refactored.Refused(Refusal.NOT_IN_FUNCTION)
        leaving(statements, from, to)?.let { return Refactored.Refused(it) }
        refusedName(name)?.let { return it }

        val inside = from..to
        val names = source.index.names.filter { !it.member }
        val bound = names.associateWith { declaredAt(source, it) }
        val declarations =
            names.filter { it.declares && bound[it]?.local == true }.associateBy { bound.getValue(it)!! }

        fun declaredInside(binding: Binding) =
            declarations[binding]
                ?.token
                ?.span
                ?.line
                ?.let { it in inside } == true
        val used = names.filter { it.token.span.line in inside && bound[it]?.local == true }
        val takes =
            used
                .map { bound.getValue(it)!! }
                .filter { !declaredInside(it) }
                .distinct()
                .sortedBy { source.offset(declarations.getValue(it).token) }
        val loop =
            statements
                .filter { it.stmt.isLoop && it.first.span.line < from && it.last.span.line > to }
                .minByOrNull { it.first.span.line }

        fun NameIndex.Statement?.holds(line: Int) = this != null && line in this.first.span.line..this.last.span.line

        fun neededAfter(binding: Binding) =
            names.any { use ->
                val line = use.token.span.line
                !use.declares &&
                    bound[use] == binding &&
                    (line > to || (line !in inside && loop.holds(line)))
            }
        val made =
            used.filter { it.declares }.map { bound.getValue(it)!! }.filter(::neededAfter)
        val changed = used.filter { it.assigned }.map { bound.getValue(it)!! }.filter { it in takes && neededAfter(it) }
        val results = (made + changed).distinct()
        if (results.size > 1) return Refactored.Refused(Refusal.TWO_VALUES, results.map { it.text })
        val gives = results.singleOrNull()?.text

        val selfish =
            source.tokens.any { it.span.line in inside && (it.type == TokenType.SELF || it.type == TokenType.SUPER) }
        val inClass = method != null && selfish
        val params = takes.map { it.text }
        val call = (if (inClass) "self." else "") + "$name(${params.joinToString(", ")})"
        val body = source.lines.subList(from - 1, to)
        val indent = body.filter { it.isNotBlank() }.minOf { it.length - it.trimStart().length }
        val replaced =
            " ".repeat(indent) +
                when {
                    gives == null -> call
                    made.any { it.text == gives } -> "let $gives = $call"
                    else -> "$gives = $call"
                }
        val margin = if (inClass) "  " else ""
        val function =
            buildList {
                add("$margin${if (inClass) "private " else ""}func $name(${params.joinToString(", ")})")
                body.forEach { add(if (it.isBlank()) "" else "$margin  ${it.drop(indent)}") }
                if (gives != null) add("$margin  return $gives")
                add("${margin}end")
                add("")
            }
        val before = source.withComments(if (inClass) method!!.first.span.line else top.first.span.line)
        val lines =
            source.lines.subList(0, before - 1) + function +
                source.lines.subList(before - 1, from - 1) + replaced + source.lines.drop(to)
        val program =
            files.map { if (it.name == file) SourceFile(file, lines.joinToString("\n")) else it }
        return checked(Refactored.Done(program, takes = params, gives = gives))
    }

    /** Why the picked lines cannot run somewhere else: they would end the function or a loop outside them. */
    private fun leaving(
        statements: List<NameIndex.Statement>,
        from: Int,
        to: Int,
    ): Refusal? {
        val picked = statements.filter { it.first.span.line >= from && it.last.span.line <= to }
        val lambdas = picked.minOfOrNull { it.lambdas } ?: 0
        val own = picked.filter { it.lambdas == lambdas }
        if (own.any { it.stmt is Return }) return Refusal.HAS_RETURN
        val jumps = own.filter { it.stmt is Break || it.stmt is Continue }
        val loops = picked.filter { it.stmt.isLoop }
        val escapes =
            jumps.any { jump -> loops.none { jump.first.span.line in it.first.span.line..it.last.span.line } }
        return Refusal.LEAVES_LOOP.takeIf { escapes }
    }

    private val Stmt.isLoop get() = this is While || this is ForIn || this is ForRange || this is Repeat

    // ---- extract class ----------------------------------------------------------------------

    /** The class whose `class` line, or a field of whose, is [line] of [file]. */
    fun classAt(
        file: String,
        line: Int,
    ): ClassOffer? {
        if (broken) return null
        val source = file(file)
        val found =
            source.index.statements.firstOrNull { statement ->
                val stmt = statement.stmt
                stmt is ClassDecl &&
                    !stmt.isRecord &&
                    (line == stmt.span.line || stmt.fields.any { it.span.line == line })
            } ?: return null
        val decl = found.stmt as ClassDecl
        return ClassOffer(decl.name, decl.methods.map { it.function.name }).takeIf { it.methods.isNotEmpty() }
    }

    /**
     * Moves [methods] of the class [from], with the fields only they use, into a new class [name].
     * The old class holds one of the new and passes on the calls it may still get.
     */
    fun extractClass(
        file: String,
        from: String,
        methods: Set<String>,
        name: String,
    ): Refactored {
        if (broken) return Refactored.Refused(Refusal.BROKEN)
        val source = file(file)
        val statement = source.index.statements.first { (it.stmt as? ClassDecl)?.name == from }
        val decl = statement.stmt as ClassDecl
        val members = source.index.members.filter { it.owner == from }
        val moved = members.filter { it.method && it.name in methods }
        if (moved.isEmpty()) return Refactored.Refused(Refusal.NOTHING_PICKED)
        val classes = parsed.flatMap { one -> one.index.statements.mapNotNull { it.stmt as? ClassDecl } }
        if (classes.any { it.superclass?.name == from }) return Refactored.Refused(Refusal.HAS_CHILDREN)

        val fields = decl.fields.map { it.name }.toSet()
        val own = members.filter { it.method }.map { it.name }.toSet()
        val taken = mutableSetOf<String>()
        for (method in moved) {
            val tokens = source.tokens.filter { it.span.line in method.first.span.line..method.last.span.line }
            tokens.forEachIndexed { at, token ->
                if (token.type ==
                    TokenType.SUPER
                ) {
                    return Refactored.Refused(Refusal.STAYS_BEHIND, listOf(method.name, "super"))
                }
                if (token.type != TokenType.SELF) return@forEachIndexed
                if (tokens[at + 1].type !=
                    TokenType.DOT
                ) {
                    return Refactored.Refused(Refusal.WHOLE_SELF, listOf(method.name))
                }
                val used = tokens[at + 2].text
                when {
                    used in fields -> taken += used
                    used !in own || used !in methods ->
                        return Refactored.Refused(Refusal.STAYS_BEHIND, listOf(method.name, used))
                }
            }
        }
        val movedLines = moved.map { it.first.span.line..it.last.span.line }

        /** Uses of [member] by name anywhere but the methods that move. */
        fun usedOutside(member: String) =
            parsed.any { one ->
                one.index.names.any { use ->
                    use.member &&
                        !use.declares &&
                        use.token.text == member &&
                        (one !== source || movedLines.none { use.token.span.line in it })
                }
            }
        taken.firstOrNull(::usedOutside)?.let { field ->
            val mover = moved.first { method -> uses(source, method, field) }
            val other =
                members.firstOrNull { it !in moved && it.name != field && uses(source, it, field) }?.name
            return Refactored.Refused(Refusal.SHARED, listOfNotNull(mover.name, other ?: field, field))
        }
        refusedName(name)?.let { return it }
        val holder =
            name.replaceFirstChar { it.lowercase() }.let { if (it == name) "${it}Part" else it }
        refusedName(holder)?.let { return it }

        val required =
            parsed.any { one ->
                one.index.statements.any { statement ->
                    (statement.stmt as? InterfaceDecl)?.methods?.any { it.name in methods } == true
                }
            }
        val forwarded =
            moved.filter { method ->
                val calledWithin = moved.any { it != method && uses(source, it, method.name) }
                val calledStaying = usedOutside(method.name)
                if (method.private) {
                    calledStaying
                } else {
                    calledStaying ||
                        !calledWithin ||
                        method.name in kept ||
                        (required && decl.interfaces.isNotEmpty()) ||
                        decl.superclass != null
                }
            }

        fun block(member: NameIndex.Member) = source.withComments(member.first.span.line)..member.last.span.line

        fun reindented(range: IntRange): List<String> {
            val lines = source.lines.subList(range.first - 1, range.last)
            val indent = lines.filter { it.isNotBlank() }.minOf { it.length - it.trimStart().length }
            return lines.map { if (it.isBlank()) "" else "  ${it.drop(indent)}" }
        }
        val takenMembers = members.filter { !it.method && it.name in taken }
        val fresh =
            buildList {
                add("class $name")
                takenMembers.forEach { addAll(reindented(block(it))) }
                moved.forEachIndexed { at, method ->
                    if (at > 0 || takenMembers.isNotEmpty()) add("")
                    val lines = reindented(block(method))
                    // What is passed on to must be reachable.
                    addAll(if (method in forwarded) lines.map { it.replace(PRIVATE_FUNC, "$1func ") } else lines)
                }
                add("end")
                add("")
            }
        val end = statement.last.span.line
        val gone = (moved + takenMembers).flatMap { block(it).toList() }.toSet()
        val staying = members.filter { !it.method && it.name !in taken }
        val holderAfter = staying.maxOfOrNull { it.last.span.line } ?: decl.span.line
        val stays =
            buildList {
                for (line in decl.span.line until end) {
                    if (line !in gone) add(source.lines[line - 1])
                    if (line == holderAfter) {
                        add("  private $holder = $name()")
                        if (code(source.lines[line])) add("")
                    }
                }
                forwarded.forEach { method ->
                    val header = source.lines[method.first.span.line - 1].trim()
                    val params =
                        decl.methods
                            .first { it.function.name == method.name }
                            .function.params
                    add("")
                    add("  $header")
                    add("    return self.$holder.${method.name}(${params.joinToString(", ")})")
                    add("  end")
                }
                add(source.lines[end - 1])
            }.tidied()
        val start = source.withComments(decl.span.line)
        val lines =
            source.lines.subList(0, start - 1) + fresh +
                source.lines.subList(start - 1, decl.span.line - 1) + stays + source.lines.drop(end)
        val program =
            files.map { if (it.name == file) SourceFile(file, lines.joinToString("\n")) else it }
        return checked(Refactored.Done(program, forwards = forwarded.size))
    }

    private fun uses(
        file: File,
        member: NameIndex.Member,
        name: String,
    ) = file.index.names.any {
        it.member &&
            !it.declares &&
            it.token.text == name &&
            it.token.span.line in member.first.span.line..member.last.span.line
    }

    /** Without the gaps that taking members out leaves: no two blank lines, and none before the last `end`. */
    private fun List<String>.tidied(): List<String> {
        val single = filterIndexed { at, line -> line.isNotBlank() || at == 0 || this[at - 1].isNotBlank() }
        return single.filterIndexed { at, line -> line.isNotBlank() || at != single.lastIndex - 1 }
    }

    private companion object {
        val DECLARATIONS = setOf(TokenType.FUNC, TokenType.CLASS, TokenType.INIT, TokenType.INTERFACE)
        val PRIVATE_FUNC = Regex("""^(\s*)private\s+func\s""")
    }
}
