package codehax.content

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The short cards shown before a chapter's challenges.
 *
 * In the texts, `backticks` mark code and `**stars**` mark what matters.
 *
 * @property summary what the player can do after reading it, shown on a last card of its own
 */
@Serializable
data class Lesson(
    val chapter: String,
    val cards: List<LessonCard>,
    val summary: List<Localized>,
    /** Design rules whose breaking is marked in the diagrams drawn under the cards. */
    val rules: List<String> = emptyList(),
) {
    companion object {
        private val json = Json

        /** Throws on anything the format does not have, so that a misspelt name is not silently lost. */
        fun parse(text: String): Lesson = json.decodeFromString(serializer(), text)
    }
}

/** Shown from top to bottom: [body], then whichever of [example], [tryIt] and [compare] it has. */
@Serializable
data class LessonCard(
    val title: Localized,
    val body: Localized,
    val example: Example? = null,
    val tryIt: TryIt? = null,
    val compare: Comparison? = null,
)

/** Code to read, with what there is to say about it afterwards. */
@Serializable
data class Example(
    val code: String,
    val then: Localized? = null,
    val thenCode: String? = null,
)

/** Code the player can run and change. */
@Serializable
data class TryIt(
    val code: String,
    val changes: List<CodeChange> = emptyList(),
)

/**
 * A ready-made edit, so that nobody has to type to see what it does.
 *
 * @property fails the error code this version is meant to stop with; null when it runs
 */
@Serializable
data class CodeChange(
    val label: Localized,
    val code: String,
    val fails: String? = null,
)

@Serializable
data class Comparison(
    val before: Version,
    val after: Version,
)

@Serializable
data class Version(
    val code: String,
    val note: Localized,
)
