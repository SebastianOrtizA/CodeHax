package codehax.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

private const val LIMIT = 8

/**
 * Something that would finish the name being typed.
 *
 * @property call it is called, so brackets go after it
 * @property takesArguments the cursor waits between those brackets
 * @property keyword a word of the language, which goes in as the word keys put it in
 */
data class Suggestion(
    val name: String,
    val call: Boolean = false,
    val takesArguments: Boolean = false,
    val keyword: Boolean = false,
) {
    val label: String get() = if (call) "$name()" else name
}

/** @property typed the part of the name that is already there */
data class Completion(
    val typed: String,
    val suggestions: List<Suggestion>,
)

private const val NAME = """[\p{L}_][\p{L}\p{N}_]*"""
private val WHOLE_NAME = Regex(NAME)
private val DOTTED = Regex("""($NAME|\))\.(($NAME)?)$""")
private val TYPED = Regex("""(?<![\p{L}\p{N}_.])$NAME$""")
private val SpanKind.isQuoted: Boolean get() = this == SpanKind.TEXT || this == SpanKind.COMMENT
private val LET = Regex("""\blet\s+($NAME)(?:\s*:\s*[^=]+)?(?:\s*=\s*($NAME)\()?""")
private val LOOP = Regex("""\b(?:for|catch)\s+($NAME)""")
private val FUNCTION = Regex("""^(private\s+)?func\s+($NAME)\s*(?:<[^>]*>)?\s*\(([^)]*)""")
private val PARAMETERS = Regex("""(?:\bfunc\s+$NAME(?:\s*<[^>]*>)?|\bfn|^init)\s*\(([^)]*)""")
private val CLASS = Regex("""^(?:class|interface|record|enum)\s+($NAME)(?:\s*<[^>]*>)?(?:\s+extends\s+($NAME))?""")
private val FIELD = Regex("""^(private\s+)?($NAME)\s*(?::[^=]+)?(?:=.*)?$""")
private val SELF_FIELD = Regex("""\bself\.($NAME)\s*=[^=]""")
private val INIT = Regex("""^init\s*\(([^)]*)""")
private val IMPORTED = Regex("""^import\s+($NAME)""")
private val NOT_A_FIELD = setOf("end", "init", "else", "try", "break", "continue", "return")
private val MATCHERS = listOf("toBe", "toBeNear", "toContain", "toThrow")

private class Member(
    val suggestion: Suggestion,
    val private: Boolean,
)

private class Type(
    val name: String,
    var parent: String? = null,
    val members: LinkedHashMap<String, Member> = LinkedHashMap(),
    var initTakesArguments: Boolean = false,
) {
    var isRecord = false
    var isEnum = false
}

/** The names a program declares. Read line by line, so that it works while the code is half written. */
private class Names {
    val variables = LinkedHashSet<String>()
    val functions = LinkedHashMap<String, Suggestion>()
    val types = LinkedHashMap<String, Type>()
    val errors = mutableSetOf<String>()

    /** What each variable was made with: `let cell = Cell(3)`. */
    val made = mutableMapOf<String, String>()

    fun read(source: String) {
        val open = ArrayDeque<Type?>()
        source.split('\n').forEach { line ->
            val code = bare(line)
            val inside = open.lastOrNull()
            val within = open.lastOrNull { it != null }
            declarations(code, within)
            if (inside != null) member(inside, code)
            val type = CLASS.find(code)?.let { declare(it.groupValues[1], it.groupValues[2]) }
            if (type != null && code.startsWith("record")) type.isRecord = true
            if (type != null && code.startsWith("enum")) {
                type.isEnum = true
                type.members["values"] = Member(Suggestion("values"), private = false)
            }
            // An interface only lists its methods: they have no `end`.
            val signature = inside != null && code.startsWith("func") && inside.name in interfaces
            if (type != null && code.startsWith("interface")) interfaces += type.name
            when {
                !signature && opensBlock(line) -> open.addLast(type)
                code == "end" -> open.removeLastOrNull()
            }
        }
    }

