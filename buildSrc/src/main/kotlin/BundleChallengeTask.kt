import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** Puts one challenge into the app's assets. The reference solution is deliberately left out. */
abstract class BundleChallengeTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val challengeDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun bundle() {
        val target = outputDir.get().asFile.resolve("challenge").apply { mkdirs() }
        listOf("challenge.json", "starter.hax").forEach {
            challengeDir.get().asFile.resolve(it).copyTo(target.resolve(it), overwrite = true)
        }
    }
}
