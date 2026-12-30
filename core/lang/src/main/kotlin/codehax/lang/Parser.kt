package codehax.lang

import codehax.lang.TokenType.AND
import codehax.lang.TokenType.ASSIGN
import codehax.lang.TokenType.BREAK
import codehax.lang.TokenType.COMMA
import codehax.lang.TokenType.CONTINUE
import codehax.lang.TokenType.DO
import codehax.lang.TokenType.ELIF
import codehax.lang.TokenType.ELSE
import codehax.lang.TokenType.END
import codehax.lang.TokenType.EOF
import codehax.lang.TokenType.EQ
import codehax.lang.TokenType.FALSE
import codehax.lang.TokenType.FOR
import codehax.lang.TokenType.FROM
import codehax.lang.TokenType.FUNC
import codehax.lang.TokenType.GE
import codehax.lang.TokenType.GT
import codehax.lang.TokenType.IDENT
import codehax.lang.TokenType.IF
import codehax.lang.TokenType.IN
import codehax.lang.TokenType.LBRACE
import codehax.lang.TokenType.LBRACKET
import codehax.lang.TokenType.LE
import codehax.lang.TokenType.LET
import codehax.lang.TokenType.LPAREN
import codehax.lang.TokenType.LT
import codehax.lang.TokenType.MINUS
import codehax.lang.TokenType.MINUSEQ
import codehax.lang.TokenType.NEQ
import codehax.lang.TokenType.NEWLINE
import codehax.lang.TokenType.NIL
import codehax.lang.TokenType.NOT
import codehax.lang.TokenType.NUMBER
import codehax.lang.TokenType.OR
import codehax.lang.TokenType.PERCENT
import codehax.lang.TokenType.PLUS
import codehax.lang.TokenType.PLUSEQ
import codehax.lang.TokenType.RBRACE
import codehax.lang.TokenType.RBRACKET
import codehax.lang.TokenType.REPEAT
import codehax.lang.TokenType.RETURN
import codehax.lang.TokenType.RPAREN
import codehax.lang.TokenType.SLASH
import codehax.lang.TokenType.SLASHSLASH
import codehax.lang.TokenType.STAR
import codehax.lang.TokenType.STARSTAR
import codehax.lang.TokenType.STEP
import codehax.lang.TokenType.STRING
import codehax.lang.TokenType.THEN
import codehax.lang.TokenType.TIMES
import codehax.lang.TokenType.TO
import codehax.lang.TokenType.TRUE
import codehax.lang.TokenType.WHILE

/** The result of parsing. [program] is best-effort when [errors] is not empty. */
data class ParseResult(
    val program: Program,
    val errors: List<HaxError>,
    val imports: List<Import> = emptyList(),
    /** Set for a file that starts with `module name`. */
    val module: NameRef? = null,
    /** The names declared with `private` at the top level of a module. */
    val privates: Set<String> = emptySet(),
) {
    val ok: Boolean get() = errors.isEmpty()
}

/** Thrown inside the parser to unwind to the nearest statement boundary; never escapes [Parser]. */
private class ParseException(val error: HaxError) : RuntimeException(null, null, false, false)

/**
 * Recursive-descent parser for Hax: variables, control flow, functions, classes, interfaces and
 * expressions. and `test` blocks.
 *
 * Errors do not stop parsing: the parser records the error, skips to the end of the line and
 * carries on, so several problems can be reported from one run.
 */
class Parser(private val tokens: List<Token>) {
    /** Set to learn where the names and statements are. */
    internal var index: NameIndex? = null

    private var current = 0
    private var blockDepth = 0
    private val errors = mutableListOf<HaxError>()
    private val imports = mutableListOf<Import>()
    private var module: NameRef? = null
    private val privates = mutableSetOf<String>()

    fun parse(): ParseResult {
        val body = mutableListOf<Stmt>()
        skipNewlines()
        if (declares(Keywords.MODULE)) moduleOrRecover()
        while (!check(EOF)) {
            when {
                check(TokenType.IMPORT) -> importOrRecover()
                declares(Keywords.MODULE) -> {
                    errors += HaxError(ErrorCode.E_MODULE_NOT_FIRST, peek().span)
                    synchronize()
                }
                check(TokenType.PRIVATE) -> privateOrRecover()?.let(body::add)
                else -> statementOrRecover()?.let(body::add)
            }
            skipNewlines()
        }
        return ParseResult(Program(body), errors.toList(), imports.toList(), module, privates.toSet())
    }

