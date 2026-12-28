package codehax.codex

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import codehax.content.Codex
import codehax.content.CodexEntry
import codehax.content.Localized
import codehax.design.WORDS
import codehax.design.WordGroup
import codehax.design.chapterNameResource
import codehax.design.language
import codehax.i18n.ErrorGroup
import codehax.i18n.Explanations
import java.util.Locale

private val ACT_NUMBERS = listOf("I", "II", "III", "IV", "V")

/**
 * Where the player has got to.
 *
 * @property reached the chapters and side tracks that are open to them
 * @property acts the chapters that have a lesson, by act
 * @property side the side tracks that have one
 */
data class CodexShelf(
    val reached: Set<String>,
    val acts: Map<Int, List<String>>,
    val side: List<String>,
)

/** What is under an entry once it is open. */
internal class Details(
    val text: String? = null,
    val code: String? = null,
    val wrong: String? = null,
    val right: String? = null,
    /** The chapter whose lesson tells the rest. */
    val lesson: String? = null,
)

internal sealed interface Item {
    val id: String

    /** The name of a group, or of a whole section among search results. */
    class Heading(
        override val id: String,
        val text: String,
        val section: Boolean = false,
    ) : Item

    /**
     * @property locked the chapter that opens it, while it is still shut
     * @property details null when a tap goes straight to [lesson]
     */
    class Row(
        override val id: String,
        val title: String,
        val about: String? = null,
        val code: Boolean = false,
        val locked: String? = null,
        val details: Details? = null,
        val lesson: String? = null,
        /** What a search looks at. */
        val words: String,
    ) : Item
}

@Composable
internal fun chapterName(chapter: String): String = chapterNameResource(chapter)?.let { stringResource(it) } ?: chapter

/** The rows of [section], under their headings, that [query] finds. */
@Composable
internal fun items(
    section: CodexSection,
    query: String,
    codex: Codex,
    shelf: CodexShelf,
): List<Item> {
    val groups =
        when (section) {
            CodexSection.WORDS -> words(codex, shelf)
            CodexSection.IDEAS -> ideas(codex, shelf)
            CodexSection.LESSONS -> lessons(shelf)
            CodexSection.ERRORS -> errors()
        }
    val sought = query.trim()
    return groups.flatMap { (heading, rows) ->
        val found = rows.filter { sought.isEmpty() || it.words.contains(sought, ignoreCase = true) }
        if (found.isEmpty()) emptyList() else listOf(Item.Heading("${section.name}/$heading", heading)) + found
    }
}

private typealias Groups = List<Pair<String, List<Item.Row>>>

@Composable
private fun Localized.here(): String = if (language() == "es") es else en

@Composable
private fun words(
    codex: Codex,
    shelf: CodexShelf,
): Groups {
    fun locked(chapter: String) = chapter.takeIf { it !in shelf.reached }
    val words =
        WordGroup.entries.map { group ->
            stringResource(group.title) to
                WORDS.filter { it.group == group }.map { word ->
                    val about = stringResource(word.explanation)
                    Item.Row(
                        id = "word/${word.text}",
                        title = word.text,
                        about = about,
                        code = true,
                        locked = locked(word.chapter),
                        details = Details(code = word.example, lesson = word.chapter),
                        words = "${word.text} $about",
                    )
                }
        }
    val builtins =
        codex.builtins.map { entry ->
            val about = entry.about.here()
            Item.Row(
                id = "builtin/${entry.name}",
                title = entry.name,
                about = about,
                code = true,
                locked = locked(entry.chapter),
                details = Details(code = entry.example, lesson = entry.chapter),
                words = "${entry.name} $about",
            )
        }
    return words + (stringResource(R.string.codex_builtins) to builtins)
}

@Composable
private fun ideas(
    codex: Codex,
    shelf: CodexShelf,
): Groups {
    @Composable
    fun row(entry: CodexEntry): Item.Row {
        val about = entry.about.here()
        return Item.Row(
            id = "idea/${entry.name}",
            title = entry.name,
            about = chapterName(entry.chapter),
            locked = entry.chapter.takeIf { it !in shelf.reached },
            details = Details(text = about, code = entry.example, lesson = entry.chapter),
            words = "${entry.name} $about",
        )
    }
    return listOf(
        stringResource(R.string.codex_principles) to codex.principles.map { row(it) },
        stringResource(R.string.codex_patterns) to codex.patterns.map { row(it) },
    )
}

@Composable
private fun lessons(shelf: CodexShelf): Groups {
    @Composable
    fun row(chapter: String): Item.Row {
        val name = chapterName(chapter)
        return Item.Row(
            id = "lesson/$chapter",
            title = name,
            locked = chapter.takeIf { it !in shelf.reached },
            lesson = chapter,
            words = name,
        )
    }
    val names = stringArrayResource(R.array.codex_act_names)
    val acts =
        shelf.acts.map { (act, chapters) ->
            stringResource(R.string.codex_act, ACT_NUMBERS[act - 1], names[act - 1]) to chapters.map { row(it) }
        }
    return acts + (stringResource(R.string.codex_side) to shelf.side.map { row(it) })
}

/** No error is ever locked: any of them can turn up at any time. */
@Composable
private fun errors(): Groups {
    val locale = Locale.forLanguageTag(language())
    return ErrorGroup.entries.map { group ->
        stringResource(group.title) to
            Explanations.grouped.getValue(group).map { code ->
                val explained = Explanations.of(code, locale)
                Item.Row(
                    id = "error/${code.name}",
                    title = explained.title,
                    details = Details(text = explained.text, wrong = explained.wrong, right = explained.right),
                    words = "${explained.title} ${explained.text} ${explained.wrong.orEmpty()}",
                )
            }
    }
}

private val ErrorGroup.title: Int
    get() =
        when (this) {
            ErrorGroup.READING -> R.string.codex_reading
            ErrorGroup.NAMES -> R.string.codex_names
            ErrorGroup.OBJECTS -> R.string.codex_objects
            ErrorGroup.TYPES -> R.string.codex_types
            ErrorGroup.RUNNING -> R.string.codex_running
        }
