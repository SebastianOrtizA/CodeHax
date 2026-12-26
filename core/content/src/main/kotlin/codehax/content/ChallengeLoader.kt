package codehax.content

import codehax.lang.SourceFile
import kotlinx.serialization.json.Json
import java.io.File

/** A challenge together with the Hax sources its JSON points at. */
data class LoadedChallenge(
    val challenge: Challenge,
    val starter: List<SourceFile>,
    val reference: List<SourceFile>,
    /** tdd only, in the order of [Challenge.mutants]. */
    val mutants: List<SourceFile> = emptyList(),
    /** tdd only. */
    val referenceTests: List<SourceFile> = emptyList(),
)

object ChallengeLoader {
    const val FILE_NAME = "challenge.json"

    // Fields of the challenge types that are not judged yet are skipped.
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): Challenge = json.decodeFromString(Challenge.serializer(), text)

    /** Loads the challenge in [dir]. Throws if the JSON is invalid or a file it names is missing. */
    fun load(dir: File): LoadedChallenge {
        val challenge = parse(File(dir, FILE_NAME).readText())

        fun read(path: String): String {
            val file = File(dir, path).canonicalFile
            require(file.startsWith(dir.canonicalFile) && file.isFile) { "no file `$path` in the challenge folder" }
            return file.readText()
        }

        val starter = challenge.files.map { SourceFile(it.name, read(it.starter)) }
        // The reference solution is a single file that stands in for all of the player's files.
        val reference = listOfNotNull(challenge.referenceSolution?.let { SourceFile(it, read(it)) })
        val mutants = challenge.mutants.map { SourceFile(it.file, read(it.file)) }
        val referenceTests = listOfNotNull(challenge.referenceTests?.let { SourceFile(it, read(it)) })
        return LoadedChallenge(challenge, starter, reference, mutants, referenceTests)
    }
}