    private fun moduleOrRecover() {
        try {
            advance()
            val name = expectName()
            endOfStatement()
            module = NameRef(name.text, name.span)
        } catch (e: ParseException) {
            errors += e.error
            synchronize()
        }
    }

    /** `private` before a declaration at the top level of a module keeps it to that module. */
    private fun privateOrRecover(): Stmt? {
        val keyword = advance()
        if (module == null) errors += HaxError(ErrorCode.E_PRIVATE_OUTSIDE_MODULE, keyword.span)
        val stmt = statementOrRecover()
        val name =
            when (stmt) {
                is FuncDecl -> stmt.name
                is ClassDecl -> stmt.name
                is InterfaceDecl -> stmt.name
                is EnumDecl -> stmt.name
                is Let -> stmt.name
                null -> null
                else -> {
                    errors += HaxError(ErrorCode.E_PRIVATE_OUTSIDE_MODULE, keyword.span, mapOf("reason" to "what"))
                    null
                }
            }
        name?.let(privates::add)
        return stmt
    }

    private fun <T> scoped(body: () -> T): T = index?.scoped(body) ?: body()

    // ---- statements -------------------------------------------------------------------------

    private fun statementOrRecover(): Stmt? =
        try {
            val first = peek()
            val stmt = statement()
            index?.run { statements += NameIndex.Statement(first, tokens[current - 1], block, lambdas, stmt) }
            endOfStatement()
            stmt
        } catch (e: ParseException) {
            errors += e.error
            synchronize()
            null
        }

    private fun importOrRecover() {
        try {
            val keyword = advance()
            val name = expectName()
            endOfStatement()
            val length = name.span.col + name.span.length - keyword.span.col
            imports += Import(name.text, keyword.span.copy(length = length))
        } catch (e: ParseException) {
            errors += e.error
            synchronize()
        }
    }

    /** Skips to just past the end of the current line. Always makes progress unless at EOF. */
    private fun synchronize() {
        while (!check(EOF) && !check(NEWLINE)) advance()
        if (check(NEWLINE)) advance()
    }

    private fun endOfStatement() {
        when {
            match(NEWLINE) -> Unit
            check(EOF) || atBlockEnd() -> Unit
            else -> throw unexpected("end of line")
        }
    }

    private fun statement(): Stmt {
        val token = peek()
        return when (token.type) {
            LET -> letStatement()
            FUNC -> funcStatement()
            TokenType.CLASS -> classStatement()
            TokenType.INTERFACE -> interfaceStatement()
            TokenType.TEST -> testStatement()
            TokenType.IMPORT ->
                throw ParseException(HaxError(ErrorCode.E_IMPORT_NOT_TOP_LEVEL, token.span))
            IF -> ifStatement()
            WHILE -> whileStatement()
            FOR -> forStatement()
            REPEAT -> repeatStatement()
            RETURN -> returnStatement()
            BREAK -> Break(advance().span)
            CONTINUE -> Continue(advance().span)
            TokenType.TRY -> tryStatement()
            TokenType.THROW -> Throw(advance().let { expression() }, token.span)
            END, ELIF, ELSE, TokenType.CATCH, TokenType.FINALLY ->
                throw ParseException(
                    HaxError(ErrorCode.E_STRAY_BLOCK_KEYWORD, token.span, mapOf("keyword" to token.text)),
                )
            else ->
                when {
                    declares(Keywords.RECORD) -> recordStatement()
                    declares(Keywords.ENUM) -> enumStatement()
                    else -> expressionOrAssignment()
                }
        }
    }

    private fun letStatement(): Stmt {
        val kw = advance()
        val name = expectName()
        val type = typeAnnotation()
        expect(ASSIGN, "=")
        val value = expression()
        index?.declare(name)
        return Let(name.text, value, kw.span, type)
    }

    private sealed interface ForHead {
        data class Each(val variable: String, val iterable: Expr) : ForHead

