import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Puts one challenge into the app's assets. The reference solution goes in only when "Submit" needs
 * it to work out generated tests. It is readable there until the content is encrypted, which has to
 * happen before the app is published.
 */
abstract class BundleChallengeTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val challengeDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun bundle() {
        val target = outputDir.get().asFile.resolve("challenge")
        // A file left over from the challenge built before must not stay.
        target.deleteRecursively()
        target.mkdirs()
        val source = challengeDir.get().asFile
        val generates = "\"generator\"" in source.resolve("challenge.json").readText()
        listOfNotNull(
            "challenge.json",
            // Review challenges have nothing to start from.
            "starter.hax".takeIf { source.resolve(it).exists() },
            "solution.hax".takeIf { generates },
        ).forEach {
            source.resolve(it).copyTo(target.resolve(it), overwrite = true)
        }
    }
}
