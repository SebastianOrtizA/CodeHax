package codehax.analysis

import codehax.lang.ClassDecl
import codehax.lang.FuncDecl
import codehax.lang.Hax
import codehax.lang.HaxError
import codehax.lang.SourceFile

enum class ToolKind { FUNCTION, CLASS }

/** What a tool has to satisfy to be saved, and the limit of those that count something. */
enum class ToolRule(val max: Int? = null) {
    ONE_THING,
    NAME,
    ALONE,
    LINES(12),
    COMPLEXITY(5),
    PARAMETERS(4),
    METHODS(5),
}

/** @property value what was counted, for the rules with a limit */
data class ToolResult(
    val rule: ToolRule,
    val ok: Boolean,
    val value: Int? = null,
)

/**
 * Everything known about the source of a tool.
 *
 * @property name null when the source is not one function or one class
 * @property signature how it is called, such as `clamp(n, low, high)`
 * @property errors why it does not compile; there are no [results] then
 */
data class ToolReport(
    val name: String?,
    val kind: ToolKind,
    val signature: String,
    val lines: Int,
    val pieces: Int,
    val errors: List<HaxError>,
    val results: List<ToolResult>,
) {
    val ok: Boolean get() = errors.isEmpty() && results.all { it.ok }
}

/** A tool is one small function or class the player keeps and brings into challenges with `import`. */
object ToolCheck {
    /** @param taken the names of the player's other tools */
    fun check(
        source: String,
        taken: Set<String> = emptySet(),
    ): ToolReport {
        val compiled = Hax.compile(source)
        val only = compiled.program.body.singleOrNull()
        val function = only as? FuncDecl
        val type = only as? ClassDecl
        val name = function?.name ?: type?.name
        val kind = if (type == null) ToolKind.FUNCTION else ToolKind.CLASS
        if (compiled.errors.isNotEmpty()) {
            return ToolReport(name, kind, name.orEmpty(), 0, 0, compiled.errors, emptyList())
        }

        val functions = Metrics.functions(compiled.program).map { it.second }
        val lines = functions.sumOf(Metrics::lines) + (type?.fields?.size ?: 0)
        val fieldsGiven = type?.takeIf { it.isRecord }?.fields?.map { it.name }
        val params = (fieldsGiven ?: type?.let { it.init?.params } ?: function?.params).orEmpty()
        val results =
            buildList {
                add(ToolResult(ToolRule.ONE_THING, name != null))
                if (name != null) {
                    add(ToolResult(ToolRule.NAME, name !in taken && name !in Hax.builtinNames))
                }
                add(ToolResult(ToolRule.ALONE, true))
                add(limit(ToolRule.LINES, lines))
                add(limit(ToolRule.COMPLEXITY, functions.maxOfOrNull(Metrics::complexity) ?: 1))
                add(limit(ToolRule.PARAMETERS, maxOf(params.size, functions.maxOfOrNull { it.params.size } ?: 0)))
                if (type != null) add(limit(ToolRule.METHODS, type.methods.size))
            }
        return ToolReport(
            name,
            kind,
            if (name == null) "" else "$name(${params.joinToString()})",
            lines,
            Metrics.tokens(listOf(SourceFile("tool.hax", source))),
            emptyList(),
            results,
        )
    }

    private fun limit(
        rule: ToolRule,
        value: Int,
    ) = ToolResult(rule, value <= rule.max!!, value)
}