        data class Range(val variable: String, val from: Expr, val to: Expr, val step: Expr?) : ForHead
    }

    private fun funcStatement(): Stmt {
        val kw = advance()
        if (blockDepth > 0) {
            errors += HaxError(ErrorCode.E_FUNC_NOT_TOP_LEVEL, kw.span)
        }
        return function(kw, null)
    }

    /** A function, method or `init` from just after its keyword; [fixedName] is set for `init`. */
    private fun function(
        kw: Token,
        fixedName: String?,
    ): FuncDecl {
        var head = Signature("_", emptyList(), emptyList(), null)
        var typeParams = emptyList<NameRef>()
        val body =
            scoped {
                head =
                    header(RPAREN, head) {
                        val name = fixedName ?: functionName()
                        if (fixedName == null) typeParams = typeParameters()
                        signature(name, allowReturnType = fixedName == null)
                    }
                block()
            }
        closeWith(kw)
        return FuncDecl(head.name, head.params, body, kw.span, head.paramTypes, head.returnType, typeParams)
    }

    /** Reads the name of a function, which at the top level is seen everywhere, or of a method. */
    private fun functionName(): String {
        val name = expectName()
        index?.run {
            if (blockDepth >
                0
            ) {
                member(name, declares = true)
            } else {
                names += NameIndex.Name(name, global, true, false)
            }
        }
        return name.text
    }

    private class Signature(
        val name: String,
        val params: List<String>,
        val paramTypes: List<TypeRef?>,
        val returnType: TypeRef?,
    )

    /** `(a, b: type): type` */
    private fun signature(
        name: String,
        allowReturnType: Boolean,
    ): Signature {
        val (params, types) = parameters()
        return Signature(name, params, types, if (allowReturnType) typeAnnotation() else null)
    }

    private fun parameters(): Pair<List<String>, List<TypeRef?>> {
        expect(LPAREN, "(")
        val params = mutableListOf<String>()
        val types = mutableListOf<TypeRef?>()
        if (!check(RPAREN)) {
            do {
                val param = expectName()
                index?.declare(param)
                params += param.text
                types += typeAnnotation()
            } while (match(COMMA))
        }
        expect(RPAREN, ")")
        return params to if (types.all { it == null }) emptyList() else types
    }

    private fun typeAnnotation(): TypeRef? = if (match(TokenType.COLON)) typeRef() else null

    private fun typeRef(): TypeRef {
        val name = expectName()
        index?.use(name)
        return TypeRef(name.text, typeArguments(), name.span)
    }

    /** `<number, list<T>>`, if it is there. */
    private fun typeArguments(): List<TypeRef> {
        val args = mutableListOf<TypeRef>()
        if (match(LT)) {
            do {
                args += typeRef()
            } while (match(COMMA))
            expect(GT, ">")
        }
        return args
    }

    /** The `<T, U>` that makes a function, class or interface generic, if it is there. */
    private fun typeParameters(): List<NameRef> {
        val params = mutableListOf<NameRef>()
        if (match(LT)) {
            do {
                val name = expectName()
                index?.declare(name)
                params += NameRef(name.text, name.span)
            } while (match(COMMA))
            expect(GT, ">")
        }
        return params
    }

    // ---- classes and interfaces --------------------------------------------------------------

    private class ClassHead(
        val name: String,
        val superclass: NameRef?,
        val interfaces: List<NameRef>,
        val typeParams: List<NameRef> = emptyList(),
    )

    private class ClassMembers {
        val fields = mutableListOf<FieldDecl>()
        val methods = mutableListOf<MethodDecl>()
        var init: FuncDecl? = null
    }

    private fun nameRef(value: Boolean = false): NameRef {
        val name = expectName()
        index?.run { if (value) member(name, declares = true) else use(name) }
        return NameRef(name.text, name.span, if (value) emptyList() else typeArguments())
    }

    private fun typeName(): String {
        val name = expectName()
        index?.declare(name)
        return name.text
    }

