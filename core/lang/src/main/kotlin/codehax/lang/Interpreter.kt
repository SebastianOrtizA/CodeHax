package codehax.lang

import kotlin.math.floor

/**
 * Tree-walking interpreter. One instance runs one program once; it is not thread safe.
 *
 * Every statement, loop iteration and call costs a step, so no program can run forever, and
 * collection, text and output sizes are capped by [limits]. All failures are [HaxException]s.
 */
class Interpreter(
    private val program: Program,
    val limits: RunLimits = RunLimits(),
    private val cancelled: () -> Boolean = { false },
    /** Turns a language error into the text `catch` sees as `e.message`. Pass the player's-language formatter here. */
    private val describe: (HaxError) -> String = { it.code.name },
) {
    /** Records the run to be stepped through; null for an ordinary run. */
    internal var tracer: Tracer? = null

    private val out = StringBuilder()
    private var outputLines = 0
    private val root = Environment(null)
    private val globals = Environment(root)
    private var depth = 0
    private var deadline = Long.MAX_VALUE
    private val scheduler =
        Scheduler(
            limits,
            // Each task has its own calls, so their depth and what the debugger sees go with them.
            keep = {
                val mine = depth
                val frames = tracer?.frames
                return@Scheduler {
                    depth = mine
                    if (frames != null) tracer?.frames = frames
                }
            },
            begin = {
                depth = 0
                tracer?.fork()
            },
            cancel = { fail(ErrorCode.E_TIMEOUT, Span(1, 1)) },
        )

    var steps = 0L
        private set

    val output: String get() = out.toString()

    init {
        for ((name, fn) in Builtins.all) root.declare(name, fn)
        root.declare(ERROR_CLASS, errorClass(root))
    }

    /**
     * Runs the top-level statements, then (if [entry] is given) calls that function with [args]
     * and returns its result.
     */
    fun execute(
        entry: String? = null,
        args: List<Any?> = emptyList(),
        test: TestBlock? = null,
    ): Any? {
        deadline = System.nanoTime() + limits.timeoutMs * 1_000_000
        try {
            return run(entry, args, test)
        } finally {
            scheduler.close()
        }
    }

    private fun run(
        entry: String?,
        args: List<Any?>,
        test: TestBlock?,
    ): Any? {
        declareTopLevel()
        tracer?.start(globals, root, declaredNames()) { out.length }
        for (stmt in program.body) {
            val declaration = stmt is FuncDecl || stmt is ClassDecl || stmt is InterfaceDecl || stmt is EnumDecl
            if (!declaration && stmt !is TestBlock) exec(stmt, globals)
        }
        if (test != null) execBlock(test.body, Environment(globals))
        // Tasks that were never awaited run once the program's own code ends.
        scheduler.drain()
        if (entry == null) return null
        val fn = globals.lookup(entry)
        if (fn !is HaxFunction) fail(ErrorCode.E_ENTRY_NOT_FOUND, Span(1, 1), "name" to entry)
        return callFunction(fn, args, Span(1, 1), fromHost = true).also { scheduler.drain() }
    }

    // ---- tasks -------------------------------------------------------------------------------

    private fun startTask(
        expr: TaskExpr,
        env: Environment,
    ): TaskValue {
        // What to call and with what is decided now; only the call itself waits for its turn.
        val call = expr.call
        val fn = eval(call.callee, env)
        val args = ArrayList<Any?>(call.args.size)
        for (arg in call.args) args.add(eval(arg, env))
        tick(expr.span)
        if (scheduler.isFull) fail(ErrorCode.E_TASK_LIMIT, expr.span, "max" to "${limits.maxTasks}")
        return TaskValue(scheduler.start { callFunction(fn, args, call.span, fromHost = true) })
    }

    private fun awaitTask(
        expr: AwaitExpr,
        env: Environment,
    ): Any? {
        val value = eval(expr.task, env)
        val task =
            (value as? TaskValue)?.task
                ?: fail(ErrorCode.E_NOT_A_TASK, expr.span, "got" to Values.typeName(value))
        tick(expr.span)
        if (!scheduler.await(task)) fail(ErrorCode.E_TASK_DEADLOCK, expr.span)
        task.error?.let { throw it }
        return task.result
    }

    internal fun pause(
        ticks: Long,
        span: Span,
    ) {
        tick(span)
        scheduler.pause(ticks)
    }

    private fun declaredNames(): Set<String> =
        program.body.mapNotNullTo(mutableSetOf()) {
            when (it) {
                is FuncDecl -> it.name
                is ClassDecl -> it.name
                is InterfaceDecl -> it.name
                is EnumDecl -> it.name
                else -> null
            }
        }

    /** Functions, interfaces, enums and classes exist before the first statement runs. */
    private fun declareTopLevel() {
        val classes = program.body.filterIsInstance<ClassDecl>().associateBy { it.name }
        for (stmt in program.body) {
            when (stmt) {
                is FuncDecl -> globals.declare(stmt.name, UserFunction(stmt.name, stmt.params, stmt.body, globals))
                is InterfaceDecl -> globals.declare(stmt.name, HaxInterface(stmt.name))
                is EnumDecl -> globals.declare(stmt.name, HaxEnum(stmt.name, stmt.values.map { it.name }))
                else -> Unit
            }
        }
        for (decl in classes.values) declareClass(decl, classes)
    }

    /** A parent is created before its children, wherever it appears in the source. */
    private fun declareClass(
        decl: ClassDecl,
        classes: Map<String, ClassDecl>,
    ): HaxClass {
        (globals.lookup(decl.name) as? HaxClass)?.let { if (it.name != ERROR_CLASS) return it }
        val parent =
            decl.superclass?.let { ref ->
                classes[ref.name]?.let { declareClass(it, classes) }
                    ?: root.lookup(ref.name) as? HaxClass
                    ?: fail(ErrorCode.E_NOT_A_CLASS, ref.span, "name" to ref.name)
            }
        val cls = HaxClass(decl.name, parent, decl.fields, decl.init, decl.methods, globals, decl.isRecord)
        globals.declare(decl.name, cls)
        return cls
    }

    // ---- helpers used by the built-ins -------------------------------------------------------

    internal fun fail(
        code: ErrorCode,
        span: Span,
        vararg details: Pair<String, String>,
    ): Nothing = throw HaxException(HaxError(code, span, details.toMap()))

    internal fun emit(
        text: String,
        span: Span,
    ) {
        out.append(text).append('\n')
        outputLines++
        if (outputLines > limits.maxOutputLines || out.length > limits.maxOutputChars) {
            fail(ErrorCode.E_OUTPUT_LIMIT, span)
        }
    }

    internal fun checkCollection(
        size: Long,
        span: Span,
    ) {
        if (size > limits.maxCollectionSize) fail(ErrorCode.E_MEMORY_LIMIT, span, "what" to "list")
    }

    internal fun checkText(
        length: Long,
        span: Span,
    ) {
        if (length > limits.maxTextLength) fail(ErrorCode.E_MEMORY_LIMIT, span, "what" to "text")
    }

    // ---- steps and time ----------------------------------------------------------------------

    private fun tick(span: Span) {
        if (++steps > limits.maxSteps) fail(ErrorCode.E_STEP_LIMIT, span)
        if ((steps and 1023L) == 0L && (System.nanoTime() > deadline || cancelled())) {
            fail(ErrorCode.E_TIMEOUT, span)
        }
    }

    // ---- statements --------------------------------------------------------------------------

    private fun execBlock(
        body: List<Stmt>,
        env: Environment,
    ): Signal? {
        for (stmt in body) {
            val signal = exec(stmt, env)
            if (signal != null) return signal
        }
        return null
    }

    private fun exec(
        stmt: Stmt,
        env: Environment,
    ): Signal? {
        tick(stmt.span)
        if (stmt.runs) tracer?.at(stmt.span, env)
        when (stmt) {
            is Let -> {
                val value = stmt.value
                // A lambda bound by `let` takes the variable's name, which makes error messages readable.
                env.declare(stmt.name, if (value is Lambda) lambda(value, env, stmt.name) else eval(value, env))
            }
            is Throw -> throwValue(eval(stmt.value, env), stmt.span)
            is Try -> return execTry(stmt, env)
            is Assign -> assign(stmt, env)
            is ExprStmt -> eval(stmt.expr, env)
            is If -> {
                for (branch in stmt.branches) {
                    val holds = condition(branch.condition, env)
                    tracer?.note(TraceNote.Condition(holds))
                    if (holds) return execBlock(branch.body, Environment(env))
                }
                return stmt.elseBody?.let { execBlock(it, Environment(env)) }
            }
            is While -> return execWhile(stmt, env)
            is ForIn -> return execForIn(stmt, env)
            is ForRange -> return execForRange(stmt, env)
            is Repeat -> return execRepeat(stmt, env)
            is Return -> return ReturnSignal(stmt.value?.let { eval(it, env) })
            is Break -> return BreakSignal
            is Continue -> return ContinueSignal
            is FuncDecl, is ClassDecl, is InterfaceDecl, is EnumDecl -> Unit // declared before the program starts
            is TestBlock -> Unit // only run when the host asks, see [execute]
        }
        return null
    }

    private fun lambda(
        expr: Lambda,
        env: Environment,
        name: String = "lambda",
    ) = UserFunction(name, expr.params, expr.body, env)

    private fun throwValue(
        value: Any?,
        span: Span,
    ): Nothing {
        if (value !is HaxObject || !value.cls.isError) {
            fail(ErrorCode.E_THROW_NOT_ERROR, span, "got" to Values.typeName(value))
        }
        // Re-throwing an error the language raised keeps its original code and position.
        val error =
            value.original ?: HaxError(
                ErrorCode.E_UNCAUGHT,
                span,
                mapOf(
                    "kind" to Values.show(value.fields["kind"]),
                    "message" to Values.show(value.fields["message"]),
                ),
            )
        throw HaxException(error, value)
    }

    /** What `catch` receives: the thrown object, or a new `Error` describing a language error. */
    private fun errorValueOf(e: HaxException): HaxObject =
        e.value ?: HaxObject(root.lookup(ERROR_CLASS) as HaxClass, e.error).also {
            it.fields["message"] = describe(e.error)
            it.fields["kind"] = e.error.code.name
        }

    /**
     * `try`: run the body; if it raises a catchable error, run the handler with the error bound to
     * the catch variable; always run `finally`, even after `return`/`break`/an uncaught error.
     */
    private fun execTry(
        stmt: Try,
        env: Environment,
    ): Signal? {
        var signal: Signal? = null
        var pending: HaxException? = null
        val depth = tracer?.depth ?: 0
        try {
            signal = execBlock(stmt.body, Environment(env))
        } catch (e: HaxException) {
            if (stmt.catchBody != null && e.error.code.isCatchable) {
                tracer?.unwind(depth)
                tracer?.note(TraceNote.Caught)
                try {
                    val scope = Environment(env)
                    scope.declare(stmt.catchVar ?: "_", errorValueOf(e))
                    signal = execBlock(stmt.catchBody, scope)
                } catch (inner: HaxException) {
                    pending = inner
                }
            } else {
                pending = e
            }
        }
        if (stmt.finallyBody != null) {
            // A return/break inside `finally` replaces whatever was pending, as in Java.
            val finalSignal = execBlock(stmt.finallyBody, Environment(env))
            if (finalSignal != null) return finalSignal
        }
        if (pending != null) throw pending
        return signal
    }

    private fun execWhile(
        stmt: While,
        env: Environment,
    ): Signal? {
        while (true) {
            val holds = condition(stmt.condition, env)
            tracer?.note(TraceNote.Condition(holds))
            if (!holds) break
            tick(stmt.span)
            val scope = Environment(env)
            val signal = execBlock(stmt.body, scope)
            if (signal === BreakSignal) break
            if (signal is ReturnSignal) return signal
            // Back to the top, where the condition is checked again.
            tracer?.at(stmt.span, scope)
        }
        return null
    }

    private fun execForIn(
        stmt: ForIn,
        env: Environment,
    ): Signal? {
        val source = eval(stmt.iterable, env)
        val items: List<Any?> =
            when (source) {
                is List<*> -> source
                is String -> source.map { it.toString() }
                is Map<*, *> -> ArrayList(source.keys)
                else -> fail(ErrorCode.E_NOT_ITERABLE, stmt.span, "type" to Values.typeName(source))
            }
        var i = 0
        // Lists are walked by position so that items pushed during the loop are visited too.
        while (i < items.size) {
            tick(stmt.span)
            val scope = Environment(env)
            scope.declare(stmt.variable, items[i++])
            tracer?.note(TraceNote.LoopTurn)
            val signal = execBlock(stmt.body, scope)
            if (signal === BreakSignal) break
            if (signal is ReturnSignal) return signal
            tracer?.at(stmt.span, scope)
        }
        tracer?.note(TraceNote.LoopDone)
        return null
    }

    private fun execForRange(
        stmt: ForRange,
        env: Environment,
    ): Signal? {
        val from = number(eval(stmt.from, env), stmt.span)
        val to = number(eval(stmt.to, env), stmt.span)
        val step = stmt.step?.let { number(eval(it, env), stmt.span) } ?: 1L
        if (Values.compareNumbers(step, 0L) == 0) {
            fail(ErrorCode.E_BAD_ARGUMENT, stmt.span, "function" to "for", "reason" to "zero_step")
        }
        val ascending = Values.compareNumbers(step, 0L) > 0
        var k = 0L
        while (true) {
            val value: Number =
                if (from is Long && to is Long && step is Long) {
                    val v = from + k * step
                    if (if (ascending) v > to else v < to) break
                    v
                } else {
                    val v = from.toDouble() + k * step.toDouble()
                    if (if (ascending) v > to.toDouble() else v < to.toDouble()) break
                    v
                }
            tick(stmt.span)
            val scope = Environment(env)
            scope.declare(stmt.variable, value)
            tracer?.note(TraceNote.LoopTurn)
            val signal = execBlock(stmt.body, scope)
            if (signal === BreakSignal) break
            if (signal is ReturnSignal) return signal
            tracer?.at(stmt.span, scope)
            k++
        }
        tracer?.note(TraceNote.LoopDone)
        return null
    }

    private fun execRepeat(
        stmt: Repeat,
        env: Environment,
    ): Signal? {
        val count = integer(eval(stmt.count, env), stmt.span)
        if (count < 0) {
            fail(ErrorCode.E_BAD_ARGUMENT, stmt.span, "function" to "repeat", "reason" to "negative")
        }
        var i = 0L
        while (i++ < count) {
            tick(stmt.span)
            val scope = Environment(env)
            tracer?.note(TraceNote.LoopTurn)
            val signal = execBlock(stmt.body, scope)
            if (signal === BreakSignal) break
            if (signal is ReturnSignal) return signal
            tracer?.at(stmt.span, scope)
        }
        tracer?.note(TraceNote.LoopDone)
        return null
    }

    private fun assign(
        stmt: Assign,
        env: Environment,
    ) {
        val op =
            when (stmt.op) {
                AssignOp.SET -> null
                AssignOp.ADD -> BinaryOp.ADD
                AssignOp.SUB -> BinaryOp.SUB
            }
        when (val target = stmt.target) {
            is Ident -> {
                val value =
                    if (op == null) {
                        eval(stmt.value, env)
                    } else {
                        binary(op, lookup(target, env), eval(stmt.value, env), stmt.span)
                    }
                if (!env.assign(target.name, value)) {
                    fail(ErrorCode.E_ASSIGN_UNDECLARED, target.span, "name" to target.name, "reason" to "plain")
                }
            }
            is Index -> {
                val container = eval(target.target, env)
                val position = eval(target.index, env)
                val value =
                    if (op == null) {
                        eval(stmt.value, env)
                    } else {
                        binary(op, index(container, position, target.span), eval(stmt.value, env), stmt.span)
                    }
                setIndex(container, position, value, target.span)
            }
            is Member -> assignMember(target, op, stmt, env)
            else -> fail(ErrorCode.E_BAD_ASSIGN_TARGET, stmt.span)
        }
    }

    private fun assignMember(
        target: Member,
        op: BinaryOp?,
        stmt: Assign,
        env: Environment,
    ) {
        val owner = eval(target.target, env)
        val name = target.name
        if (owner !is HaxObject) {
            fail(ErrorCode.E_CANNOT_ASSIGN_MEMBER, target.span, "type" to Values.typeName(owner))
        }
        val (declaring, field) =
            owner.cls.findField(name) ?: run {
                if (owner.cls.findMethod(name) != null) {
                    fail(ErrorCode.E_CANNOT_ASSIGN_MEMBER, target.span, "name" to name, "reason" to "method")
                }
                noSuchMember(owner, name, target.span)
            }
        if (owner.cls.isRecord) {
            fail(ErrorCode.E_RECORD_IMMUTABLE, target.span, "record" to owner.cls.name, "name" to name)
        }
        if (field.isPrivate && env.owner !== declaring) privateMember(declaring, name, target.span)
        // The fields of an error are read-only except to the error class's own methods.
        if (declaring.name == ERROR_CLASS && env.owner?.isError != true) {
            fail(ErrorCode.E_CANNOT_ASSIGN_MEMBER, target.span, "type" to Values.typeName(owner))
        }
        owner.fields[name] =
            if (op == null) {
                eval(stmt.value, env)
            } else {
                binary(op, owner.fields[name], eval(stmt.value, env), stmt.span)
            }
    }

    // ---- expressions -------------------------------------------------------------------------

    private fun eval(
        expr: Expr,
        env: Environment,
    ): Any? =
        when (expr) {
            is IntLit -> expr.value
            is FloatLit -> expr.value
            is StrLit -> expr.value
            is BoolLit -> expr.value
            is NilLit -> null
            is Ident -> lookup(expr, env)
            is Binary -> evalBinary(expr, env)
            is Unary -> evalUnary(expr, env)
            is Call -> evalCall(expr, env)
            is TaskExpr -> startTask(expr, env)
            is AwaitExpr -> awaitTask(expr, env)
            is Index -> index(eval(expr.target, env), eval(expr.index, env), expr.span)
            is Lambda -> lambda(expr, env)
            is Member -> member(eval(expr.target, env), expr.name, expr.span, env)
            is SelfRef -> env.lookup("self")
            is SuperRef -> superMethod(expr, env)
            is ListLit -> {
                checkCollection(expr.items.size.toLong(), expr.span)
                val items = ArrayList<Any?>(expr.items.size)
                for (item in expr.items) items.add(eval(item, env))
                items
            }
            is MapLit -> {
                checkCollection(expr.entries.size.toLong(), expr.span)
                val map = LinkedHashMap<Any, Any?>()
                for ((k, v) in expr.entries) map[key(eval(k, env), expr.span)] = eval(v, env)
                map
            }
        }

    /** `owner.name`: a field's value, or a method bound to the object. */
    private fun member(
        owner: Any?,
        name: String,
        span: Span,
        env: Environment,
    ): Any? {
        if (owner is Expectation) return Matchers.bind(owner, name) ?: noSuchMember(owner, name, span)
        if (owner is HaxEnum) {
            if (name == ENUM_VALUES) return ArrayList<Any?>(owner.values.values)
            return owner.values[name]
                ?: fail(ErrorCode.E_NO_SUCH_MEMBER, span, "type" to owner.name, "name" to name)
        }
        if (owner is HaxEnumValue && name == ENUM_NAME) return owner.name
        if (owner !is HaxObject) noSuchMember(owner, name, span)
        // A class's own private method wins over a method of the same name in a subclass.
        val caller = env.owner
        val ownPrivate = caller?.ownMethod(name)?.takeIf { it.isPrivate && owner.cls.isSubclassOf(caller) }
        if (ownPrivate != null) return caller.bind(ownPrivate.function, owner)
        owner.cls.findField(name)?.let { (declaring, field) ->
            if (field.isPrivate && caller !== declaring) privateMember(declaring, name, span)
            return owner.fields[name]
        }
        val (declaring, method) = owner.cls.findMethod(name) ?: noSuchMember(owner, name, span)
        if (method.isPrivate && caller !== declaring) privateMember(declaring, name, span)
        return declaring.bind(method.function, owner)
    }

    private fun superMethod(
        expr: SuperRef,
        env: Environment,
    ): UserFunction {
        val self = env.lookup("self") as HaxObject
        val parent = env.owner?.parent ?: fail(ErrorCode.E_NO_SUPERCLASS, expr.span)
        if (expr.name == "init") {
            val (declaring, init) = parent.findInit() ?: noSuchMember(self, "init", expr.span)
            return declaring.bind(init, self)
        }
        val (declaring, method) = parent.findMethod(expr.name) ?: noSuchMember(self, expr.name, expr.span)
        if (method.isPrivate) privateMember(declaring, expr.name, expr.span)
        return declaring.bind(method.function, self)
    }

    private fun noSuchMember(
        owner: Any?,
        name: String,
        span: Span,
    ): Nothing = fail(ErrorCode.E_NO_SUCH_MEMBER, span, "type" to Values.typeName(owner), "name" to name)

    private fun privateMember(
        declaring: HaxClass,
        name: String,
        span: Span,
    ): Nothing = fail(ErrorCode.E_PRIVATE_MEMBER, span, "class" to declaring.name, "name" to name)

    /** Creates an object: fields get their defaults, parents first, then the constructor runs. */
    private fun construct(
        cls: HaxClass,
        args: List<Any?>,
        span: Span,
    ): HaxObject {
        val obj = HaxObject(cls)
        if (cls.isRecord) {
            if (args.size != cls.fields.size) wrongArgCount(cls.name, "${cls.fields.size}", args.size, span)
            cls.fields.forEachIndexed { i, field -> obj.fields[field.name] = args[i] }
            return obj
        }
        // A field default can construct objects too, so construction counts toward the call depth.
        if (depth >= limits.maxCallDepth) fail(ErrorCode.E_RECURSION_DEPTH, span)
        depth++
        try {
            for (c in cls.lineage.asReversed()) {
                for (field in c.fields) {
                    obj.fields[field.name] = field.default?.let { eval(it, Environment(c.scope)) }
                }
            }
        } finally {
            depth--
        }
        if (cls.isError) obj.fields["kind"] = cls.name
        val init = cls.findInit()
        val expected = init?.second?.params?.size ?: 0
        if (args.size != expected) wrongArgCount(cls.name, "$expected", args.size, span)
        if (init != null) callFunction(init.first.bind(init.second, obj), args, span)
        return obj
    }

    private fun wrongArgCount(
        name: String,
        expected: String,
        got: Int,
        span: Span,
    ): Nothing = fail(ErrorCode.E_WRONG_ARG_COUNT, span, "name" to name, "expected" to expected, "got" to "$got")

    private fun lookup(
        ident: Ident,
        env: Environment,
    ): Any? {
        val value = env.lookup(ident.name)
        if (value === Environment.UNDEFINED) {
            fail(ErrorCode.E_UNDEFINED_VAR, ident.span, "name" to ident.name, "reason" to "plain")
        }
        return value
    }

    private fun condition(
        expr: Expr,
        env: Environment,
    ): Boolean = bool(eval(expr, env), expr.span)

    private fun bool(
        v: Any?,
        span: Span,
    ): Boolean = v as? Boolean ?: fail(ErrorCode.E_EXPECTED_BOOL, span, "got" to Values.typeName(v))

    private fun number(
        v: Any?,
        span: Span,
    ): Number = v as? Number ?: fail(ErrorCode.E_EXPECTED_NUMBER, span, "got" to Values.typeName(v))

    private fun integer(
        v: Any?,
        span: Span,
    ): Long =
        Values.asIntegral(v) ?: if (v is Number) {
            fail(ErrorCode.E_EXPECTED_INTEGER, span, "got" to Values.show(v))
        } else {
            fail(ErrorCode.E_EXPECTED_NUMBER, span, "got" to Values.typeName(v))
        }

    private fun key(
        v: Any?,
        span: Span,
    ): Any = Values.normalizeKey(v) ?: fail(ErrorCode.E_UNHASHABLE_KEY, span, "type" to Values.typeName(v))

    private fun evalBinary(
        expr: Binary,
        env: Environment,
    ): Any? {
        when (expr.op) {
            BinaryOp.AND ->
                return condition(expr.left, env) && condition(expr.right, env)
            BinaryOp.OR ->
                return condition(expr.left, env) || condition(expr.right, env)
            else -> Unit
        }
        val left = eval(expr.left, env)
        val right = eval(expr.right, env)
        return binary(expr.op, left, right, expr.span)
    }

    private fun evalUnary(
        expr: Unary,
        env: Environment,
    ): Any? {
        val v = eval(expr.operand, env)
        return when (expr.op) {
            UnaryOp.NOT -> !bool(v, expr.operand.span)
            UnaryOp.NEG ->
                when (v) {
                    is Long -> if (v == Long.MIN_VALUE) fail(ErrorCode.E_INT_OVERFLOW, expr.span) else -v
                    is Double -> -v
                    else ->
                        fail(
                            ErrorCode.E_TYPE_MISMATCH,
                            expr.span,
                            "op" to "-",
                            "left" to Values.typeName(v),
                            "reason" to "unary",
                        )
                }
        }
    }

    private fun evalCall(
        expr: Call,
        env: Environment,
    ): Any? {
        val fn = eval(expr.callee, env)
        val args = ArrayList<Any?>(expr.args.size)
        for (arg in expr.args) args.add(eval(arg, env))
        return callFunction(fn, args, expr.span)
    }

    internal fun callFunction(
        fn: Any?,
        args: List<Any?>,
        span: Span,
        fromHost: Boolean = false,
    ): Any? {
        tick(span)
        when (fn) {
            is BuiltinFunction -> {
                if (args.size < fn.minArgs || args.size > fn.maxArgs) {
                    wrongArgCount(fn.name, arity(fn), args.size, span)
                }
                return fn.impl(CallContext(this, fn.name, args, span))
            }
            is UserFunction -> {
                val params = fn.params
                if (args.size != params.size) wrongArgCount(fn.name, "${params.size}", args.size, span)
                if (depth >= limits.maxCallDepth) fail(ErrorCode.E_RECURSION_DEPTH, span)
                val scope = Environment(fn.closure)
                for (i in params.indices) scope.declare(params[i], args[i])
                depth++
                tracer?.enter(callLabel(fn, args), scope)
                try {
                    val result = (execBlock(fn.body, scope) as? ReturnSignal)?.value
                    // Not reached on an error, which leaves the calls standing to be looked at.
                    tracer?.exit(result, span.takeUnless { fromHost })
                    return result
                } finally {
                    depth--
                }
            }
            is HaxClass -> return construct(fn, args, span)
            else -> fail(ErrorCode.E_NOT_CALLABLE, span, "type" to Values.typeName(fn))
        }
    }

    /** `sum_to(3)`, or `Circle.area()` for a method. */
    private fun callLabel(
        fn: UserFunction,
        args: List<Any?>,
    ): String {
        val self = fn.closure.lookup("self") as? HaxObject
        val owner = self?.let { "${it.cls.name}." }.orEmpty()
        return owner + fn.name + args.joinToString(", ", "(", ")") { Tracer.brief(it) }
    }

    private fun arity(fn: BuiltinFunction): String =
        when {
            fn.minArgs == fn.maxArgs -> "${fn.minArgs}"
            fn.maxArgs == Int.MAX_VALUE -> "${fn.minArgs}+"
            else -> "${fn.minArgs} to ${fn.maxArgs}"
        }

    // ---- indexing ----------------------------------------------------------------------------

    private fun position(
        v: Any?,
        size: Int,
        span: Span,
    ): Int {
        val i = integer(v, span)
        if (i < 0 || i >= size) {
            fail(ErrorCode.E_INDEX_OUT_OF_RANGE, span, "index" to "$i", "length" to "$size")
        }
        return i.toInt()
    }

    internal fun index(
        container: Any?,
        at: Any?,
        span: Span,
    ): Any? =
        when (container) {
            is List<*> -> container[position(at, container.size, span)]
            is String -> container[position(at, container.length, span)].toString()
            is Map<*, *> -> {
                val k = key(at, span)
                if (!container.containsKey(k)) {
                    fail(ErrorCode.E_KEY_NOT_FOUND, span, "key" to Values.show(k, quoted = true))
                }
                container[k]
            }
            else -> fail(ErrorCode.E_CANNOT_INDEX, span, "type" to Values.typeName(container))
        }

    @Suppress("UNCHECKED_CAST")
    private fun setIndex(
        container: Any?,
        at: Any?,
        value: Any?,
        span: Span,
    ) {
        when (container) {
            is MutableList<*> -> (container as MutableList<Any?>)[position(at, container.size, span)] = value
            is MutableMap<*, *> -> {
                val map = container as MutableMap<Any, Any?>
                val k = key(at, span)
                if (!map.containsKey(k)) checkCollection(map.size + 1L, span)
                map[k] = value
            }
            else -> fail(ErrorCode.E_CANNOT_ASSIGN_INDEX, span, "type" to Values.typeName(container))
        }
    }

    // ---- operators ---------------------------------------------------------------------------

    internal fun binary(
        op: BinaryOp,
        l: Any?,
        r: Any?,
        span: Span,
    ): Any? =
        when (op) {
            BinaryOp.EQ -> Values.equal(l, r)
            BinaryOp.NEQ -> !Values.equal(l, r)
            BinaryOp.LT, BinaryOp.LE, BinaryOp.GT, BinaryOp.GE -> compare(op, l, r, span)
            BinaryOp.ADD -> add(l, r, span)
            BinaryOp.AND, BinaryOp.OR -> fail(ErrorCode.E_INTERNAL, span, "detail" to "logic operator in binary()")
            else -> arithmetic(op, l, r, span)
        }

    private fun mismatch(
        op: BinaryOp,
        l: Any?,
        r: Any?,
        span: Span,
        reason: String? = null,
    ): Nothing {
        val details = mutableListOf("op" to op.symbol, "left" to Values.typeName(l), "right" to Values.typeName(r))
        if (reason != null) details += "reason" to reason
        fail(ErrorCode.E_TYPE_MISMATCH, span, *details.toTypedArray())
    }

    private fun compare(
        op: BinaryOp,
        l: Any?,
        r: Any?,
        span: Span,
    ): Boolean {
        val c =
            when {
                l is Number && r is Number -> Values.compareNumbers(l, r)
                l is String && r is String -> l.compareTo(r)
                else -> mismatch(op, l, r, span)
            }
        return when (op) {
            BinaryOp.LT -> c < 0
            BinaryOp.LE -> c <= 0
            BinaryOp.GT -> c > 0
            else -> c >= 0
        }
    }

    private fun add(
        l: Any?,
        r: Any?,
        span: Span,
    ): Any {
        if (l is String && r is String) {
            checkText(l.length.toLong() + r.length, span)
            return l + r
        }
        if (l is Number && r is Number) return arithmetic(BinaryOp.ADD, l, r, span)
        val textAndNumber = (l is String && r is Number) || (l is Number && r is String)
        mismatch(BinaryOp.ADD, l, r, span, if (textAndNumber) "use_str" else null)
    }

    private fun arithmetic(
        op: BinaryOp,
        l: Any?,
        r: Any?,
        span: Span,
    ): Any {
        if (l !is Number || r !is Number) mismatch(op, l, r, span)
        if (l is Long && r is Long) return longArithmetic(op, l, r, span)
        return doubleArithmetic(op, l.toDouble(), r.toDouble(), span)
    }

    private fun longArithmetic(
        op: BinaryOp,
        a: Long,
        b: Long,
        span: Span,
    ): Any {
        try {
            return when (op) {
                BinaryOp.ADD -> Math.addExact(a, b)
                BinaryOp.SUB -> Math.subtractExact(a, b)
                BinaryOp.MUL -> Math.multiplyExact(a, b)
                BinaryOp.DIV -> {
                    if (b == 0L) fail(ErrorCode.E_DIV_ZERO, span)
                    a.toDouble() / b.toDouble()
                }
                BinaryOp.IDIV -> {
                    if (b == 0L) fail(ErrorCode.E_DIV_ZERO, span)
                    if (a == Long.MIN_VALUE && b == -1L) fail(ErrorCode.E_INT_OVERFLOW, span)
                    Math.floorDiv(a, b)
                }
                BinaryOp.MOD -> {
                    if (b == 0L) fail(ErrorCode.E_DIV_ZERO, span)
                    Math.floorMod(a, b)
                }
                BinaryOp.POW -> longPower(a, b, span)
                else -> fail(ErrorCode.E_INTERNAL, span, "detail" to "bad long op ${op.symbol}")
            }
        } catch (e: ArithmeticException) {
            fail(ErrorCode.E_INT_OVERFLOW, span)
        }
    }

    private fun longPower(
        base: Long,
        exponent: Long,
        span: Span,
    ): Any {
        if (exponent < 0) {
            if (base == 0L) fail(ErrorCode.E_DIV_ZERO, span)
            return finite(Math.pow(base.toDouble(), exponent.toDouble()), span)
        }
        var result = 1L
        var b = base
        var e = exponent
        while (e > 0) {
            if ((e and 1L) == 1L) result = Math.multiplyExact(result, b)
            e = e shr 1
            if (e > 0) b = Math.multiplyExact(b, b)
        }
        return result
    }

    private fun doubleArithmetic(
        op: BinaryOp,
        a: Double,
        b: Double,
        span: Span,
    ): Any {
        val result =
            when (op) {
                BinaryOp.ADD -> a + b
                BinaryOp.SUB -> a - b
                BinaryOp.MUL -> a * b
                BinaryOp.DIV -> {
                    if (b == 0.0) fail(ErrorCode.E_DIV_ZERO, span)
                    a / b
                }
                BinaryOp.IDIV -> {
                    if (b == 0.0) fail(ErrorCode.E_DIV_ZERO, span)
                    floor(a / b)
                }
                BinaryOp.MOD -> {
                    if (b == 0.0) fail(ErrorCode.E_DIV_ZERO, span)
                    a - b * floor(a / b)
                }
                BinaryOp.POW -> {
                    if (a == 0.0 && b < 0) fail(ErrorCode.E_DIV_ZERO, span)
                    Math.pow(a, b)
                }
                else -> fail(ErrorCode.E_INTERNAL, span, "detail" to "bad double op ${op.symbol}")
            }
        return finite(result, span)
    }

    internal fun finite(
        d: Double,
        span: Span,
    ): Double {
        if (d.isNaN() || d.isInfinite()) fail(ErrorCode.E_INT_OVERFLOW, span)
        return d
    }
}

/** Whether a statement does something when its turn comes, and so is a step. */
private val Stmt.runs: Boolean
    get() =
        when (this) {
            is FuncDecl, is ClassDecl, is InterfaceDecl, is EnumDecl, is TestBlock -> false
            else -> true
        }
