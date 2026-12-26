package codehax.tools

import codehax.content.ChallengeLoader
import codehax.content.LoadedChallenge
import codehax.content.Localized
import codehax.i18n.RuleMessages
import codehax.judge.Judge
import java.io.File
import kotlin.system.exitProcess

/** Generated tests are checked with several seeds, so a rare bad input is more likely to be caught. */
private val SEEDS = 1L..5L

/**
 * Checks every challenge under a content folder. Only io and api challenges can be judged so far,
 * so other types are reported as problems. Encryption into content.bin comes later.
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
    println("Validated ${folders.size} challenge(s), $problems problem(s).")
    if (problems > 0) exitProcess(1)
}

/** Everything wrong with one challenge; empty when it is good. */
internal fun validate(loaded: LoadedChallenge): List<String> {
    val challenge = loaded.challenge
    if (challenge.type !in
        setOf("io", "api")
    ) {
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
    if (challenge.type == "io") {
        require(challenge.signature != null, "a signature is missing")
    } else {
        // A script without an expectation would pass whatever the player's code does.
        val scripts =
            (challenge.visibleTests + challenge.hiddenTests).map { it.script.orEmpty() } +
                challenge.extensionTests.map { it.script }
        require(scripts.all { "expect(" in it }, "every api test needs a script that uses `expect`")
    }
    require(loaded.starter.isNotEmpty(), "starter files are missing")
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
    require(challenge.type == "api" || challenge.extensionTests.isEmpty(), "only api tests can have extension tests")
    require(challenge.visibleTests.isNotEmpty(), "there are no visible tests")
    require(challenge.hiddenTests.isNotEmpty(), "there are no hidden tests")
    if (problems.isNotEmpty()) return problems

    val judge = Judge.of(challenge, loaded.reference)
    for (seed in SEEDS) {
        val verdict = judge.submit(loaded.reference, seed)
        require(verdict.compileErrors.isEmpty(), "the reference solution does not compile: ${verdict.compileErrors}")
        verdict.cases.filterNot { it.passed }.forEach {
            problems += "the reference solution fails ${it.kind.name.lowercase()} test ${it.number}"
        }
        verdict.rules.filterNot { it.passed }.forEach { problems += "the reference solution breaks ${it.message}" }
        if (problems.isNotEmpty()) return problems
        require(judge.stars(verdict, hintsUsed = 0).efficient, "the reference solution misses the efficiency target")
    }
    require(!judge.submit(loaded.starter, SEEDS.first).passed, "the starter code already solves the challenge")
    return problems.distinct()
}