    private fun classStatement(): Stmt {
        val kw = advance()
        if (blockDepth > 0) errors += HaxError(ErrorCode.E_CLASS_NOT_TOP_LEVEL, kw.span)
        val head =
            header(NEWLINE, ClassHead("_", null, emptyList())) {
                val name = typeName()
                val typeParams = typeParameters()
                val superclass = if (match(TokenType.EXTENDS)) nameRef() else null
                ClassHead(name, superclass, implemented(), typeParams)
            }
        val members = ClassMembers()
        members(kw) { indexed(head.name) { classMember(members) } }
        return ClassDecl(
            head.name,
            head.superclass,
            head.interfaces,
            members.fields,
            members.init,
            members.methods,
            kw.span,
            typeParams = head.typeParams,
        )
    }

    /** The interfaces after `implements`, if it is there. */
    private fun implemented(): List<NameRef> {
        val interfaces = mutableListOf<NameRef>()
        if (match(TokenType.IMPLEMENTS)) {
            do {
                interfaces += nameRef()
            } while (match(COMMA))
        }
        return interfaces
    }

    /** True at `record Name` or `enum Name`; the word alone, as in `record(x)`, is an ordinary name. */
    private fun declares(word: String) = check(IDENT) && peek().text == word && tokens[current + 1].type == IDENT

    private fun recordStatement(): Stmt {
        val kw = advance()
        if (blockDepth > 0) errors += HaxError(ErrorCode.E_CLASS_NOT_TOP_LEVEL, kw.span)
        val head =
            header(NEWLINE, ClassHead("_", null, emptyList())) {
                val name = typeName()
                val typeParams = typeParameters()
                if (check(TokenType.EXTENDS)) throw notInRecord("extends")
                ClassHead(name, null, implemented(), typeParams)
            }
        val members = ClassMembers()
        members(kw) { indexed(head.name) { recordMember(members) } }
        return ClassDecl(
            head.name,
            null,
            head.interfaces,
            members.fields,
            null,
            members.methods,
            kw.span,
            isRecord = true,
            typeParams = head.typeParams,
        )
    }

    /** Reads one member of [owner], noting the lines it takes. */
    private fun indexed(
        owner: String,
        read: () -> Unit,
    ) {
        val first = peek()
        read()
        val names = index ?: return
        val private = first.type == TokenType.PRIVATE
        val head = tokens[tokens.indexOf(first) + if (private) 1 else 0]
        val method = head.type == FUNC || head.type == TokenType.INIT
        val name = if (head.type == FUNC) tokens[tokens.indexOf(head) + 1] else head
        if (head.type != TokenType.INIT && name.type != IDENT) return
        names.members += NameIndex.Member(owner, name.text, method, private, first, tokens[current - 1])
    }

    private fun recordMember(members: ClassMembers) {
        when {
            check(FUNC) -> members.methods += MethodDecl(function(advance(), null), isPrivate = false)
            check(TokenType.PRIVATE) -> throw notInRecord("private")
            check(TokenType.INIT) -> {
                // The whole constructor is read, so that its `end` is not taken for the record's.
                val kw = advance()
                errors += HaxError(ErrorCode.E_NOT_IN_RECORD, kw.span, mapOf("reason" to "init"))
                function(kw, "init")
            }
            check(IDENT) -> {
                val name = advance()
                index?.member(name, declares = true)
                val type = typeAnnotation()
                if (check(ASSIGN)) throw notInRecord("default")
                members.fields += FieldDecl(name.text, type, null, false, name.span)
            }
            else -> throw unexpected("a field or `func`")
        }
    }

    private fun notInRecord(reason: String) =
        ParseException(HaxError(ErrorCode.E_NOT_IN_RECORD, peek().span, mapOf("reason" to reason)))

    private fun enumStatement(): Stmt {
        val kw = advance()
        if (blockDepth > 0) errors += HaxError(ErrorCode.E_CLASS_NOT_TOP_LEVEL, kw.span)
        val name = header(NEWLINE, "_") { typeName() }
        val values = mutableListOf<NameRef>()
        val before = errors.size
        // Values go one to a line, or several to a line with commas between them.
        members(kw) {
            do {
                values += nameRef(value = true)
            } while (match(COMMA) && !check(END))
        }
        if (values.isEmpty() && errors.size == before) {
            errors += HaxError(ErrorCode.E_ENUM_WITHOUT_VALUES, kw.span, mapOf("name" to name))
        }
        return EnumDecl(name, values, kw.span)
    }

