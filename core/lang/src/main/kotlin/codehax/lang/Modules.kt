package codehax.lang

/**
 * Which file may use which names. A file that starts with `module name` is a module: what it
 * declares is seen only by itself and by files that `import` it, and what it declares `private`
 * only by itself. Files without the line share their names with everyone.
 *
 * @param hostFiles code the game adds, such as a test script, which needs no `import`
 */
internal class Modules(
    files: List<Pair<String, ParseResult>>,
    private val hostFiles: Set<String>,
) {
    private class Owner(val module: String, val isPrivate: Boolean)

    private val moduleOf = HashMap<String, String>()
    private val imported = HashMap<String, Set<String>>()
    private val owners = HashMap<String, Owner>()

    val names = mutableSetOf<String>()
    val errors = mutableListOf<HaxError>()

    init {
        for ((file, parsed) in files) {
            imported[file] = parsed.imports.mapTo(mutableSetOf()) { it.name }
            val module = parsed.module ?: continue
            if (!names.add(module.name)) {
                errors += HaxError(ErrorCode.E_ALREADY_DECLARED, module.span, mapOf("name" to module.name))
            }
            moduleOf[file] = module.name
            for (stmt in parsed.program.body) {
                val name = declaredName(stmt) ?: continue
                owners[name] = Owner(module.name, name in parsed.privates)
            }
        }
    }

    /** Why the code at [span] may not use the top-level [name], or null when it may. */
    fun problem(
        name: String,
        span: Span,
    ): HaxError? {
        val owner = owners[name] ?: return null
        if (moduleOf[span.file] == owner.module) return null
        val code =
            when {
                owner.isPrivate -> ErrorCode.E_PRIVATE_NAME
                span.file in hostFiles || owner.module in imported[span.file].orEmpty() -> return null
                else -> ErrorCode.E_NOT_IMPORTED
            }
        return HaxError(code, span, mapOf("name" to name, "module" to owner.module))
    }

    private fun declaredName(stmt: Stmt) =
        when (stmt) {
            is FuncDecl -> stmt.name
            is ClassDecl -> stmt.name
            is InterfaceDecl -> stmt.name
            is EnumDecl -> stmt.name
            is Let -> stmt.name
            else -> null
        }
}
