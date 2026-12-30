package codehax.lang

import codehax.lang.Type.Companion.ANY
import codehax.lang.Type.Companion.BOOL
import codehax.lang.Type.Companion.ERROR
import codehax.lang.Type.Companion.FUNCTION
import codehax.lang.Type.Companion.NIL
import codehax.lang.Type.Companion.NUMBER
import codehax.lang.Type.Companion.TEXT

/**
 * The gradual type checker. It runs after the [Resolver] has accepted the program and reports only
 * what is certain to disagree with an annotation: types come from annotations, literals and object
 * creation, and everything else is "any", which fits everywhere. `nil` fits every type.
 *
 * A value typed as an interface can only be used through the interface's methods, which is what
 * lets a challenge require that a class depends on an abstraction.
 */
internal class TypeChecker(
    private val program: Program,
    private val visibility: (String, Span) -> HaxError? = { _, _ -> null },
) {
    /**
     * @property declared true when the player annotated it, so assignments must respect [type].
     * An inferred type (a loop variable) is forgotten on assignment instead.
     */
    private class Variable(var type: Type, val declared: Boolean)

    /** What a mismatch is about; [reason] picks the message. */
    private class Slot(val reason: String, val name: String, val position: Int = 0)

    private val errors = mutableListOf<HaxError>()
    private val classes = ClassTable(program) { _, _, _ -> }
    private val interfaces = program.body.filterIsInstance<InterfaceDecl>().associateBy { it.name }
    private val functions = program.body.filterIsInstance<FuncDecl>().associateBy { it.name }
    private val enums = program.body.filterIsInstance<EnumDecl>().associateBy { it.name }

    private val globals = HashMap<String, Variable>()
    private var scopes = arrayListOf(HashMap<String, Variable>())
    private var currentClass: ClassDecl? = null

    /** The annotated return type of the function being checked, with its name. */
    private var returns: Pair<String, Type>? = null

    /** The type parameters of the declarations being checked. */
    private var typeVars = emptySet<String>()

    fun check(): List<HaxError> {
        checkTypeParams()
        // Function bodies can use any top-level variable, so annotated ones are collected first.
        for (stmt in program.body) {
            if (stmt is Let) globals[stmt.name] = variable(stmt.type?.let(::typeOf))
        }
        for (stmt in program.body) declaration(stmt)
        for (stmt in program.body) statement(stmt)
        return errors.distinct().sortedWith(compareBy({ it.span.line }, { it.span.col }))
    }

    private fun error(
        code: ErrorCode,
        span: Span,
        vararg details: Pair<String, String>,
    ) {
        errors += HaxError(code, span, details.toMap())
    }

    // ---- annotations -------------------------------------------------------------------------

    /** The type an annotation names. Problems with it are reported by [validate]. */
    private fun typeOf(ref: TypeRef): Type {
        val args = ref.args.map(::typeOf)
        if (ref.name in typeVars) return Type.Var(ref.name)
        return when (ref.name) {
            "number" -> NUMBER
            "text" -> TEXT
            "bool" -> BOOL
            "function" -> FUNCTION
            "list" -> Type.ListOf(args.getOrElse(0) { ANY })
            "map" -> Type.MapOf(args.getOrElse(0) { ANY }, args.getOrElse(1) { ANY })
            "task" -> Type.TaskOf(args.getOrElse(0) { ANY })
            ERROR_CLASS -> ERROR
            in interfaces -> Type.Interface(ref.name, padded(args, typeParams(ref.name)))
            in enums -> Type.Enum(ref.name)
            else ->
                classes.find(ref.name)?.let { Type.Instance(ref.name, padded(args, it.typeParams)) } ?: ANY
        }
    }

    // ---- generics ----------------------------------------------------------------------------

    private fun typeParams(name: String): List<NameRef> =
        classes.find(name)?.typeParams ?: interfaces[name]?.typeParams.orEmpty()

    /** One type for each parameter, "any" where none was given. */
    private fun padded(
        args: List<Type>,
        params: List<NameRef>,
    ): List<Type> = List(params.size) { args.getOrElse(it) { ANY } }

    private inline fun <T> withTypeVars(
        params: List<NameRef>,
        body: () -> T,
    ): T {
        val saved = typeVars
        typeVars = saved + params.map { it.name }
        return body().also { typeVars = saved }
    }

    /** [type] with each type parameter replaced by what [bound] says it stands for. */
    private fun substitute(
        type: Type,
        bound: Map<String, Type>,
    ): Type {
        fun of(t: Type) = substitute(t, bound)
        return when (type) {
            is Type.Var -> bound[type.name] ?: ANY
            is Type.ListOf -> Type.ListOf(of(type.item))
            is Type.MapOf -> Type.MapOf(of(type.key), of(type.value))
            is Type.TaskOf -> Type.TaskOf(of(type.result))
            is Type.Instance -> Type.Instance(type.name, type.args.map(::of))
            is Type.Interface -> Type.Interface(type.name, type.args.map(::of))
            else -> type
        }
    }

    /** The annotation [ref], written inside a declaration whose parameters are [bound]. */
    private fun declared(
        ref: TypeRef?,
        bound: Map<String, Type>,
    ): Type {
        if (ref == null) return ANY
        val saved = typeVars
        typeVars = bound.keys
        return substitute(typeOf(ref), bound).also { typeVars = saved }
    }

    private fun bindings(
        params: List<NameRef>,
        args: List<Type>,
    ): Map<String, Type> = params.indices.associate { params[it].name to args.getOrElse(it) { ANY } }

    /**
     * [type] and every class and interface above it, each with the types its own parameters have
     * when seen from [type].
     */
    private fun ancestry(type: Type): Sequence<Pair<String, Map<String, Type>>> =
        sequence {
            var (name, args) =
                when (type) {
                    is Type.Instance -> type.name to type.args
                    is Type.Interface -> type.name to type.args
                    else -> return@sequence
                }
            val seen = HashSet<String>()
            while (seen.add(name)) {
                val bound = bindings(typeParams(name), args)
                yield(name to bound)
                val decl = classes.find(name) ?: break
                for (ref in decl.interfaces) {
                    val contract = interfaces[ref.name] ?: continue
                    val given = ref.args.map { declared(it, bound) }
                    yield(ref.name to bindings(contract.typeParams, given))
                }
                val parent = decl.superclass ?: break
                args = parent.args.map { declared(it, bound) }
                name = parent.name
            }
        }

    /**
     * Learns in [bound] what the type parameters in [expected] stand for from a value of type
     * [actual]. The first clear answer wins, so that a later disagreement is reported.
     */
    private fun unify(
        expected: Type,
        actual: Type,
        bound: MutableMap<String, Type>,
    ) {
        if (actual == ANY || actual == NIL) return
        when (expected) {
            is Type.Var -> {
                if (expected.name !in bound) return
                val known = bound.getValue(expected.name)
                bound[expected.name] =
                    when {
                        known == UNBOUND -> actual
                        fits(actual, known) -> known
                        // Two classes may share a parent or an interface, so nothing is certain.
                        known is Type.Instance && actual is Type.Instance -> ANY
                        else -> known
                    }
            }
            is Type.ListOf -> if (actual is Type.ListOf) unify(expected.item, actual.item, bound)
            is Type.TaskOf -> if (actual is Type.TaskOf) unify(expected.result, actual.result, bound)
            is Type.MapOf ->
                if (actual is Type.MapOf) {
                    unify(expected.key, actual.key, bound)
                    unify(expected.value, actual.value, bound)
                }
            is Type.Instance, is Type.Interface -> {
                val (name, args) =
                    if (expected is Type.Instance) {
                        expected.name to expected.args
                    } else {
                        (expected as Type.Interface).name to expected.args
                    }
                val found = ancestry(actual).firstOrNull { it.first == name }?.second ?: return
                typeParams(name).forEachIndexed { i, param ->
                    unify(args.getOrElse(i) { ANY }, found[param.name] ?: ANY, bound)
                }
            }
            else -> Unit
        }
    }

    /** A type parameter may not repeat, nor take the name of a type that is already there. */
    private fun checkTypeParams() {
        val lists =
            program.body.flatMap { stmt ->
                when (stmt) {
                    is FuncDecl -> listOf(stmt.typeParams)
                    is InterfaceDecl -> listOf(stmt.typeParams)
                    is ClassDecl ->
                        stmt.methods.map { stmt.typeParams + it.function.typeParams } +
                            listOf(stmt.typeParams)
                    else -> emptyList()
                }
            }
        for (params in lists) {
            val seen = HashSet<String>()
            for (param in params) {
                val taken =
                    param.name in BUILT_IN_TYPES ||
                        param.name in interfaces ||
                        param.name in enums ||
                        classes.find(param.name) != null
                if (!seen.add(param.name) || taken) {
                    error(ErrorCode.E_ALREADY_DECLARED, param.span, "name" to param.name)
                }
            }
        }
    }

    private fun validate(ref: TypeRef?) {
        if (ref == null) return
        val known =
            ref.name in BUILT_IN_TYPES ||
                ref.name in typeVars ||
                ref.name in interfaces ||
                ref.name in enums ||
                classes.find(ref.name) != null
        if (!known) {
            error(ErrorCode.E_UNKNOWN_TYPE, ref.span, "name" to ref.name)
            return
        }
        if (ref.name !in typeVars) visibility(ref.name, ref.span)?.let { errors += it }
        val allowed =
            when (ref.name) {
                "list", "task" -> 1
                "map" -> 2
                in typeVars -> 0
                else -> typeParams(ref.name).size
            }
        // `list`, `map`, `task` and generic types may also be written bare.
        if (ref.args.isNotEmpty() && ref.args.size != allowed) {
            error(ErrorCode.E_TYPE_ARGUMENTS, ref.span, "name" to ref.name, "expected" to "$allowed")
        }
        ref.args.forEach(::validate)
    }

    private fun paramType(
        types: List<TypeRef?>,
        i: Int,
    ): Type = types.getOrNull(i)?.let(::typeOf) ?: ANY

    private fun variable(annotated: Type?) = Variable(annotated ?: ANY, annotated != null)

    // ---- declarations ------------------------------------------------------------------------

    /** Checks the annotations of functions, classes and interfaces, and that overrides agree. */
    private fun declaration(stmt: Stmt) {
        when (stmt) {
            is FuncDecl -> validate(stmt)
            is InterfaceDecl ->
                withTypeVars(stmt.typeParams) {
                    stmt.methods.forEach { m ->
                        m.paramTypes.forEach(::validate)
                        validate(m.returnType)
                    }
                }
            is ClassDecl ->
                withTypeVars(stmt.typeParams) {
                    stmt.superclass?.args?.forEach(::validate)
                    stmt.interfaces.forEach { checkTypeArguments(it) }
                    stmt.fields.forEach { validate(it.type) }
                    stmt.init?.let(::validate)
                    stmt.methods.forEach { validate(it.function) }
                    checkOverrides(stmt)
                    checkContracts(stmt)
                }
            else -> Unit
        }
    }

    private fun checkTypeArguments(ref: NameRef) {
        ref.args.forEach(::validate)
        val expected = typeParams(ref.name).size
        if (ref.args.isNotEmpty() && ref.args.size != expected) {
            error(ErrorCode.E_TYPE_ARGUMENTS, ref.span, "name" to ref.name, "expected" to "$expected")
        }
    }

    private fun validate(decl: FuncDecl) =
        withTypeVars(decl.typeParams) {
            decl.paramTypes.forEach(::validate)
            validate(decl.returnType)
        }

    private fun checkOverrides(decl: ClassDecl) {
        val ancestors = classes.lineage(decl).drop(1)
        val seen = ancestry(own(decl)).toMap()
        for (method in decl.methods) {
            val f = method.function
            val (owner, parent) =
                ancestors.firstNotNullOfOrNull { c ->
                    c.methods.firstOrNull { it.function.name == f.name && !it.isPrivate }?.let { c to it.function }
                } ?: continue
            val bound = seen[owner.name].orEmpty()
            compatible(
                decl,
                f,
                owner.name,
                f.span,
                parent.paramTypes.map { declared(it, bound) },
                declared(parent.returnType, bound),
            )
        }
    }

    /** The class as its own code sees it, with its type parameters left standing. */
    private fun own(decl: ClassDecl) = Type.Instance(decl.name, decl.typeParams.map { Type.Var(it.name) })

    private fun checkContracts(decl: ClassDecl) {
        for (ref in decl.interfaces) {
            val contract = interfaces[ref.name] ?: continue
            val bound = bindings(contract.typeParams, ref.args.map(::typeOf))
            for (required in contract.methods) {
                val f =
                    classes
                        .lineage(decl)
                        .firstNotNullOfOrNull { c ->
                            c.methods.firstOrNull { it.function.name == required.name }
                        }?.function ?: continue
                val span = if (decl.methods.any { it.function === f }) f.span else ref.span
                compatible(
                    decl,
                    f,
                    ref.name,
                    span,
                    required.paramTypes.map { declared(it, bound) },
                    declared(required.returnType, bound),
                )
            }
        }
    }

    /**
     * [method] stands in for one declared by [other], so it must accept everything that one
     * accepts, and return nothing that one would not.
     */
    private fun compatible(
        decl: ClassDecl,
        method: FuncDecl,
        other: String,
        span: Span,
        paramTypes: List<Type>,
        returnType: Type,
    ) = withTypeVars(method.typeParams) {
        val paramsFit =
            method.params.indices.all { fits(paramTypes.getOrElse(it) { ANY }, paramType(method.paramTypes, it)) }
        val resultFits = fits(method.returnType?.let(::typeOf) ?: ANY, returnType)
        if (!paramsFit || !resultFits) {
            error(
                ErrorCode.E_SIGNATURE_MISMATCH,
                span,
                "class" to decl.name,
                "name" to method.name,
                "other" to other,
            )
        }
    }

    // ---- compatibility -----------------------------------------------------------------------

    /** True when a value of type [from] may be used where [to] is expected. */
    private fun fits(
        from: Type,
        to: Type,
    ): Boolean =
        when {
            from == ANY || to == ANY || from == NIL || from == to -> true
            from is Type.ListOf && to is Type.ListOf -> fits(from.item, to.item)
            from is Type.MapOf && to is Type.MapOf -> fits(from.key, to.key) && fits(from.value, to.value)
            from is Type.TaskOf && to is Type.TaskOf -> fits(from.result, to.result)
            from is Type.Instance || from is Type.Interface -> instanceFits(from, to)
            else -> false
        }

    private fun instanceFits(
        from: Type,
        to: Type,
    ): Boolean {
        val (name, args) =
            when (to) {
                ERROR -> {
                    val decl = (from as? Type.Instance)?.let { classes.find(it.name) } ?: return false
                    return classes
                        .lineage(decl)
                        .last()
                        .superclass
                        ?.name == ERROR_CLASS
                }
                is Type.Instance -> to.name to to.args
                is Type.Interface -> to.name to to.args
                else -> return false
            }
        val found = ancestry(from).firstOrNull { it.first == name }?.second ?: return false
        return typeParams(name).withIndex().all { (i, param) ->
            fits(found[param.name] ?: ANY, args.getOrElse(i) { ANY })
        }
    }

    private fun report(
        expected: Type,
        actual: Type,
        span: Span,
        slot: Slot,
    ) {
        if (fits(actual, expected)) return
        error(
            ErrorCode.E_WRONG_TYPE,
            span,
            "reason" to slot.reason,
            "name" to slot.name,
            "position" to "${slot.position}",
            "expected" to "$expected",
            "got" to "$actual",
        )
    }

    /** Checks [expr] where [expected] is required. Literals are checked item by item. */
    private fun expect(
        expr: Expr,
        expected: Type,
        slot: Slot,
    ) {
        when {
            expr is ListLit && expected is Type.ListOf -> expr.items.forEach { expect(it, expected.item, slot) }
            expr is MapLit && expected is Type.MapOf ->
                expr.entries.forEach { (k, v) ->
                    expect(k, expected.key, slot)
                    expect(v, expected.value, slot)
                }
            else -> report(expected, infer(expr), expr.span, slot)
        }
    }

    // ---- scopes ------------------------------------------------------------------------------

    private fun lookup(name: String): Variable? = scopes.asReversed().firstNotNullOfOrNull { it[name] } ?: globals[name]

    private inline fun inScope(body: () -> Unit) {
        scopes.add(HashMap())
        body()
        scopes.removeAt(scopes.size - 1)
    }

    private fun block(body: List<Stmt>) = inScope { body.forEach(::statement) }

    private fun loop(
        variable: String,
        type: Type,
        body: List<Stmt>,
    ) = inScope {
        scopes.last()[variable] = Variable(type, declared = false)
        body.forEach(::statement)
    }

    // ---- statements --------------------------------------------------------------------------

    private fun statement(stmt: Stmt) {
        when (stmt) {
            is Let -> let(stmt)
            is Assign -> assign(stmt)
            is ExprStmt -> infer(stmt.expr)
            is If -> {
                stmt.branches.forEach {
                    infer(it.condition)
                    block(it.body)
                }
                stmt.elseBody?.let(::block)
            }
            is While -> {
                infer(stmt.condition)
                block(stmt.body)
            }
            is ForIn -> {
                val item =
                    when (val source = infer(stmt.iterable)) {
                        is Type.ListOf -> source.item
                        is Type.MapOf -> source.key
                        TEXT -> TEXT
                        else -> ANY
                    }
                loop(stmt.variable, item, stmt.body)
            }
            is ForRange -> {
                infer(stmt.from)
                infer(stmt.to)
                stmt.step?.let(::infer)
                loop(stmt.variable, NUMBER, stmt.body)
            }
            is Repeat -> {
                infer(stmt.count)
                block(stmt.body)
            }
            is Return -> returnStatement(stmt)
            is Throw -> infer(stmt.value)
            is Try -> {
                block(stmt.body)
                stmt.catchBody?.let { loop(stmt.catchVar ?: "_", ANY, it) }
                stmt.finallyBody?.let(::block)
            }
            is FuncDecl -> function(stmt, stmt.name)
            is TestBlock -> function(FuncDecl(stmt.name, emptyList(), stmt.body, stmt.span), stmt.name)
            is ClassDecl -> classDecl(stmt)
            is Break, is Continue, is InterfaceDecl, is EnumDecl -> Unit
        }
    }

    private fun let(stmt: Let) {
        validate(stmt.type)
        val annotated = stmt.type?.let(::typeOf)
        if (annotated != null) {
            expect(stmt.value, annotated, Slot("variable", stmt.name))
        } else {
            infer(stmt.value)
        }
        scopes.last()[stmt.name] = variable(annotated)
    }

    private fun assign(stmt: Assign) {
        val target = stmt.target
        if (target is Member) assignToRecord(target)
        val (expected, name) =
            when (target) {
                is Ident -> {
                    val variable = lookup(target.name)
                    if (variable != null && !variable.declared) variable.type = ANY
                    (variable?.type ?: ANY) to target.name
                }
                is Member -> infer(target) to target.name
                is Index -> infer(target) to "[...]"
                else -> ANY to ""
            }
        val slot = Slot("variable", name)
        if (stmt.op == AssignOp.SET) {
            expect(stmt.value, expected, slot)
        } else {
            // `+=` and `-=` need a value of the same type as the target.
            report(expected, infer(stmt.value), stmt.value.span, slot)
        }
    }

    /** A field of a value known to be a record. `self.x` is reported by the [Resolver]. */
    private fun assignToRecord(target: Member) {
        if (target.target is SelfRef) return
        val owner = infer(target.target) as? Type.Instance ?: return
        val record = classes.find(owner.name)?.takeIf { it.isRecord } ?: return
        if (record.fields.none { it.name == target.name }) return
        error(ErrorCode.E_RECORD_IMMUTABLE, target.span, "record" to record.name, "name" to target.name)
    }

    private fun returnStatement(stmt: Return) {
        val value = stmt.value ?: return
        val declared = returns
        if (declared == null) infer(value) else expect(value, declared.second, Slot("return", declared.first))
    }

    /** A function, method or constructor body. It starts from the top-level variables. */
    private fun function(
        decl: FuncDecl,
        name: String,
    ) = withTypeVars(decl.typeParams) {
        val savedScopes = scopes
        val savedReturns = returns
        scopes = arrayListOf(HashMap())
        returns = decl.returnType?.let { name to typeOf(it) }
        decl.params.forEachIndexed { i, param ->
            scopes.last()[param] = variable(decl.paramTypes.getOrNull(i)?.let(::typeOf))
        }
        decl.body.forEach(::statement)
        scopes = savedScopes
        returns = savedReturns
    }

    private fun classDecl(decl: ClassDecl) =
        withTypeVars(decl.typeParams) {
            classBody(decl)
        }

    private fun classBody(decl: ClassDecl) {
        val savedClass = currentClass
        currentClass = decl
        for (field in decl.fields) {
            val default = field.default ?: continue
            val savedScopes = scopes
            scopes = arrayListOf(HashMap())
            expect(default, field.type?.let(::typeOf) ?: ANY, Slot("variable", field.name))
            scopes = savedScopes
        }
        decl.init?.let { function(it, "init") }
        decl.methods.forEach { function(it.function, it.function.name) }
        currentClass = savedClass
    }

    // ---- expressions -------------------------------------------------------------------------

    /** Checks an expression and returns what is known about its value. */
    private fun infer(expr: Expr): Type =
        when (expr) {
            is IntLit, is FloatLit -> NUMBER
            is StrLit -> TEXT
            is BoolLit -> BOOL
            is NilLit -> NIL
            is Ident -> identifier(expr.name)
            is Binary -> result(expr.op, infer(expr.left), infer(expr.right))
            is Unary -> {
                infer(expr.operand)
                if (expr.op == UnaryOp.NOT) BOOL else NUMBER
            }
            is Call -> call(expr)
            is Index -> index(expr)
            is ListLit -> Type.ListOf(common(expr.items.map(::infer)))
            is MapLit -> {
                val entries = expr.entries.map { (k, v) -> infer(k) to infer(v) }
                Type.MapOf(common(entries.map { it.first }), common(entries.map { it.second }))
            }
            is Lambda -> lambda(expr)
            is Member -> enumMember(expr) ?: member(infer(expr.target), expr.name, expr.span, expr.target is SelfRef)
            is SelfRef -> currentClass?.let(::own) ?: ANY
            is SuperRef -> FUNCTION
            is TaskExpr -> Type.TaskOf(call(expr.call))
            is AwaitExpr -> awaited(expr)
        }

    /** What `Color.RED` or `Color.values` is; null when [expr] is not read from an enum's name. */
    private fun enumMember(expr: Member): Type? {
        val name = (expr.target as? Ident)?.name ?: return null
        if (name !in enums || lookup(name) != null) return null
        val value = Type.Enum(name)
        return if (expr.name == ENUM_VALUES) Type.ListOf(value) else value
    }

    private fun awaited(expr: AwaitExpr): Type =
        when (val task = infer(expr.task)) {
            is Type.TaskOf -> task.result
            ANY, NIL -> ANY
            else -> {
                error(ErrorCode.E_NOT_A_TASK, expr.span, "got" to "$task")
                ANY
            }
        }

    /** The type all of [types] share exactly, or "any". */
    private fun common(types: List<Type>): Type = types.distinct().singleOrNull() ?: ANY

    private fun identifier(name: String): Type {
        val variable = lookup(name)
        return when {
            variable != null -> variable.type
            name in functions || classes.find(name) != null -> FUNCTION
            else -> ANY
        }
    }

    private fun result(
        op: BinaryOp,
        left: Type,
        right: Type,
    ): Type =
        when (op) {
            BinaryOp.EQ, BinaryOp.NEQ, BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE -> BOOL
            BinaryOp.AND, BinaryOp.OR -> BOOL
            BinaryOp.ADD -> if (left == right && (left == NUMBER || left == TEXT)) left else ANY
            else -> if (left == NUMBER && right == NUMBER) NUMBER else ANY
        }

    private fun index(expr: Index): Type {
        val container = infer(expr.target)
        val at = infer(expr.index)
        return when (container) {
            is Type.ListOf -> container.item
            is Type.MapOf -> {
                report(container.key, at, expr.index.span, Slot("key", ""))
                container.value
            }
            TEXT -> TEXT
            else -> ANY
        }
    }

    private fun lambda(expr: Lambda): Type {
        expr.paramTypes.forEach(::validate)
        val savedReturns = returns
        returns = null
        inScope {
            expr.params.forEachIndexed { i, param ->
                scopes.last()[param] = variable(expr.paramTypes.getOrNull(i)?.let(::typeOf))
            }
            expr.body.forEach(::statement)
        }
        returns = savedReturns
        return FUNCTION
    }

    /** The nearest method [name] of [decl] or an ancestor. */
    private fun method(
        decl: ClassDecl,
        name: String,
    ): FuncDecl? =
        classes
            .lineage(decl)
            .firstNotNullOfOrNull { c ->
                c.methods.firstOrNull { it.function.name == name }
            }?.function

    /** The type of `owner.name`, reporting names that the type certainly does not have. */
    private fun member(
        owner: Type,
        name: String,
        span: Span,
        onSelf: Boolean,
    ): Type {
        fun missing(): Type {
            error(ErrorCode.E_NO_SUCH_MEMBER, span, "type" to "$owner", "name" to name)
            return ANY
        }
        return when (owner) {
            is Type.Interface ->
                if (interfaces.getValue(owner.name).methods.any { it.name == name }) FUNCTION else missing()
            is Type.TaskOf -> missing()
            ERROR -> if (name == "message" || name == "kind") TEXT else ANY
            is Type.Enum -> if (name == ENUM_NAME) TEXT else missing()
            is Type.Instance -> {
                val decl = classes.find(owner.name) ?: return ANY
                val field =
                    classes.lineage(decl).firstNotNullOfOrNull { c -> c.fields.firstOrNull { it.name == name } }
                val isError =
                    classes
                        .lineage(decl)
                        .last()
                        .superclass
                        ?.name == ERROR_CLASS
                when {
                    field != null -> declared(field.type, inherited(owner) { c -> field in c.fields })
                    method(decl, name) != null -> FUNCTION
                    isError && (name == "message" || name == "kind") -> TEXT
                    // A method may rely on `self` having something only a subclass provides.
                    onSelf -> ANY
                    else -> missing()
                }
            }
            else -> ANY
        }
    }

    /** The type parameters of the class in [owner]'s lineage that [declares] something. */
    private fun inherited(
        owner: Type.Instance,
        declares: (ClassDecl) -> Boolean,
    ): Map<String, Type> {
        val decl = classes.find(owner.name) ?: return emptyMap()
        val from = classes.lineage(decl).firstOrNull(declares) ?: return emptyMap()
        return ancestry(owner).firstOrNull { it.first == from.name }?.second.orEmpty()
    }

    // ---- calls -------------------------------------------------------------------------------

    private fun call(call: Call): Type =
        when (val callee = call.callee) {
            is Ident -> namedCall(callee.name, call)
            is Member -> methodCall(callee, call)
            is SuperRef -> superCall(callee, call)
            else -> {
                infer(callee)
                arguments(call)
            }
        }

    /** Arguments nothing is known about. */
    private fun arguments(call: Call): Type {
        call.args.forEach(::infer)
        return ANY
    }

    /**
     * Checks the arguments of a call to something declared with these [params] and [types].
     * [bound] holds what the type parameters around it stand for, and the [open] ones are worked
     * out from the arguments. Returns what every parameter stands for in this call.
     */
    private fun arguments(
        call: Call,
        name: String,
        params: List<String>,
        types: List<TypeRef?>,
        bound: Map<String, Type> = emptyMap(),
        open: List<NameRef> = emptyList(),
    ): Map<String, Type> {
        val found = LinkedHashMap(bound)
        open.forEach { found[it.name] = UNBOUND }
        if (call.args.size != params.size) {
            error(
                ErrorCode.E_WRONG_ARG_COUNT,
                call.span,
                "name" to name,
                "expected" to "${params.size}",
                "got" to "${call.args.size}",
            )
            arguments(call)
            return found.mapValues { if (it.value == UNBOUND) ANY else it.value }
        }
        val saved = typeVars
        typeVars = found.keys.toSet()
        val wanted = List(params.size) { paramType(types, it) }
        typeVars = saved
        if (open.isNotEmpty()) call.args.forEachIndexed { i, arg -> unify(wanted[i], infer(arg), found) }
        val result = found.mapValues { if (it.value == UNBOUND) ANY else it.value }
        call.args.forEachIndexed { i, arg ->
            expect(arg, substitute(wanted[i], result), Slot("argument", name, i + 1))
        }
        return result
    }

    private fun namedCall(
        name: String,
        call: Call,
    ): Type {
        if (lookup(name) != null) return arguments(call)
        functions[name]?.let {
            val bound = arguments(call, name, it.params, it.paramTypes, open = it.typeParams)
            return declared(it.returnType, bound)
        }
        classes.find(name)?.let { return construction(it, call) }
        return builtinCall(name, call)
    }

    private fun construction(
        decl: ClassDecl,
        call: Call,
    ): Type {
        val init = classes.lineage(decl).firstNotNullOfOrNull { it.init }
        var bound = emptyMap<String, Type>()
        when {
            decl.isRecord ->
                bound =
                    arguments(
                        call,
                        decl.name,
                        decl.fields.map { it.name },
                        decl.fields.map { it.type },
                        open = decl.typeParams,
                    )
            // Without an `init` the arity was already checked by the resolver.
            init == null -> arguments(call)
            // Only a class's own `init` can say what its type parameters are.
            init === decl.init ->
                bound = arguments(call, decl.name, init.params, init.paramTypes, open = decl.typeParams)
            else -> {
                val above = inherited(Type.Instance(decl.name)) { it.init === init }
                arguments(call, decl.name, init.params, init.paramTypes, above)
            }
        }
        return Type.Instance(decl.name, decl.typeParams.map { bound[it.name] ?: ANY })
    }

    private fun builtinCall(
        name: String,
        call: Call,
    ): Type {
        val args = call.args.map(::infer)
        val first = args.firstOrNull()
        if (name == "pause") return NIL
        // Adding to an annotated list must respect what it holds.
        if (first is Type.ListOf && (name == "push" && args.size == 2 || name == "insert" && args.size == 3)) {
            report(first.item, args.last(), call.args.last().span, Slot("argument", name, args.size))
        }
        return when (name) {
            "len", "num", "int", "abs", "round", "floor", "ceil", "sqrt", "sum", "index_of" -> NUMBER
            "str", "upper", "lower", "trim", "join", "replace", "substr", "type" -> TEXT
            "contains", "has" -> BOOL
            "split", "chars" -> Type.ListOf(TEXT)
            "range" -> Type.ListOf(NUMBER)
            "filter", "sort", "copy" -> first ?: ANY
            ERROR_CLASS -> ERROR
            else -> ANY
        }
    }

    private fun methodCall(
        callee: Member,
        call: Call,
    ): Type {
        val owner = infer(callee.target)
        member(owner, callee.name, callee.span, callee.target is SelfRef)
        if (owner is Type.Interface) {
            val sig = interfaces.getValue(owner.name).methods.firstOrNull { it.name == callee.name }
            if (sig == null) return arguments(call)
            val around = bindings(typeParams(owner.name), owner.args)
            val bound = arguments(call, sig.name, sig.params, sig.paramTypes, around)
            return declared(sig.returnType, bound)
        }
        val instance = owner as? Type.Instance ?: return arguments(call)
        val decl = classes.find(instance.name) ?: return arguments(call)
        val method = method(decl, callee.name) ?: return arguments(call)
        val around = inherited(instance) { c -> c.methods.any { it.function === method } }
        val bound = arguments(call, method.name, method.params, method.paramTypes, around, method.typeParams)
        return declared(method.returnType, bound)
    }

    private fun superCall(
        callee: SuperRef,
        call: Call,
    ): Type {
        val parent = currentClass?.superclass?.let { classes.find(it.name) } ?: return arguments(call)
        val target =
            if (callee.name == "init") {
                classes.lineage(parent).firstNotNullOfOrNull { it.init }
            } else {
                method(parent, callee.name)
            } ?: return arguments(call)
        val self = currentClass?.let(::own) ?: return arguments(call)
        val around =
            inherited(self) { c -> c.init === target || c.methods.any { it.function === target } }
        val bound = arguments(call, callee.name, target.params, target.paramTypes, around, target.typeParams)
        return declared(target.returnType, bound)
    }

    private companion object {
        val BUILT_IN_TYPES = setOf("number", "text", "bool", "function", "list", "map", "task", "any", ERROR_CLASS)

        /** A type parameter that no argument has said anything about yet. */
        val UNBOUND = Type.Simple("?")
    }
}