    /** Reads the lines of a class, record, enum or interface body up to its `end`. */
    private fun members(
        opener: Token,
        member: () -> Unit,
    ) {
        blockDepth++
        while (true) {
            skipNewlines()
            if (check(EOF) || check(END)) break
            try {
                member()
                endOfStatement()
            } catch (e: ParseException) {
                errors += e.error
                synchronize()
            }
        }
        blockDepth--
        closeWith(opener)
    }

    private fun classMember(members: ClassMembers) {
        val isPrivate = match(TokenType.PRIVATE)
        when {
            check(FUNC) -> members.methods += MethodDecl(function(advance(), null), isPrivate)
            check(TokenType.INIT) && !isPrivate -> {
                val kw = advance()
                val init = function(kw, "init")
                if (members.init != null) {
                    errors += HaxError(ErrorCode.E_ALREADY_DECLARED, kw.span, mapOf("name" to "init"))
                }
                members.init = init
            }
            check(IDENT) -> {
                val name = advance()
                index?.member(name, declares = true)
                val type = typeAnnotation()
                val default = if (match(ASSIGN)) expression() else null
                members.fields += FieldDecl(name.text, type, default, isPrivate, name.span)
            }
            else -> throw unexpected("a field, `init` or `func`")
        }
    }

    private fun testStatement(): Stmt {
        val kw = advance()
        if (blockDepth > 0) errors += HaxError(ErrorCode.E_TEST_NOT_TOP_LEVEL, kw.span)
        val name = header(NEWLINE, "_") { expect(STRING, "a name in quotes").value as String }
        val body = block()
        closeWith(kw)
        return TestBlock(name, body, kw.span)
    }

    private fun interfaceStatement(): Stmt {
        val kw = advance()
        if (blockDepth > 0) errors += HaxError(ErrorCode.E_CLASS_NOT_TOP_LEVEL, kw.span)
        var typeParams = emptyList<NameRef>()
        val name = header(NEWLINE, "_") { typeName().also { typeParams = typeParameters() } }
        val methods = mutableListOf<MethodSig>()
        members(kw) {
            expect(FUNC, "func")
            val method = expectName()
            index?.member(method, declares = true)
            val sig = scoped { signature(method.text, allowReturnType = true) }
            methods += MethodSig(sig.name, sig.params, sig.paramTypes, sig.returnType, method.span)
        }
        return InterfaceDecl(name, methods, kw.span, typeParams)
    }

    private fun ifStatement(): Stmt {
        val kw = advance()
        val branches = mutableListOf<Branch>()
        branches += Branch(conditionHeader(kw, THEN, "then"), block())
        while (check(ELIF)) {
            val elif = advance()
            branches += Branch(conditionHeader(elif, THEN, "then"), block())
        }
        val elseBody = if (match(ELSE)) block() else null
        closeWith(kw)
        return If(branches, elseBody, kw.span)
    }

    private fun whileStatement(): Stmt {
        val kw = advance()
        val cond = conditionHeader(kw, DO, "do")
        val body = block()
        closeWith(kw)
        return While(cond, body, kw.span)
    }

    private fun forStatement(): Stmt {
        val kw = advance()
        var variableName: Token? = null
        val head: ForHead =
            header(DO, ForHead.Each("_", ListLit(emptyList(), kw.span))) {
                val variable = expectName().also { variableName = it }.text
                val parsed: ForHead =
                    when {
                        match(IN) -> ForHead.Each(variable, expression())
                        match(FROM) -> {
                            val from = expression()
                            expect(TO, "to")
                            val to = expression()
                            ForHead.Range(variable, from, to, if (match(STEP)) expression() else null)
                        }
                        else -> throw unexpected("in or from")
                    }
                expect(DO, "do")
                parsed
            }
        val body =
            scoped {
                variableName?.let { index?.declare(it) }
                block()
            }
        closeWith(kw)
        return when (head) {
            is ForHead.Each -> ForIn(head.variable, head.iterable, body, kw.span)
            is ForHead.Range -> ForRange(head.variable, head.from, head.to, head.step, body, kw.span)
        }
    }

