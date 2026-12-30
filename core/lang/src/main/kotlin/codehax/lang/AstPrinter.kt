package codehax.lang

/**
 * Renders an AST as compact S-expressions. Used by golden tests and handy when debugging;
 * it is not part of the player-facing product.
 */
object AstPrinter {
    fun print(program: Program): String = program.body.joinToString("\n") { stmt(it) }

    fun print(expr: Expr): String = expr(expr)

    private fun block(body: List<Stmt>) = body.joinToString(" ", "[", "]") { stmt(it) }

    private fun stmt(s: Stmt): String =
        when (s) {
            is Let -> "(let ${s.name} ${expr(s.value)})"
            is Assign -> "(set${if (s.op == AssignOp.SET) "" else s.op.symbol[0]} ${expr(s.target)} ${expr(s.value)})"
            is If -> {
                val parts = mutableListOf<String>()
                s.branches.forEachIndexed { i, b ->
                    parts += "${if (i == 0) "if" else "elif"} ${expr(b.condition)} ${block(b.body)}"
                }
                s.elseBody?.let { parts += "else ${block(it)}" }
                "(${parts.joinToString(" ")})"
            }
            is While -> "(while ${expr(s.condition)} ${block(s.body)})"
            is ForIn -> "(for ${s.variable} in ${expr(s.iterable)} ${block(s.body)})"
            is ForRange -> {
                val step = s.step?.let { " step ${expr(it)}" } ?: ""
                "(for ${s.variable} from ${expr(s.from)} to ${expr(s.to)}$step ${block(s.body)})"
            }
            is Repeat -> "(repeat ${expr(s.count)} ${block(s.body)})"
            is Return -> if (s.value == null) "(return)" else "(return ${expr(s.value)})"
            is Break -> "(break)"
            is Continue -> "(continue)"
            is FuncDecl -> function("func ${s.name}", s)
            is ClassDecl -> classDecl(s)
            is EnumDecl -> "(enum ${s.name}${s.values.joinToString("") { " " + it.name }})"
            is InterfaceDecl ->
                "(interface ${s.name}${s.methods.joinToString(
                    "",
                ) { " (${it.name} (${it.params.joinToString(" ")}))" }})"
            is ExprStmt -> "(expr ${expr(s.expr)})"
            is TestBlock -> "(test \"${s.name}\" ${block(s.body)})"
            is Throw -> "(throw ${expr(s.value)})"
            is Try -> {
                val parts = mutableListOf("try ${block(s.body)}")
                s.catchBody?.let { parts += "catch ${s.catchVar} ${block(it)}" }
                s.finallyBody?.let { parts += "finally ${block(it)}" }
                "(${parts.joinToString(" ")})"
            }
        }

    private fun function(
        head: String,
        f: FuncDecl,
    ) = "($head (${f.params.joinToString(" ")}) ${block(f.body)})"

    private fun classDecl(c: ClassDecl): String {
        val parts = mutableListOf("${if (c.isRecord) "record" else "class"} ${c.name}")
        c.superclass?.let { parts += "extends ${it.name}" }
        if (c.interfaces.isNotEmpty()) parts += "implements ${c.interfaces.joinToString(" ") { it.name }}"
        for (field in c.fields) {
            val visibility = if (field.isPrivate) "private " else ""
            val default = field.default?.let { " ${expr(it)}" } ?: ""
            parts += "(${visibility}field ${field.name}$default)"
        }
        c.init?.let { parts += function("init", it) }
        for (method in c.methods) {
            val visibility = if (method.isPrivate) "private " else ""
            parts += function("${visibility}func ${method.function.name}", method.function)
        }
        return "(${parts.joinToString(" ")})"
    }

    private fun expr(e: Expr): String =
        when (e) {
            is IntLit -> e.value.toString()
            is FloatLit -> e.value.toString()
            is StrLit -> "\"${e.value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")}\""
            is BoolLit -> e.value.toString()
            is NilLit -> "nil"
            is Ident -> e.name
            is Binary -> "(${e.op.symbol} ${expr(e.left)} ${expr(e.right)})"
            is Unary -> "(${e.op.symbol} ${expr(e.operand)})"
            is Call -> "(call ${expr(e.callee)}${e.args.joinToString("") { " " + expr(it) }})"
            is Index -> "(index ${expr(e.target)} ${expr(e.index)})"
            is ListLit -> "(list${e.items.joinToString("") { " " + expr(it) }})"
            is Lambda -> "(fn (${e.params.joinToString(" ")}) ${block(e.body)})"
            is Member -> "(. ${expr(e.target)} ${e.name})"
            is SelfRef -> "self"
            is SuperRef -> "(super ${e.name})"
            is TaskExpr -> "(task ${expr(e.call)})"
            is AwaitExpr -> "(await ${expr(e.task)})"
            is MapLit -> "(map${e.entries.joinToString("") { " (${expr(it.first)} ${expr(it.second)})" }})"
        }
}
