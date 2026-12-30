package codehax.challenge

import codehax.content.Challenge
import codehax.content.Curriculum
import codehax.design.WORDS
import codehax.design.Word

/** An unknown chapter gets every word: better than hiding one the player needs. */
private fun position(chapter: String) = Curriculum.position(chapter).takeIf { it >= 0 } ?: Curriculum.chapters.lastIndex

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
    when {
        challenge.chapter == "functional" -> listOf("map(", "filter(", "reduce(")
        challenge.chapter == "optionals" -> listOf(": number", ": text", "list<")
        challenge.chapter == "generics" -> listOf("<T>", ": T", "list<")
        challenge.chapter == "concurrency" -> listOf("pause()")
        challenge.type == "refactor" -> listOf("sum(", "max(", "filter(")
        challenge.type == "tdd" -> listOfNotNull(challenge.signature?.let { "${it.name}(" }, ".toBe(")
        else -> emptyList()
    }

/** Symbols for the second row, the most needed first. */
internal fun barSymbols(challenge: Challenge): List<String> {
    val known = learned(challenge).map { it.text }.toSet()
    return buildList {
        if (challenge.type == "refactor" || challenge.chapter == "functional") add("->")
        if ("class" in known) addAll(listOf("(", ")", ":", "."))
        if ("for" in known) add("+=")
        if ("if" in known) addAll(listOf(">", "<", "==", ">=", "!="))
        addAll(listOf("=", "+", "-", "(", ")", "\"", ",", "*", "/"))
        if ("for" in known) addAll(listOf("[", "]"))
    }.distinct()
}