    private fun repeatStatement(): Stmt {
        val kw = advance()
        val count =
            header(TIMES, IntLit(0, kw.span)) {
                expression().also { expect(TIMES, "times") }
            }
        val body = block()
        closeWith(kw)
        return Repeat(count, body, kw.span)
    }

    /**
     * Parses a block header. If it is malformed the error is recorded and the rest of the header
     * is skipped, so the body can still be parsed and the matching `end` is not reported as stray.
     */
    private fun <T> header(
        terminator: TokenType,
        fallback: T,
        parse: () -> T,
    ): T =
        try {
            parse()
        } catch (e: ParseException) {
            errors += e.error
            while (!check(NEWLINE) && !check(EOF) && !check(terminator)) advance()
            match(terminator)
            fallback
        }

    private fun conditionHeader(
        keyword: Token,
        terminator: TokenType,
        what: String,
    ): Expr =
        header(terminator, BoolLit(true, keyword.span)) {
            condition().also { expect(terminator, what) }
        }

    private fun returnStatement(): Stmt {
        val kw = advance()
        val hasValue = !(check(NEWLINE) || check(EOF) || atBlockEnd())
        return Return(if (hasValue) expression() else null, kw.span)
    }

    private fun expressionOrAssignment(): Stmt {
        val start = peek()
        val expr = expression()
        if (check(ASSIGN) || check(PLUSEQ) || check(MINUSEQ)) {
            val opToken = advance()
            if (expr !is Ident && expr !is Index && expr !is Member) {
                throw ParseException(HaxError(ErrorCode.E_BAD_ASSIGN_TARGET, start.span))
            }
            val op =
                when (opToken.type) {
                    PLUSEQ -> AssignOp.ADD
                    MINUSEQ -> AssignOp.SUB
                    else -> AssignOp.SET
                }
            if (expr is Ident) index?.assigned(expr.span)
            return Assign(op, expr, expression(), start.span)
        }
        return ExprStmt(expr, start.span)
    }

    /** Statements up to (not including) the next `end`, `elif`, `else` or end of file. */
    private fun block(): List<Stmt> = index?.block(::statements) ?: statements()

    private fun statements(): List<Stmt> {
        blockDepth++
        val body = mutableListOf<Stmt>()
        while (true) {
            skipNewlines()
            if (check(EOF) || atBlockEnd()) break
            statementOrRecover()?.let(body::add)
        }
        blockDepth--
        return body
    }

    /** True at a keyword that ends the statements of a block (and starts, or closes, the next part). */
    private fun atBlockEnd() =
        check(END) || check(ELIF) || check(ELSE) || check(TokenType.CATCH) || check(TokenType.FINALLY)

    private fun tryStatement(): Stmt {
        val kw = advance()
        val body = block()
        var catchVar: String? = null
        var catchBody: List<Stmt>? = null
        var finallyBody: List<Stmt>? = null
        if (match(TokenType.CATCH)) {
            catchBody =
                scoped {
                    catchVar = header(NEWLINE, "_") { expectName().also { index?.declare(it) }.text }
                    block()
                }
        }
        if (match(TokenType.FINALLY)) finallyBody = block()
        if (catchBody == null && finallyBody == null) errors += HaxError(ErrorCode.E_TRY_WITHOUT_CATCH, kw.span)
        closeWith(kw)
        return Try(body, catchVar, catchBody, finallyBody, kw.span)
    }

    /** `fn(a, b) -> expression` or `fn(a, b) ... end`. */
    private fun lambdaExpression(): Expr {
        val kw = advance()
        index?.let { it.lambdas++ }
        try {
            return scoped { lambdaAfter(kw) }
        } finally {
            index?.let { it.lambdas-- }
        }
    }

    private fun lambdaAfter(kw: Token): Expr {
        val (params, types) = parameters()
        if (match(TokenType.ARROW)) {
            val result = expression()
            return Lambda(params, listOf(Return(result, result.span)), kw.span, types)
        }
        val body = block()
        closeWith(kw)
        return Lambda(params, body, kw.span, types)
    }

