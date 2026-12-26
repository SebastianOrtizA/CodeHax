package codehax.challenge

import codehax.content.Challenge

/** Chapters in the order they are taught. A word can be offered from the chapter that teaches it. */
private val CHAPTERS =
    listOf(
        "output",
        "variables",
        "conditionals",
        "loops",
        "strings",
        "lists",
        "functions",
        "nested",
        "maps",
        "recursion",
        "errors",
        "function_values",
        "classes",
        "encapsulation",
        "inheritance",
        "interfaces",
        "composition",
        "optionals",
        "clean_code",
        "refactoring",
        "testing",
        "srp",
        "open_closed",
        "liskov",
        "isp",
        "dip",
        "final",
    )

internal enum class WordGroup(
    val title: Int,
) {
    VALUES(R.string.words_values),
    DECIDE(R.string.words_decide),
    REPEAT(R.string.words_repeat),
    FUNCTIONS(R.string.words_functions),
    ERRORS(R.string.words_errors),
    OBJECTS(R.string.words_objects),
    TESTS(R.string.words_tests),
}

/** A word of the language, with what the word list says about it. */
internal class Word(
    val text: String,
    val chapter: String,
    val group: WordGroup,
    val explanation: Int,
    val example: String,
)

internal val WORDS =
    listOf(
        Word("print", "output", WordGroup.VALUES, R.string.word_print, "print(\"Hi\")"),
        Word("return", "output", WordGroup.VALUES, R.string.word_return, "return total"),
        Word("let", "variables", WordGroup.VALUES, R.string.word_let, "let power = 10"),
        Word("if", "conditionals", WordGroup.DECIDE, R.string.word_if, "if power > 50 then\n  print(\"on\")\nend"),
        Word("elif", "conditionals", WordGroup.DECIDE, R.string.word_elif, "elif power > 10 then"),
        Word("else", "conditionals", WordGroup.DECIDE, R.string.word_else, "else\n  print(\"off\")"),
        Word("and", "conditionals", WordGroup.DECIDE, R.string.word_and, "a > 0 and b > 0"),
        Word("or", "conditionals", WordGroup.DECIDE, R.string.word_or, "a > 0 or b > 0"),
        Word("not", "conditionals", WordGroup.DECIDE, R.string.word_not, "not ready"),
        Word("true", "conditionals", WordGroup.DECIDE, R.string.word_true, "let ready = true"),
        Word("false", "conditionals", WordGroup.DECIDE, R.string.word_false, "let ready = false"),
        Word("for", "loops", WordGroup.REPEAT, R.string.word_for, "for c in cells do\n  print(c)\nend"),
        Word("while", "loops", WordGroup.REPEAT, R.string.word_while, "while power < 9 do\n  power += 1\nend"),
        Word("repeat", "loops", WordGroup.REPEAT, R.string.word_repeat, "repeat 3 times\n  print(\"pulse\")\nend"),
        Word("break", "loops", WordGroup.REPEAT, R.string.word_break, "break"),
        Word("continue", "loops", WordGroup.REPEAT, R.string.word_continue, "continue"),
        Word("func", "functions", WordGroup.FUNCTIONS, R.string.word_func, "func double(n)\n  return n * 2\nend"),
        Word("try", "errors", WordGroup.ERRORS, R.string.word_try, "try\n  load()\ncatch e\n  print(e.message)\nend"),
        Word("throw", "errors", WordGroup.ERRORS, R.string.word_throw, "throw Error(\"empty\")"),
        Word("fn", "function_values", WordGroup.FUNCTIONS, R.string.word_fn, "map(list, fn(x) -> x * 2)"),
        Word("class", "classes", WordGroup.OBJECTS, R.string.word_class, "class Cell\nend"),
        Word("init", "classes", WordGroup.OBJECTS, R.string.word_init, "init(size)\n  self.size = size\nend"),
        Word("self", "classes", WordGroup.OBJECTS, R.string.word_self, "self.size"),
        Word("private", "encapsulation", WordGroup.OBJECTS, R.string.word_private, "private size: number"),
        Word("extends", "inheritance", WordGroup.OBJECTS, R.string.word_extends, "class Square extends Rect"),
        Word("super", "inheritance", WordGroup.OBJECTS, R.string.word_super, "super.init(side, side)"),
        Word("interface", "interfaces", WordGroup.OBJECTS, R.string.word_interface, "interface Shape\nend"),
        Word("implements", "interfaces", WordGroup.OBJECTS, R.string.word_implements, "class Dot implements Shape"),
        Word("nil", "optionals", WordGroup.VALUES, R.string.word_nil, "let owner = nil"),
        Word("test", "testing", WordGroup.TESTS, R.string.word_test, "test \"adds\"\n  expect(1 + 1).toBe(2)\nend"),
        Word("expect", "testing", WordGroup.TESTS, R.string.word_expect, "expect(area).toBe(4)"),
    )

/** An unknown chapter gets every word: better than hiding one the player needs. */
private fun position(chapter: String) = CHAPTERS.indexOf(chapter).takeIf { it >= 0 } ?: CHAPTERS.lastIndex

/** The words taught by the time the player reaches this challenge. */
internal fun learned(challenge: Challenge): List<Word> =
    WORDS.filter { position(it.chapter) <= position(challenge.chapter) }

/** The order words take on the bar, for each kind of challenge: what it is likely to need comes first. */
private fun usual(challenge: Challenge): List<String> =
    when (challenge.type) {
        "api" -> listOf("class", "init", "func", "self", "private", "return", "if", "let", "for", "interface")
        "refactor" -> listOf("func", "return", "let", "fn", "if", "for")
        "tdd" -> listOf("test", "expect", "true", "false", "let")
        else -> listOf("for", "if", "while", "let", "return", "print", "repeat", "and", "or", "break")
    }

/**
 * Words for the key bar: up to two of the chapter's own, then the usual ones. More than two would push
 * words as basic as `if` and `return` off a phone's row.
 */
internal fun barWords(challenge: Challenge): List<String> {
    val known = learned(challenge)
    val new = known.filter { it.chapter == challenge.chapter }.map { it.text }
    val first = new.filter { it != "elif" && it != "else" }
    return (first.take(2) + usual(challenge) + first)
        .distinct()
        .filter { word -> known.any { it.text == word } }
}

/** Things to type that are not words of the language, after the words. */
internal fun barExtras(challenge: Challenge): List<String> =
    when (challenge.type) {
        "refactor" -> listOf("sum(", "max(", "filter(")
        "tdd" -> listOfNotNull(challenge.signature?.let { "${it.name}(" }, ".toBe(")
        else -> emptyList()
    }

/** Symbols for the second row, the most needed first. */
internal fun barSymbols(challenge: Challenge): List<String> {
    val known = learned(challenge).map { it.text }.toSet()
    return buildList {
        if (challenge.type == "refactor") add("->")
        if ("class" in known) addAll(listOf("(", ")", ":", "."))
        if ("for" in known) add("+=")
        if ("if" in known) addAll(listOf(">", "<", "==", ">=", "!="))
        addAll(listOf("=", "+", "-", "(", ")", "\"", ",", "*", "/"))
        if ("for" in known) addAll(listOf("[", "]"))
    }.distinct()
}
