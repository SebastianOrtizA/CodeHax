package codehax.lang

sealed interface Node {
    val span: Span
}

enum class BinaryOp(val symbol: String) {
    ADD("+"), SUB("-"), MUL("*"), DIV("/"), IDIV("//"), MOD("%"), POW("**"),
    EQ("=="), NEQ("!="), LT("<"), LE("<="), GT(">"), GE(">="),
    AND("and"), OR("or"),
}

enum class UnaryOp(val symbol: String) { NEG("neg"), NOT("not") }

enum class AssignOp(val symbol: String) { SET("="), ADD("+="), SUB("-=") }

sealed interface Expr : Node

data class IntLit(val value: Long, override val span: Span) : Expr

data class FloatLit(val value: Double, override val span: Span) : Expr

data class StrLit(val value: String, override val span: Span) : Expr

data class BoolLit(val value: Boolean, override val span: Span) : Expr

data class NilLit(override val span: Span) : Expr

data class Ident(val name: String, override val span: Span) : Expr

data class Binary(val op: BinaryOp, val left: Expr, val right: Expr, override val span: Span) : Expr

data class Unary(val op: UnaryOp, val operand: Expr, override val span: Span) : Expr

data class Call(val callee: Expr, val args: List<Expr>, override val span: Span) : Expr

data class Index(val target: Expr, val index: Expr, override val span: Span) : Expr

data class ListLit(val items: List<Expr>, override val span: Span) : Expr

data class MapLit(val entries: List<Pair<Expr, Expr>>, override val span: Span) : Expr

/** `fn(a, b) -> expr` (the body is then a single `Return`) or `fn(a, b) ... end`. */
data class Lambda(
    val params: List<String>,
    val body: List<Stmt>,
    override val span: Span,
    val paramTypes: List<TypeRef?> = emptyList(),
) : Expr

/** `task f(x)`: runs the call as a task of its own and gives the task back at once. */
data class TaskExpr(val call: Call, override val span: Span) : Expr

/** `await t`: lets other tasks run, and gives the result of [task] once it is done. */
data class AwaitExpr(val task: Expr, override val span: Span) : Expr

/** `target.name` */
data class Member(val target: Expr, val name: String, override val span: Span) : Expr

/** The current object inside a method. */
data class SelfRef(override val span: Span) : Expr

/** `super.name`: the parent class's version of a method, run on the current object. */
data class SuperRef(val name: String, override val span: Span) : Expr

sealed interface Stmt : Node

data class Let(
    val name: String,
    val value: Expr,
    override val span: Span,
    val type: TypeRef? = null,
) : Stmt

data class Assign(val op: AssignOp, val target: Expr, val value: Expr, override val span: Span) : Stmt

/** One `if` or `elif` arm. */
data class Branch(val condition: Expr, val body: List<Stmt>)

data class If(val branches: List<Branch>, val elseBody: List<Stmt>?, override val span: Span) : Stmt

data class While(val condition: Expr, val body: List<Stmt>, override val span: Span) : Stmt

data class ForIn(val variable: String, val iterable: Expr, val body: List<Stmt>, override val span: Span) : Stmt

data class ForRange(
    val variable: String,
    val from: Expr,
    val to: Expr,
    val step: Expr?,
    val body: List<Stmt>,
    override val span: Span,
) : Stmt

data class Repeat(val count: Expr, val body: List<Stmt>, override val span: Span) : Stmt

data class Return(val value: Expr?, override val span: Span) : Stmt

data class Break(override val span: Span) : Stmt

data class Continue(override val span: Span) : Stmt

data class FuncDecl(
    val name: String,
    val params: List<String>,
    val body: List<Stmt>,
    override val span: Span,
    /** One entry per parameter, or empty when none is annotated. */
    val paramTypes: List<TypeRef?> = emptyList(),
    val returnType: TypeRef? = null,
    /** The `<T, U>` after the name. */
    val typeParams: List<NameRef> = emptyList(),
) : Stmt

data class ExprStmt(val expr: Expr, override val span: Span) : Stmt

data class Throw(val value: Expr, override val span: Span) : Stmt

/** `try ... catch name ... finally ... end`; at least one of the catch and finally parts exists. */
data class Try(
    val body: List<Stmt>,
    val catchVar: String?,
    val catchBody: List<Stmt>?,
    val finallyBody: List<Stmt>?,
    override val span: Span,
) : Stmt

/** A type annotation such as `number` or `list<Shape>`. Stored for the type checker; ignored at run time. */
data class TypeRef(val name: String, val args: List<TypeRef>, val span: Span)

/**
 * A name with the place it was written, such as the class after `extends` or a value of an enum.
 * [args] are the types given to a generic class or interface, as in `implements Source<number>`.
 */
data class NameRef(val name: String, val span: Span, val args: List<TypeRef> = emptyList())

data class FieldDecl(
    val name: String,
    val type: TypeRef?,
    val default: Expr?,
    val isPrivate: Boolean,
    val span: Span,
)

data class MethodDecl(val function: FuncDecl, val isPrivate: Boolean)

data class ClassDecl(
    val name: String,
    val superclass: NameRef?,
    val interfaces: List<NameRef>,
    val fields: List<FieldDecl>,
    /** The constructor, or null to inherit the parent's. */
    val init: FuncDecl?,
    val methods: List<MethodDecl>,
    override val span: Span,
    /**
     * Declared with `record`: every field is public, given in order when the object is created and
     * never changed, and two records with equal fields are equal. It has no parent and no `init`.
     */
    val isRecord: Boolean = false,
    val typeParams: List<NameRef> = emptyList(),
) : Stmt

/** `enum name ... end`: a type with a fixed set of values, read as `name.VALUE`. */
data class EnumDecl(
    val name: String,
    val values: List<NameRef>,
    override val span: Span,
) : Stmt

/** A method an interface requires. */
data class MethodSig(
    val name: String,
    val params: List<String>,
    val paramTypes: List<TypeRef?>,
    val returnType: TypeRef?,
    val span: Span,
)

data class InterfaceDecl(
    val name: String,
    val methods: List<MethodSig>,
    override val span: Span,
    val typeParams: List<NameRef> = emptyList(),
) : Stmt

/** `test "name" ... end`. Skipped by a normal run; the host runs tests one at a time. */
data class TestBlock(
    val name: String,
    val body: List<Stmt>,
    override val span: Span,
) : Stmt

/**
 * `import name`, which brings in one of the player's tools. Not a statement: compiling puts the tool
 * itself in the program, so nothing that reads or runs the program has to know about imports.
 */
data class Import(
    val name: String,
    override val span: Span,
) : Node

data class Program(val body: List<Stmt>)