    private fun closeWith(opener: Token) {
        if (match(END)) return
        if (check(EOF)) {
            throw ParseException(
                HaxError(
                    ErrorCode.E_MISSING_END,
                    opener.span,
                    mapOf("keyword" to opener.text, "line" to opener.span.line.toString()),
                ),
            )
        }
        throw unexpected("end")
    }

    /** A condition; catches the classic `if x = 1` mistake with a dedicated error. */
    private fun condition(): Expr {
        val expr = expression()
        if (check(ASSIGN)) throw ParseException(HaxError(ErrorCode.E_ASSIGN_IN_CONDITION, peek().span))
        return expr
    }

    // ---- expressions ------------------------------------------------------------------------

    private fun expression(): Expr = orExpression()

    private fun orExpression(): Expr {
        var left = andExpression()
        while (check(OR)) {
            val op = advance()
            left = Binary(BinaryOp.OR, left, andExpression(), op.span)
        }
        return left
    }

    private fun andExpression(): Expr {
        var left = notExpression()
        while (check(AND)) {
            val op = advance()
            left = Binary(BinaryOp.AND, left, notExpression(), op.span)
        }
        return left
    }

    private fun notExpression(): Expr {
        if (check(NOT)) {
            val op = advance()
            return Unary(UnaryOp.NOT, notExpression(), op.span)
        }
        return comparison()
    }

    private fun comparison(): Expr {
        val left = addition()
        val op = COMPARISONS[peek().type] ?: return left
        val opToken = advance()
        val right = addition()
        if (peek().type in COMPARISONS) {
            throw ParseException(HaxError(ErrorCode.E_CHAINED_COMPARISON, peek().span))
        }
        return Binary(op, left, right, opToken.span)
    }

    private fun addition(): Expr {
        var left = multiplication()
        while (check(PLUS) || check(MINUS)) {
            val op = advance()
            val kind = if (op.type == PLUS) BinaryOp.ADD else BinaryOp.SUB
            left = Binary(kind, left, multiplication(), op.span)
        }
        return left
    }

    private fun multiplication(): Expr {
        var left = unary()
        while (true) {
            val kind = MULTIPLICATIVE[peek().type] ?: break
            val op = advance()
            left = Binary(kind, left, unary(), op.span)
        }
        return left
    }

    private fun unary(): Expr {
        if (check(MINUS)) {
            val op = advance()
            return Unary(UnaryOp.NEG, unary(), op.span)
        }
        return power()
    }

    /** `**` binds tighter than unary minus on its left and is right-associative: -2 ** 2 is -4. */
    private fun power(): Expr {
        val base = postfix()
        if (check(STARSTAR)) {
            val op = advance()
            return Binary(BinaryOp.POW, base, unary(), op.span)
        }
        return base
    }

    private fun postfix(): Expr {
        var expr = primary()
        while (true) {
            expr =
                when {
                    check(LPAREN) -> {
                        advance()
                        val args = mutableListOf<Expr>()
                        if (!check(RPAREN)) {
                            do {
                                args += expression()
                            } while (match(COMMA))
                        }
                        expect(RPAREN, ")")
                        // Errors about a call point at the function being called.
                        Call(expr, args, expr.span)
                    }
                    check(LBRACKET) -> {
                        val open = advance()
                        val index = expression()
                        expect(RBRACKET, "]")
                        Index(expr, index, open.span)
                    }
                    check(TokenType.DOT) -> {
                        advance()
                        val name = expectName()
                        index?.member(name)
                        Member(expr, name.text, name.span)
                    }
                    else -> return expr
                }
        }
    }

    /** True at `task f()` or `await t`; the word alone, or called, is an ordinary name. */
    private fun startsWith(word: String) =
        check(IDENT) &&
            peek().text == word &&
            tokens[current + 1].type.let { it == IDENT || it == TokenType.SELF }

    private fun taskExpression(): Expr {
        val keyword = advance()
        val call = postfix()
        if (call !is Call) throw ParseException(HaxError(ErrorCode.E_TASK_NEEDS_CALL, keyword.span))
        return TaskExpr(call, keyword.span)
    }

