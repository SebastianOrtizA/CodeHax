package codehax.lang

/**
 * Static checks that run before a program does, so mistakes are reported with a position even
 * if the faulty line would never have executed:
 * unknown names (with "did you mean"), assignment to undeclared variables, redeclaration in
 * the same scope, `break`/`continue` outside loops, `return` outside functions, calls to the
 * player's own functions and classes with the wrong number of arguments, misused `self`/`super`,
 * and banned built-ins. The checks on how classes fit together are in [ClassTable].
 *
 * Scoping rules: top-level code sees names in the order they are declared. Functions see every
 * top-level name (so they can call functions defined later). `if`/loop bodies get their own scope.
 * Classes and interfaces, like functions, are visible everywhere at the top level.
 */
class Resolver(
    private val program: Program,
    private val banned: Set<String> = emptySet(),
    /** Set for a program of files, to keep what modules hide hidden. */
    private val visibility: (String, Span) -> HaxError? = { _, _ -> null },
) {
    private val errors = mutableListOf<HaxError>()
    private val functions = LinkedHashMap<String, FuncDecl>()
    private val topLevelNames = HashSet<String>()
    private var scopes = ArrayList<MutableSet<String>>()
    private var loopDepth = 0
    private var inFunction = false
    private var inInit = false
    private var inTest = false
    private var currentClass: ClassDecl? = null
    private val types = LinkedHashSet<String>()
    private val classes =
        ClassTable(program) { code, span, details -> errors += HaxError(code, span, details.toMap()) }

    fun resolve(): List<HaxError> {
        for (stmt in program.body) {
            when (stmt) {
                is FuncDecl -> {
                    declareHoisted(stmt.name, stmt.span)
                    functions.putIfAbsent(stmt.name, stmt)
                }
                is ClassDecl -> {
                    declareHoisted(stmt.name, stmt.span)
                    types += stmt.name
                }
                is InterfaceDecl -> {
                    declareHoisted(stmt.name, stmt.span)
                    types += stmt.name
                }
                is EnumDecl -> {
                    declareHoisted(stmt.name, stmt.span)
                    types += stmt.name
                }
                is Let -> topLevelNames += stmt.name
                else -> Unit
            }
        }
        program.body
            .filterIsInstance<TestBlock>()
            .groupBy { it.name }
            .values
            .filter { it.size > 1 }
            .forEach { errors += HaxError(ErrorCode.E_ALREADY_DECLARED, it[1].span, mapOf("name" to it[1].name)) }
        classes.check()
        scopes = arrayListOf(HashSet(functions.keys + types))
        for (stmt in program.body) statement(stmt)
        return errors.sortedWith(compareBy({ it.span.line }, { it.span.col }))
    }

    // ---- scopes ------------------------------------------------------------------------------

    /** Functions, classes and interfaces share one namespace; `Error` cannot be redefined by a class. */
    private fun declareHoisted(
        name: String,
        span: Span,
    ) {
        if (name in functions || name in types || name == ERROR_CLASS) {
            errors += HaxError(ErrorCode.E_ALREADY_DECLARED, span, mapOf("name" to name))
        }
        topLevelNames += name
    }

    private inline fun inScope(
        initial: Collection<String> = emptyList(),
        body: () -> Unit,
    ) {
        scopes.add(HashSet(initial))
        body()
        scopes.removeAt(scopes.size - 1)
    }

    private fun declare(
        name: String,
        span: Span,
    ) {
        if (!scopes.last().add(name)) {
            errors += HaxError(ErrorCode.E_ALREADY_DECLARED, span, mapOf("name" to name))
        }
    }

    /**
     * Inside a function or lambda every top-level name is visible, whatever its position, because the
     * body only runs when called. Top-level code itself sees names in the order they are declared.
     */
    private fun isDeclared(name: String) = scopes.any { name in it } || (inFunction && name in topLevelNames)

    private fun suggestion(name: String): String? {
        val candidates = scopes.flatten().toSet() + Builtins.names.filter { it !in banned }
        return closest(name, candidates)
    }

    private fun unknown(
        code: ErrorCode,
        name: String,
        span: Span,
    ) {
        // Inside a method, a bare member name almost always means `self.name`.
        if (currentClass?.let { classes.hasMember(it, name) } == true) {
            errors += HaxError(code, span, mapOf("name" to name, "reason" to "member"))
            return
        }
        val hint = suggestion(name)
        val details = mutableMapOf("name" to name)
        if (hint != null) details["suggestion"] = hint else details["reason"] = "plain"
        errors += HaxError(code, span, details)
    }

    // ---- statements --------------------------------------------------------------------------

    private fun block(body: List<Stmt>) = body.forEach(::statement)

    private fun statement(stmt: Stmt) {
        when (stmt) {
            is Let -> {
                expression(stmt.value)
                declare(stmt.name, stmt.span)
            }
            is Assign -> {
                expression(stmt.value)
                when (val target = stmt.target) {
                    is Ident ->
                        if (!isDeclared(target.name)) {
                            unknown(ErrorCode.E_ASSIGN_UNDECLARED, target.name, target.span)
                        } else {
                            checkVisible(target)
                        }
                    else -> {
                        expression(target)
                        if (target is Member) assignToMember(target)
                    }
                }
            }
            is ExprStmt -> {
                expression(stmt.expr)
                expectWithoutMatcher(stmt.expr)
            }
            is TestBlock ->
                detached {
                    inTest = true
                    block(stmt.body)
                }
            is If -> {
                for (branch in stmt.branches) {
                    expression(branch.condition)
                    inScope { block(branch.body) }
                }
                stmt.elseBody?.let { body -> inScope { block(body) } }
            }
            is While -> {
                expression(stmt.condition)
                loop { inScope { block(stmt.body) } }
            }
            is ForIn -> {
                expression(stmt.iterable)
                loop { inScope(listOf(stmt.variable)) { block(stmt.body) } }
            }
            is ForRange -> {
                expression(stmt.from)
                expression(stmt.to)
                stmt.step?.let(::expression)
                loop { inScope(listOf(stmt.variable)) { block(stmt.body) } }
            }
            is Repeat -> {
                expression(stmt.count)
                loop { inScope { block(stmt.body) } }
            }
            is Return -> {
                if (!inFunction || inTest) errors += HaxError(ErrorCode.E_RETURN_OUTSIDE_FUNCTION, stmt.span)
                if (inInit && stmt.value != null) errors += HaxError(ErrorCode.E_RETURN_VALUE_IN_INIT, stmt.span)
                stmt.value?.let(::expression)
            }
            is Break -> if (loopDepth == 0) errors += HaxError(ErrorCode.E_BREAK_OUTSIDE_LOOP, stmt.span)
            is Continue -> if (loopDepth == 0) errors += HaxError(ErrorCode.E_CONTINUE_OUTSIDE_LOOP, stmt.span)
            is FuncDecl -> function(stmt)
            is ClassDecl -> classDecl(stmt)
            is InterfaceDecl, is EnumDecl -> Unit
            is Throw -> expression(stmt.value)
            is Try -> {
                inScope { block(stmt.body) }
                stmt.catchBody?.let { body -> inScope(listOf(stmt.catchVar ?: "_")) { block(body) } }
                stmt.finallyBody?.let { body -> inScope { block(body) } }
            }
        }
    }

    /**
     * `Color.RED = ...`, or `self.x = ...` in a record's method. Elsewhere it is the type checker or
     * the run that notices a record being changed.
     */
    private fun assignToMember(target: Member) {
        val enum = (target.target as? Ident)?.let { enumNamed(it.name) }
        if (enum != null) {
            errors += HaxError(ErrorCode.E_CANNOT_ASSIGN_MEMBER, target.span, mapOf("type" to enum.name))
            return
        }
        val record = currentClass?.takeIf { it.isRecord } ?: return
        if (target.target !is SelfRef || record.fields.none { it.name == target.name }) return
        val details = mapOf("record" to record.name, "name" to target.name)
        errors += HaxError(ErrorCode.E_RECORD_IMMUTABLE, target.span, details)
    }

    private inline fun loop(body: () -> Unit) {
        loopDepth++
        body()
        loopDepth--
    }

    private fun classDecl(decl: ClassDecl) {
        val savedClass = currentClass
        currentClass = decl
        for (ref in listOfNotNull(decl.superclass) + decl.interfaces) {
            visibility(ref.name, ref.span)?.let { errors += it }
        }
        // Field defaults see every top-level name, like a function body, but there is no `self` yet.
        currentClass = null
        decl.fields.forEach { field -> field.default?.let { detached { expression(it) } } }
        currentClass = decl
        decl.init?.let { function(it, isInit = true) }
        decl.methods.forEach { function(it.function) }
        currentClass = savedClass
    }

    /** Runs [body] with only the top-level names in scope, as inside a function. */
    private inline fun detached(body: () -> Unit) {
        val savedScopes = scopes
        val savedLoopDepth = loopDepth
        val savedInFunction = inFunction
        val savedInInit = inInit
        val savedInTest = inTest
        scopes = arrayListOf(HashSet(topLevelNames), HashSet())
        loopDepth = 0
        inFunction = true
        inInit = false
        inTest = false
        body()
        scopes = savedScopes
        loopDepth = savedLoopDepth
        inFunction = savedInFunction
        inInit = savedInInit
        inTest = savedInTest
    }

    private fun function(
        decl: FuncDecl,
        isInit: Boolean = false,
    ) = detached {
        inInit = isInit
        for (param in decl.params) declare(param, decl.span)
        block(decl.body)
    }

    /**
     * Unlike a top-level function, a lambda keeps the scopes around it (that is what makes it a closure),
     * but `break`/`continue` cannot reach through it into a loop outside.
     */
    private fun lambda(expr: Lambda) {
        val savedLoopDepth = loopDepth
        val savedInFunction = inFunction
        val savedInInit = inInit
        val savedInTest = inTest
        loopDepth = 0
        inFunction = true
        inInit = false
        inTest = false
        expr.params
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .forEach { errors += HaxError(ErrorCode.E_ALREADY_DECLARED, expr.span, mapOf("name" to it)) }
        inScope(expr.params) { block(expr.body) }
        loopDepth = savedLoopDepth
        inFunction = savedInFunction
        inInit = savedInInit
        inTest = savedInTest
    }

    // ---- expressions -------------------------------------------------------------------------

    private fun expression(expr: Expr) {
        when (expr) {
            is IntLit, is FloatLit, is StrLit, is BoolLit, is NilLit -> Unit
            is Ident -> use(expr)
            is Binary -> {
                expression(expr.left)
                expression(expr.right)
            }
            is Unary -> expression(expr.operand)
            is Call -> {
                call(expr)
                expr.args.forEach(::expression)
            }
            is Index -> {
                expression(expr.target)
                expression(expr.index)
            }
            is Member -> {
                expression(expr.target)
                if (isExpectCall(expr.target) && expr.name !in Matchers.names) {
                    errors += HaxError(ErrorCode.E_UNKNOWN_MATCHER, expr.span, mapOf("name" to expr.name))
                }
                enumValue(expr)
            }
            is Lambda -> lambda(expr)
            is SelfRef -> if (currentClass == null) errors += HaxError(ErrorCode.E_SELF_OUTSIDE_CLASS, expr.span)
            is SuperRef -> superRef(expr)
            is TaskExpr -> expression(expr.call)
            is AwaitExpr -> expression(expr.task)
            is ListLit -> expr.items.forEach(::expression)
            is MapLit ->
                expr.entries.forEach { (k, v) ->
                    expression(k)
                    expression(v)
                }
        }
    }

    /** The enum [name] stands for here, unless a local of the same name hides it. */
    private fun enumNamed(name: String): EnumDecl? =
        classes.findEnum(name)?.takeIf { scopes.indexOfLast { name in it } <= 0 }

    /** `Color.PURPLE` when `Color` has no such value. */
    private fun enumValue(expr: Member) {
        val decl = enumNamed((expr.target as? Ident)?.name ?: return) ?: return
        if (expr.name == ENUM_VALUES || decl.values.any { it.name == expr.name }) return
        errors += HaxError(ErrorCode.E_NO_SUCH_MEMBER, expr.span, mapOf("type" to decl.name, "name" to expr.name))
    }

    /** True for a call to the built-in `expect`, not to something of the player's with that name. */
    private fun isExpectCall(expr: Expr): Boolean {
        val callee = (expr as? Call)?.callee as? Ident ?: return false
        return callee.name == "expect" && scopes.none { "expect" in it } && !(inFunction && "expect" in topLevelNames)
    }

    /** `expect(x)` or `expect(x).toBe` on its own checks nothing, which would pass silently. */
    private fun expectWithoutMatcher(expr: Expr) {
        if (isExpectCall(expr) || (expr is Member && isExpectCall(expr.target))) {
            errors += HaxError(ErrorCode.E_EXPECT_WITHOUT_MATCHER, expr.span)
        }
    }

    private fun superRef(expr: SuperRef) {
        val decl = currentClass
        if (decl == null) {
            errors += HaxError(ErrorCode.E_SELF_OUTSIDE_CLASS, expr.span)
            return
        }
        val parent = decl.superclass
        if (parent == null) {
            errors += HaxError(ErrorCode.E_NO_SUPERCLASS, expr.span)
            return
        }
        // Only report a missing method when the whole parent chain is known.
        val parentDecl = classes.find(parent.name) ?: return
        val chain = classes.lineage(parentDecl)
        val known = chain.last().superclass == null || chain.last().superclass?.name == ERROR_CLASS
        val found =
            if (expr.name == "init") {
                chain.any { it.init != null } || chain.last().superclass?.name == ERROR_CLASS
            } else {
                chain.any { c -> c.methods.any { it.function.name == expr.name && !it.isPrivate } }
            }
        if (known && !found) {
            errors +=
                HaxError(ErrorCode.E_NO_SUCH_MEMBER, expr.span, mapOf("type" to parent.name, "name" to expr.name))
        }
    }

    /** A name from the top level may belong to a module this file cannot see. */
    private fun checkVisible(ident: Ident) {
        if (scopes.indexOfLast { ident.name in it } <= 0) visibility(ident.name, ident.span)?.let { errors += it }
    }

    private fun use(ident: Ident) {
        when {
            isDeclared(ident.name) -> checkVisible(ident)
            ident.name in Builtins.names ->
                if (ident.name in banned) {
                    errors += HaxError(ErrorCode.E_BUILTIN_BANNED, ident.span, mapOf("name" to ident.name))
                }
            else -> unknown(ErrorCode.E_UNDEFINED_VAR, ident.name, ident.span)
        }
    }

    /** Resolves the callee and checks calls to the player's own top-level functions and classes. */
    private fun call(call: Call) {
        val callee = call.callee
        expression(callee)
        if (callee !is Ident) return
        // Only when the name refers to the top-level declaration (scope 0), not a local that shadows it.
        val index = scopes.indexOfLast { callee.name in it }
        if (index > 0) return
        if (classes.isInterface(callee.name)) {
            errors += HaxError(ErrorCode.E_CANNOT_INSTANTIATE, call.span, mapOf("name" to callee.name))
            return
        }
        enumNamed(callee.name)?.let { decl ->
            val value =
                decl.values
                    .firstOrNull()
                    ?.name
                    .orEmpty()
            val details = mapOf("name" to decl.name, "value" to value, "reason" to "enum")
            errors += HaxError(ErrorCode.E_CANNOT_INSTANTIATE, call.span, details)
            return
        }
        val expected =
            functions[callee.name]?.params?.size
                ?: classes.find(callee.name)?.let { classes.constructorArity(it) }
                ?: return
        if (call.args.size != expected) {
            errors +=
                HaxError(
                    ErrorCode.E_WRONG_ARG_COUNT,
                    call.span,
                    mapOf("name" to callee.name, "expected" to "$expected", "got" to "${call.args.size}"),
                )
        }
    }
}
