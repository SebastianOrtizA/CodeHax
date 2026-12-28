package codehax.tools

import codehax.analysis.RuleEngine
import codehax.content.Challenge
import codehax.content.ChallengeLoader
import codehax.content.Curriculum
import codehax.content.Lesson
import codehax.content.LoadedChallenge
import codehax.content.Localized
import codehax.content.PROLOGUE
import codehax.content.Principle
import codehax.content.Story
import codehax.i18n.RuleMessages
import codehax.judge.Judge
import codehax.lang.Hax
import java.io.File
import kotlin.system.exitProcess

/** Generated tests are checked with several seeds, so a rare bad input is more likely to be caught. */
private val SEEDS = 1L..5L

/**
 * Checks every challenge under a content folder. Encryption into content.bin comes later.
 */
fun main(args: Array<String>) {
    val command = args.firstOrNull()
    val dir = args.getOrNull(1)?.let(::File)
    if (command != "validate" || dir == null || !dir.isDirectory) {
        System.err.println("usage: content-compiler validate <content-dir>")
        exitProcess(2)
    }
    val folders =
        dir
            .walkTopDown()
            .filter { it.name == ChallengeLoader.FILE_NAME }
            .map { it.parentFile }
            .sorted()
            .toList()
    val ids = HashMap<String, File>()
    var problems = 0
    for (folder in folders) {
        val found =
            try {
                val loaded = ChallengeLoader.load(folder)
                val id = loaded.challenge.id
                val duplicate = ids.put(id, folder)?.let { "the id `$id` is also used by ${it.name}" }
                listOfNotNull(duplicate) + validate(loaded)
            } catch (e: IllegalArgumentException) {
                // Also covers invalid JSON.
                listOf(e.message ?: "invalid challenge")
            } catch (e: IllegalStateException) {
                listOf(e.message ?: "invalid challenge")
            }
        found.forEach { System.err.println("${folder.name}: $it") }
        problems += found.size
    }
    val lessons =
        dir
            .resolve("lessons")
            .listFiles { file -> file.extension == "json" }
            .orEmpty()
            .sorted()
    for (file in lessons) {
        val found =
            try {
                validate(Lesson.parse(file.readText()), file.nameWithoutExtension)
            } catch (e: IllegalArgumentException) {
                listOf(e.message ?: "invalid lesson")
            }
        found.forEach { System.err.println("${file.name}: $it") }
        problems += found.size
    }
    val story = dir.resolve("story.json")
    val told =
        try {
            validate(Story.parse(story.readText()))
        } catch (e: IllegalArgumentException) {
            listOf(e.message ?: "invalid story")
        } catch (e: java.io.IOException) {
            listOf(e.message ?: "cannot read the story")
        }
    told.forEach { System.err.println("${story.name}: $it") }
    problems += told.size
    println("Validated ${folders.size} challenge(s) and ${lessons.size} lesson(s), $problems problem(s).")
    if (problems > 0) exitProcess(1)
}

/** Everything wrong with one challenge; empty when it is good. */
internal fun validate(loaded: LoadedChallenge): List<String> {
    val challenge = loaded.challenge
    if (challenge.type == "review") return validateReview(challenge)
    if (challenge.type !in setOf("io", "api", "refactor", "tdd")) {
        return listOf("challenges of type `${challenge.type}` cannot be checked yet")
    }
    val problems = mutableListOf<String>()

    fun require(
        condition: Boolean,
        problem: String,
    ) {
        if (!condition) problems += problem
    }

    fun complete(text: Localized) = text.en.isNotBlank() && text.es.isNotBlank()

    require(complete(challenge.title) && complete(challenge.description), "title and description need en and es")
    require(challenge.hints.size == 3 && challenge.hints.all(::complete), "there must be 3 hints, each in en and es")
    val scripted = challenge.type == "api" || challenge.type == "refactor"
    if (challenge.type == "io") require(challenge.signature != null, "a signature is missing")
    if (scripted) {
        // A script without an expectation would pass whatever the player's code does.
        val scripts =
            (challenge.visibleTests + challenge.hiddenTests).map { it.script.orEmpty() } +
                challenge.extensionTests.map { it.script } +
                challenge.contracts.map { it.script }
        require(scripts.all { "expect(" in it }, "every script test needs a script that uses `expect`")
    }
    require(loaded.starter.isNotEmpty(), "starter files are missing")
    val names = loaded.starter.map { it.name }
    require(names.distinct() == names && names.all { it.endsWith(".hax") }, "file names must be unique and end in .hax")
    require(challenge.files.isEmpty() || challenge.files.any { !it.readonly }, "there must be a file to edit")
    require(loaded.reference.isNotEmpty(), "a reference solution is missing")
    require(challenge.rules.all { RuleMessages.has(it.message) }, "every rule needs its messages in en and es")
    require(
        challenge.hiddenTests.all { test -> test.category?.let(::complete) == true },
        "every hidden test needs a category in en and es",
    )
    require(
        challenge.extensionTests.all { test -> test.category?.let(::complete) == true },
        "every extension test needs a category in en and es",
    )
    require(scripted || challenge.extensionTests.isEmpty(), "only script tests can have extension tests")
    require(scripted || challenge.contracts.isEmpty(), "only script tests can have contracts")
    if (challenge.type == "tdd") {
        require(loaded.mutants.isNotEmpty(), "there are no mutants")
        require(challenge.mutants.all { complete(it.category) }, "every mutant needs a category in en and es")
        require(loaded.referenceTests.isNotEmpty(), "reference tests are missing")
        require(challenge.rules.isEmpty(), "tdd challenges cannot have rules")
    } else {
        require(challenge.visibleTests.isNotEmpty(), "there are no visible tests")
        require(challenge.hiddenTests.isNotEmpty(), "there are no hidden tests")
    }
    if (challenge.type == "refactor") require(challenge.rules.isNotEmpty(), "a refactor needs rules to meet")
    if (problems.isNotEmpty()) return problems

    val judge = Judge.of(challenge, loaded.reference, loaded.mutants)
    // For tdd the code a player writes is the tests, so theirs stand in for the reference solution.
    val answer = if (challenge.type == "tdd") loaded.referenceTests else loaded.reference
    for (seed in SEEDS) {
        val verdict = judge.submit(answer, seed)
        require(verdict.compileErrors.isEmpty(), "the reference solution does not compile: ${verdict.compileErrors}")
        verdict.cases.filterNot { it.passed }.forEach {
            problems += "the reference solution fails ${it.kind.name.lowercase()} test ${it.number}"
        }
        verdict.rules.filterNot { it.passed }.forEach { problems += "the reference solution breaks ${it.message}" }
        if (problems.isNotEmpty()) return problems
        require(judge.stars(verdict, hintsUsed = 0).efficient, "the reference solution misses the efficiency target")
    }
    val starter = judge.submit(loaded.starter, SEEDS.first)
    require(!starter.passed, "the starter code already solves the challenge")
    if (challenge.type == "refactor") {
        require(
            starter.cases.isNotEmpty() && starter.cases.all { it.passed },
            "the starter code of a refactor must pass every test",
        )
        require(starter.rules.any { !it.passed }, "the starter code of a refactor must break a rule")
    }
    return problems.distinct()
}