    private fun primary(): Expr {
        val token = peek()
        if (startsWith(Keywords.TASK)) return taskExpression()
        if (startsWith(Keywords.AWAIT)) return AwaitExpr(advance().let { postfix() }, token.span)
        return when (token.type) {
            NUMBER -> {
                advance()
                when (val v = token.value) {
                    is Long -> IntLit(v, token.span)
                    else -> FloatLit(v as Double, token.span)
                }
            }
            STRING -> StrLit(advance().value as String, token.span)
            TRUE -> BoolLit(true, advance().span)
            FALSE -> BoolLit(false, advance().span)
            NIL -> NilLit(advance().span)
            IDENT -> Ident(advance().also { index?.use(it) }.text, token.span)
            LPAREN -> {
                advance()
                val inner = expression()
                expect(RPAREN, ")")
                inner
            }
            TokenType.FN -> lambdaExpression()
            TokenType.SELF -> SelfRef(advance().span)
            TokenType.SUPER -> superExpression()
            LBRACKET -> listLiteral()
            LBRACE -> mapLiteral()
            else ->
                throw ParseException(
                    HaxError(ErrorCode.E_EXPECTED_EXPRESSION, token.span, mapOf("found" to token.describe())),
                )
        }
    }

    private fun superExpression(): Expr {
        val kw = advance()
        expect(TokenType.DOT, ".")
        val name = if (check(TokenType.INIT)) advance() else expectName().also { index?.member(it) }
        return SuperRef(name.text, kw.span)
    }

    private fun listLiteral(): Expr {
        val open = advance()
        val items = mutableListOf<Expr>()
        if (!check(RBRACKET)) {
            do {
                items += expression()
            } while (match(COMMA))
        }
        expect(RBRACKET, "]")
        return ListLit(items, open.span)
    }

    private fun mapLiteral(): Expr {
        val open = advance()
        val entries = mutableListOf<Pair<Expr, Expr>>()
        if (!check(RBRACE)) {
            do {
                val key = expression()
                expect(TokenType.COLON, ":")
                entries += key to expression()
            } while (match(COMMA))
        }
        expect(RBRACE, "}")
        return MapLit(entries, open.span)
    }

    // ---- token helpers ----------------------------------------------------------------------

    private fun peek(): Token = tokens[current]

    private fun check(type: TokenType) = peek().type == type

    private fun advance(): Token {
        val token = tokens[current]
        if (token.type != EOF) current++
        return token
    }

    private fun match(type: TokenType): Boolean {
        if (!check(type)) return false
        advance()
        return true
    }

    private fun skipNewlines() {
        while (check(NEWLINE)) advance()
    }

    private fun expect(
        type: TokenType,
        what: String,
    ): Token {
        if (check(type)) return advance()
        throw unexpected(what)
    }

    private fun expectName(): Token {
        val token = peek()
        if (token.type == IDENT) return advance()
        val details = mutableMapOf("found" to token.describe())
        if (Keywords.isKeyword(token.type)) details["reason"] = "reserved"
        throw ParseException(HaxError(ErrorCode.E_EXPECTED_NAME, token.span, details))
    }

    private fun unexpected(expected: String): ParseException {
        val token = peek()
        return ParseException(
            HaxError(
                ErrorCode.E_UNEXPECTED_TOKEN,
                token.span,
                mapOf("expected" to expected, "found" to token.describe()),
            ),
        )
    }

    companion object {
        private val COMPARISONS =
            mapOf(
                EQ to BinaryOp.EQ,
                NEQ to BinaryOp.NEQ,
                LT to BinaryOp.LT,
                LE to BinaryOp.LE,
                GT to BinaryOp.GT,
                GE to BinaryOp.GE,
            )

        private val MULTIPLICATIVE =
            mapOf(
                STAR to BinaryOp.MUL,
                SLASH to BinaryOp.DIV,
                SLASHSLASH to BinaryOp.IDIV,
                PERCENT to BinaryOp.MOD,
            )

        /** Lexes and parses [source]; lexer and parser errors are merged in source order. */
        fun parse(
            source: String,
            file: String = "",
        ): ParseResult {
            val lexed = Lexer(source, file = file).lex()
            val parsed = Parser(lexed.tokens).parse()
            val all = (lexed.errors + parsed.errors).sortedWith(compareBy({ it.span.line }, { it.span.col }))
            return parsed.copy(errors = all)
        }
    }
}