    private val interfaces = mutableSetOf<String>()

    private fun declare(
        name: String,
        parent: String,
    ) = types.getOrPut(name) { Type(name) }.also { it.parent = parent.ifEmpty { null } }

    private fun declarations(
        code: String,
        within: Type?,
    ) {
        LET.findAll(code).forEach {
            variables += it.groupValues[1]
            if (it.groupValues[2].isNotEmpty()) made[it.groupValues[1]] = it.groupValues[2]
        }
        LOOP.findAll(code).forEach {
            variables += it.groupValues[1]
            if (it.value.startsWith("catch")) errors += it.groupValues[1]
        }
        PARAMETERS.findAll(code).forEach { match ->
            match.groupValues[1].split(',').forEach { parameter ->
                val name = parameter.substringBefore(':').trim()
                if (name.isEmpty()) return@forEach
                variables += name
                val type = parameter.substringAfter(':', "").trim()
                if (type.isNotEmpty()) made[name] = type
            }
        }
        INIT.find(code)?.let { within?.initTakesArguments = it.groupValues[1].isNotBlank() }
        IMPORTED.find(code)?.let {
            val name = it.groupValues[1]
            functions[name] = Suggestion(name, call = true, takesArguments = true)
        }
        SELF_FIELD.findAll(code).forEach {
            val name = it.groupValues[1]
            within?.members?.getOrPut(name) { Member(Suggestion(name), private = false) }
        }
        if (within == null) {
            FUNCTION.find(code)?.let {
                functions[it.groupValues[2]] = method(it.groupValues[2], it.groupValues[3])
            }
        }
    }

    private fun member(
        type: Type,
        code: String,
    ) {
        val function = FUNCTION.find(code)
        if (function != null) {
            val name = function.groupValues[2]
            type.members[name] = Member(method(name, function.groupValues[3]), function.groupValues[1].isNotEmpty())
            return
        }
        if (type.isEnum) {
            values(type, code)
            return
        }
        val field = FIELD.find(code) ?: return
        val name = field.groupValues[2]
        if (name !in NOT_A_FIELD) {
            type.members[name] = Member(Suggestion(name), field.groupValues[1].isNotEmpty())
            // A record is created with its fields.
            if (type.isRecord) type.initTakesArguments = true
        }
    }

    /** The values of an enum, one or several to a line. */
    private fun values(
        type: Type,
        code: String,
    ) {
        code
            .split(',')
            .map { it.trim() }
            .filter { it != "end" && WHOLE_NAME.matches(it) }
            .forEach { type.members[it] = Member(Suggestion(it), private = false) }
    }

    private fun method(
        name: String,
        parameters: String,
    ) = Suggestion(name, call = true, takesArguments = parameters.isNotBlank())

    /** The members of [type] and of those it extends. */
    fun members(
        type: Type,
        withPrivate: Boolean,
    ): List<Suggestion> =
        generateSequence(type) { it.parent?.let(types::get) }
            .take(types.size)
            .flatMap { it.members.values }
            .filter { withPrivate || !it.private }
            .map { it.suggestion }
            .distinctBy { it.name }
            .toList()
}

/** The class whose body holds the end of [code], if any. */
private fun enclosingClass(code: String): String? {
    val open = ArrayDeque<String?>()
    code.split('\n').forEach { line ->
        val bare = bare(line)
        when {
            opensBlock(line) -> open.addLast(CLASS.find(bare)?.groupValues?.get(1))
            bare == "end" -> open.removeLastOrNull()
        }
    }
    return open.lastOrNull { it != null }
}

