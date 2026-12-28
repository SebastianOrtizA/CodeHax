package codehax.content

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the in-game reference says beyond the lessons, the words and the error explanations.
 * In [CodexEntry.about], `backticks` mark code.
 *
 * @property builtins the functions every program can call, except the two listed with the words
 */
@Serializable
data class Codex(
    val builtins: List<CodexEntry>,
    val principles: List<CodexEntry>,
    val patterns: List<CodexEntry>,
) {
    companion object {
        private val json = Json

        fun parse(text: String): Codex = json.decodeFromString(serializer(), text)
    }
}

/** @property chapter the chapter that unlocks it */
@Serializable
data class CodexEntry(
    val name: String,
    val chapter: String,
    val about: Localized,
    val example: String,
)
