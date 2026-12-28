package codehax.content

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/** A text in the two languages the game ships with. */
@Serializable
data class Localized(val en: String, val es: String)

/** A file the player starts with; [starter] is the name of a file in the challenge folder. */
@Serializable
data class StarterFile(
    val name: String,
    val starter: String,
    val readonly: Boolean = false,
)

/** The function the judge calls. */
@Serializable
data class Signature(val name: String, val params: List<String>)

@Serializable
data class Compare(
    /** `exact`, `float` or `stdout`. */
    val mode: String = "exact",
    val floatTolerance: Double = 0.000001,
    val unordered: Boolean = false,
)

@Serializable
data class Limits(val steps: Long? = null, val timeoutMs: Long? = null)

@Serializable
data class TestCase(
    val args: List<JsonElement> = emptyList(),
    /** io tests only. */
    val expected: JsonElement = JsonNull,
    /** Hidden tests only: the kind of case, which is all the player learns about a failed one. */
    val category: Localized? = null,
    /** api tests only: Hax code that uses the player's classes and functions. */
    val script: String? = null,
)

/**
 * A hidden test that adds code the player has never seen, such as a new subclass or a fake dependency.
 * Passing it means the player's code takes new behaviour without being changed.
 *
 * @property inject Hax source compiled together with the player's program
 * @property script Hax code that uses both
 */
@Serializable
data class ExtensionTest(
    val inject: String,
    val script: String,
    val category: Localized? = null,
)

/** The design principle a review challenge's code breaks, or [NONE] when the code is fine. */
@Serializable
enum class Principle {
    SRP,
    OCP,
    LSP,
    ISP,
    DIP,
    DRY,
    YAGNI,

    @SerialName("none")
    NONE,
}

/**
 * Code to read instead of code to write: the player marks the lines that are a problem and names
 * the principle they break.
 *
 * @property answerLines 1-based; empty when [principle] is [Principle.NONE]
 * @property nudge shown when the lines are right and the principle is not
 * @property explanation shown once the answer is right
 */
@Serializable
data class Review(
    val code: String,
    val answerLines: List<Int> = emptyList(),
    val principle: Principle,
    val nudge: Localized,
    val explanation: Localized,
)

/**
 * A design rule the code must follow; [message] is the key of its text in core/i18n.
 *
 * @property params the limits of the rules that have one, such as `max`
 */
@Serializable
data class Rule(
    val rule: String,
    val message: String,
    val params: Map<String, Int> = emptyMap(),
)

/** tdd challenges: a buggy version of the reference solution that the player's tests must catch. */
@Serializable
data class Mutant(
    /** Name of a .hax file in the challenge folder. */
    val file: String,
    /** The kind of mistake, which is all the player learns about one that was not caught. */
    val category: Localized,
)

/**
 * A promise of a base type that everything standing in for it must keep (Liskov substitution).
 * On "Submit", [script] runs once for [of] and for each class that extends or implements it.
 *
 * @property args Hax expressions; each class is built with as many of them as its `init` takes
 * @property script Hax code that checks the object in the variable `subject`
 */
@Serializable
data class Contract(
    val of: String,
    val args: List<String> = emptyList(),
    val script: String,
)

/** How to make up one argument of a generated test. */
@Serializable
data class GenSpec(
    /** `int`, `float`, `text`, `bool` or `list`. */
    val type: String,
    val range: List<Double>? = null,
    val len: List<Int>? = null,
    val of: GenSpec? = null,
)

@Serializable
data class Generator(val count: Int, val args: List<GenSpec>)

@Serializable
data class Efficiency(val maxSteps: Long)

/** @property maxTokens the par for the size of the code */
@Serializable
data class Quality(val maxTokens: Int)

@Serializable
data class StarTargets(
    val efficiency: Efficiency? = null,
    val quality: Quality? = null,
)

/**
 * A challenge as written in `challenge.json` (see content/challenge-schema.json). Only the fields
 * the judged challenge types are read.
 */
@Serializable
data class Challenge(
    val id: String,
    val act: Int,
    val chapter: String,
    val order: Int,
    val version: Int,
    val type: String,
    val title: Localized,
    val description: Localized,
    /** A line of story the guide says about this challenge. */
    val story: Localized? = null,
    val topics: List<String> = emptyList(),
    val files: List<StarterFile> = emptyList(),
    val signature: Signature? = null,
    /** `return` compares what the function returns, `stdout` what it prints. */
    val check: String = "return",
    val compare: Compare = Compare(),
    val bannedBuiltins: List<String> = emptyList(),
    val limits: Limits = Limits(),
    val visibleTests: List<TestCase> = emptyList(),
    val hiddenTests: List<TestCase> = emptyList(),
    /** api tests only: run on "Submit". */
    val extensionTests: List<ExtensionTest> = emptyList(),
    val generator: Generator? = null,
    /** api and refactor tests only: checked on "Submit". */
    val contracts: List<Contract> = emptyList(),
    /** tdd challenges only. */
    val mutants: List<Mutant> = emptyList(),
    /** tdd challenges only: tests that catch every mutant, to check the challenge itself. */
    val referenceTests: String? = null,
    val referenceSolution: String? = null,
    val rules: List<Rule> = emptyList(),
    /** review challenges only. */
    val review: Review? = null,
    val hints: List<Localized>,
    val stars: StarTargets = StarTargets(),
)