private fun afterDot(
    receiver: String,
    line: String,
    before: String,
    names: Names,
): List<Suggestion> {
    if (receiver == ")") {
        return if ("expect(" in
            line
        ) {
            MATCHERS.map { Suggestion(it, call = true, takesArguments = true) }
        } else {
            emptyList()
        }
    }
    val own = enclosingClass(before)?.let(names.types::get)
    return when {
        receiver == "self" -> own?.let { names.members(it, withPrivate = true) }.orEmpty()
        receiver == "super" ->
            own
                ?.parent
                ?.let(names.types::get)
                ?.let { names.members(it, false) }
                .orEmpty()
        receiver in names.errors -> listOf(Suggestion("message"))
        else -> {
            val known =
                names.types[names.made[receiver]]
                    ?: names.types[receiver.replaceFirstChar { it.uppercase() }]
            // With no way to tell what it is, every member it could have.
            known?.let { names.members(it, withPrivate = false) }
                ?: names.types.values
                    .flatMap { names.members(it, withPrivate = false) }
                    .distinctBy { it.name }
        }
    }
}

/**
 * What could finish the name at the cursor, or null when there is nothing to offer.
 *
 * @param code the open file
 * @param others the other files of the program
 * @param words the words of the language the player has learned
 * @param builtins the functions the challenge lets the program call
 */
fun completion(
    code: TextFieldValue,
    others: List<String> = emptyList(),
    words: List<String> = emptyList(),
    builtins: Collection<String> = emptyList(),
): Completion? {
    val cursor = code.selection.min
    if (!code.selection.collapsed || cursor == 0) return null
    val next = code.text.getOrNull(cursor)
    if (next != null && (next.isLetterOrDigit() || next == '_')) return null
    // Nothing is offered inside a text or a comment.
    val quoted = highlight(code.text).any { it.kind.isQuoted && cursor > it.start && cursor <= it.end }
    if (quoted) return null

    val before = code.text.substring(0, cursor)
    val line = before.substringAfterLast('\n')
    val dot = DOTTED.find(line)
    val typed = dot?.groupValues?.get(2) ?: TYPED.find(line)?.value ?: return null

    // The name being typed is not yet one of the program's.
    val rest = before.dropLast(typed.length) + code.text.substring(cursor)
    val names = Names()
    (others + rest).forEach(names::read)

    val all =
        if (dot != null) {
            afterDot(dot.groupValues[1], line, before, names)
        } else {
            names.variables.map { Suggestion(it) } +
                names.functions.values +
                names.types.values.map {
                    Suggestion(it.name, call = !it.isEnum, takesArguments = it.initTakesArguments)
                } +
                words.map { Suggestion(it, keyword = true) } +
                builtins.map { Suggestion(it, call = true, takesArguments = true) }
        }
    // A name of the program or a word that is already whole needs no finishing, even if a longer one
    // starts the same way. A built-in does not count: `str` is on the way to `strength`.
    if (all.any { it.name == typed && (!it.call || it.name !in builtins) }) return null
    val found =
        all
            .filter { it.name.startsWith(typed) && it.name != typed }
            .distinctBy { it.name }
            .take(LIMIT)
    return if (found.isEmpty()) null else Completion(typed, found)
}

/** Finishes the name at the cursor with [suggestion], which is not a keyword. */
fun TextFieldValue.complete(
    typed: String,
    suggestion: Suggestion,
): TextFieldValue {
    val start = selection.min - typed.length
    val after = text.substring(selection.max)
    val brackets = suggestion.call && !after.startsWith("(")
    val added = suggestion.name + if (brackets) "()" else ""
    val cursor = start + added.length - if (brackets && suggestion.takesArguments) 1 else 0
    return TextFieldValue(text.substring(0, start) + added + after, TextRange(cursor))
}

/** Takes away the part of a name already typed, to put a whole word in its place. */
fun TextFieldValue.without(typed: String): TextFieldValue {
    val start = selection.min - typed.length
    return TextFieldValue(text.removeRange(start, selection.min), TextRange(start))
}
