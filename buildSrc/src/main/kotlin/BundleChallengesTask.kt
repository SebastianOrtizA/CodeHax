import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Puts every challenge and lesson, the story and the Codex, into the app's assets, with a list of their folders in `challenges/index.txt`.
 * A reference solution goes in only when the judge needs it: to work out generated tests, or as the
 * code a tdd challenge tests, along with its mutants. Content is not encrypted: the repository is
 * public, so it can be read there anyway.
 */
abstract class BundleChallengesTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val contentDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val lessonDir: DirectoryProperty

    /** The tasks of the placement test, kept apart so that they never show on the map. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val onboardingDir: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val storyFile: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val codexFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun bundle() {
        bundle(contentDir.get().asFile, outputDir.get().asFile.resolve("challenges"))
        bundle(onboardingDir.get().asFile, outputDir.get().asFile.resolve("onboarding"))
        val lessons = outputDir.get().asFile.resolve("lessons")
        lessons.deleteRecursively()
        lessonDir.get().asFile.copyRecursively(lessons)
        storyFile.get().asFile.copyTo(outputDir.get().asFile.resolve("story.json"), overwrite = true)
        codexFile.get().asFile.copyTo(outputDir.get().asFile.resolve("codex.json"), overwrite = true)
    }

    private fun bundle(
        root: File,
        target: File,
    ) {
        // A challenge that has since been removed must not stay.
        target.deleteRecursively()
        target.mkdirs()
        val folders =
            root.walkTopDown()
                .filter { it.name == "challenge.json" }
                .map { it.parentFile }
                .sorted()
                .toList()
        folders.forEach { copy(it, target.resolve(it.relativeTo(root))) }
        target.resolve("index.txt").writeText(folders.joinToString("\n") { it.relativeTo(root).invariantSeparatorsPath })
    }

    private fun copy(
        source: File,
        target: File,
    ) {
        val json = source.resolve("challenge.json").readText()
        val tdd = "\"mutants\"" in json
        val needsReference = tdd || "\"generator\"" in json
        val mutants = source.list().orEmpty().filter { tdd && it.startsWith("mutant_") }
        // Review challenges have nothing to start from.
        val starters = STARTER.findAll(json).map { it.groupValues[1] }.toList()
        target.mkdirs()
        listOfNotNull(
            "challenge.json",
            "solution.hax".takeIf { needsReference },
        ).plus(starters).plus(mutants).forEach {
            source.resolve(it).copyTo(target.resolve(it), overwrite = true)
        }
    }

    private companion object {
        val STARTER = Regex(""""starter"\s*:\s*"([^"]+)"""")
    }
}
