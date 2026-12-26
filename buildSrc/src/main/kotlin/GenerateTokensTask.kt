import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** Generates Kotlin from `design/tokens/tokens.json`, the source of truth for colours, corners and durations. */
@CacheableTask
abstract class GenerateTokensTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val tokensFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    /** Colours XML needs before any Compose code runs. */
    @get:OutputDirectory
    abstract val resDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val root = map(JsonSlurper().parse(tokensFile.get().asFile))
        val themes = map(root["color"]).mapValues { map(it.value) }
        val roles = themes.values.first().keys
        themes.forEach { (name, colors) -> check(colors.keys == roles) { "theme $name has different colour roles" } }

        val out = StringBuilder()
        out.appendLine("// GENERATED from design/tokens/tokens.json. Do not edit.")
        out.appendLine("package codehax.design")
        out.appendLine()
        out.appendLine("import androidx.compose.ui.graphics.Color")
        out.appendLine("import androidx.compose.ui.unit.dp")
        out.appendLine()
        out.appendLine("data class CodeHaxColors(")
        roles.forEach { out.appendLine("    val $it: Color,") }
        out.appendLine(")")
        out.appendLine()
        out.appendLine("object ColorTokens {")
        themes.forEach { (name, colors) ->
            out.appendLine("    val $name = CodeHaxColors(")
            colors.forEach { (role, token) -> out.appendLine("        $role = Color(0xFF${hex(value(token))}),") }
            out.appendLine("    )")
        }
        out.appendLine("}")
        out.appendLine()
        out.appendLine("object RadiusTokens {")
        map(map(root["dimension"])["radius"]).forEach { (theme, sizes) ->
            map(sizes).forEach { (name, token) ->
                out.appendLine("    val $theme${name.replaceFirstChar(Char::uppercase)} = ${value(token).removeSuffix("dp")}.dp")
            }
        }
        out.appendLine("}")
        out.appendLine()
        out.appendLine("object DurationTokens {")
        map(root["duration"]).forEach { (name, token) -> out.appendLine("    const val ${name}Ms = ${value(token).removeSuffix("ms")}") }
        out.appendLine("}")
        outputDir.get().asFile.resolve("codehax/design").apply { mkdirs() }.resolve("Tokens.kt").writeText(out.toString())

        val window = hex(value(themes.getValue("terminal").getValue("bg")))
        resDir.get().asFile.resolve("values").apply { mkdirs() }.resolve("tokens.xml")
            .writeText("<resources>\n    <color name=\"codehax_window\">#$window</color>\n</resources>\n")
    }

    @Suppress("UNCHECKED_CAST")
    private fun map(node: Any?) = node as Map<String, Any?>

    private fun value(token: Any?) = map(token).getValue("\$value") as String

    private fun hex(color: String): String {
        require(Regex("#[0-9A-Fa-f]{6}").matches(color)) { "Unsupported colour value: $color" }
        return color.substring(1).uppercase()
    }
}