private fun validateReview(challenge: Challenge): List<String> {
    val review = challenge.review ?: return listOf("the `review` section is missing")
    val problems = mutableListOf<String>()

    fun require(
        condition: Boolean,
        problem: String,
    ) {
        if (!condition) problems += problem
    }

    val texts =
        listOf(challenge.title, challenge.description, review.nudge, review.explanation) + challenge.hints
    require(texts.all { it.en.isNotBlank() && it.es.isNotBlank() }, "every text needs en and es")
    require(challenge.hints.size == 3, "there must be 3 hints")
    require(Hax.compile(review.code).ok, "the code to review does not compile")
    val lines = review.code.lines()
    require(
        review.answerLines.all { lines.getOrNull(it - 1)?.isNotBlank() == true },
        "every answer line must be a line of the code that is not blank",
    )
    require(review.answerLines.distinct() == review.answerLines, "an answer line is repeated")
    require(
        review.answerLines.isEmpty() == (review.principle == Principle.NONE),
        "there are answer lines exactly when a principle is broken",
    )
    return problems
}

/** Everything wrong with one lesson; empty when it is good. Its snippets are run, so none can rot. */
internal fun validate(
    lesson: Lesson,
    fileName: String,
): List<String> {
    val problems = mutableListOf<String>()

    fun require(
        condition: Boolean,
        problem: String,
    ) {
        if (!condition) problems += problem
    }

    require(lesson.chapter == fileName, "the file must be named after its chapter, `${lesson.chapter}`")
    require(
        lesson.chapter in Curriculum.chapters || Curriculum.sideTrack(lesson.chapter) != null,
        "there is no chapter `${lesson.chapter}`",
    )
    require(lesson.cards.isNotEmpty() && lesson.summary.isNotEmpty(), "a lesson needs cards and a summary")
    lesson.rules.forEach {
        require(it in RuleEngine.names && RuleEngine.parameters(it).isEmpty(), "cannot mark the rule `$it`")
    }
    val texts =
        lesson.summary +
            lesson.cards.flatMap { card ->
                listOfNotNull(
                    card.title,
                    card.body,
                    card.example?.then,
                    card.compare?.before?.note,
                    card.compare?.after?.note,
                ) +
                    card.tryIt
                        ?.changes
                        .orEmpty()
                        .map { it.label }
            }
    require(texts.all { it.en.isNotBlank() && it.es.isNotBlank() }, "every text needs en and es")

    for (card in lesson.cards) {
        val shown =
            listOfNotNull(
                card.example?.code,
                card.example?.thenCode,
                card.compare?.before?.code,
                card.compare?.after?.code,
            )
        shown.forEach { require(Hax.compile(it).ok, "`${card.title.en}` shows code that does not compile") }
        val tryIt = card.tryIt ?: continue
        val versions = listOf(tryIt.code to null) + tryIt.changes.map { it.code to it.fails }
        for ((code, fails) in versions) {
            val outcome =
                Hax
                    .run(code)
                    .error
                    ?.code
                    ?.name
            require(
                outcome == fails,
                "`${card.title.en}`: expected ${fails ?: "no error"}, got ${outcome ?: "no error"}",
            )
        }
    }
    return problems
}

/** A line of the story has to be read in one go on a phone. */
private const val LONGEST_LINE = 90

/** Everything wrong with the story: each chapter must have its part, in the order they are played. */
internal fun validate(story: Story): List<String> {
    val problems = mutableListOf<String>()
    val expected = listOf(PROLOGUE) + Curriculum.chapters
    if (story.transmissions.map { it.id } != expected) {
        problems += "there must be one transmission for each of ${expected.joinToString()}, in that order"
    }
    for (part in story.transmissions) {
        if (part.lines.isEmpty()) problems += "`${part.id}` has no lines"
        val texts = part.lines.map { it.text } + part.title + listOfNotNull(part.message)
        if (!texts.all { it.en.isNotBlank() && it.es.isNotBlank() }) {
            problems +=
                "`${part.id}`: every text needs en and es"
        }
        if (part.lines.any { maxOf(it.text.en.length, it.text.es.length) > LONGEST_LINE }) {
            problems += "`${part.id}` has a line longer than $LONGEST_LINE characters"
        }
    }
    return problems
}
