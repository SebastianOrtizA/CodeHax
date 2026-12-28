package codehax.lang

/** The name of the built-in class that every error is an instance of. */
internal const val ERROR_CLASS = "Error"

/** `Color.values`: every value of an enum, in the order declared. */
internal const val ENUM_VALUES = "values"

/** `Color.RED.name`: a value's name as text. */
internal const val ENUM_NAME = "name"

/** An enum at run time. */
internal class HaxEnum(
    val name: String,
    valueNames: List<String>,
) {
    val values: Map<String, HaxEnumValue> = valueNames.associateWith { HaxEnumValue(name, it) }
}

/** One value of an enum. There is only one of each, so they are equal only to themselves. */
internal class HaxEnumValue(
    val type: String,
    val name: String,
)

/**
 * A class at run time. Calling it creates an object.
 *
 * @property scope what the class's methods close over; its owner is this class, which is what
 * grants them access to private members
 */
internal class HaxClass(
    override val name: String,
    val parent: HaxClass?,
    val fields: List<FieldDecl>,
    val init: FuncDecl?,
    methods: List<MethodDecl>,
    outer: Environment,
    val isRecord: Boolean = false,
) : HaxFunction {
    val scope = Environment(outer, this)

    private val methods = methods.associateBy { it.function.name }

    /** This class followed by its ancestors. */
    val lineage: List<HaxClass> get() = generateSequence(this) { it.parent }.toList()

    val isError: Boolean get() = lineage.last().name == ERROR_CLASS

    fun isSubclassOf(other: HaxClass): Boolean = generateSequence(this) { it.parent }.any { it === other }

    fun ownMethod(name: String): MethodDecl? = methods[name]

    /** The nearest method called [name], with the class that declares it. */
    fun findMethod(name: String): Pair<HaxClass, MethodDecl>? {
        var cls: HaxClass? = this
        while (cls != null) {
            val method = cls.methods[name]
            if (method != null) return cls to method
            cls = cls.parent
        }
        return null
    }

    /** The class that declares the field [name], with its declaration. */
    fun findField(name: String): Pair<HaxClass, FieldDecl>? {
        var cls: HaxClass? = this
        while (cls != null) {
            val field = cls.fields.firstOrNull { it.name == name }
            if (field != null) return cls to field
            cls = cls.parent
        }
        return null
    }

    /** The nearest constructor, with the class that declares it. */
    fun findInit(): Pair<HaxClass, FuncDecl>? {
        var cls: HaxClass? = this
        while (cls != null) {
            val init = cls.init
            if (init != null) return cls to init
            cls = cls.parent
        }
        return null
    }

    /** A method bound to [self], ready to be called or passed around. */
    fun bind(
        method: FuncDecl,
        self: HaxObject,
    ): UserFunction {
        val bound = Environment(scope)
        bound.declare("self", self)
        return UserFunction(method.name, method.params, method.body, bound)
    }
}

/**
 * An instance of a class. Errors are objects too: instances of `Error` or of a subclass of it.
 * [original] lets `throw e` re-throw a language error with its code and position intact.
 */
class HaxObject internal constructor(
    internal val cls: HaxClass,
    internal val original: HaxError? = null,
) {
    internal val fields = LinkedHashMap<String, Any?>()

    val className: String get() = cls.name

    /** The value of a field, for the host. Private fields are included. */
    fun field(name: String): Any? = fields[name]
}

/** `class Error` as Hax source would declare it: a `message` and a `kind`, set by `Error(message)`. */
internal fun errorClass(outer: Environment): HaxClass {
    val span = Span(1, 1)
    val assignMessage =
        Assign(
            AssignOp.SET,
            Member(SelfRef(span), "message", span),
            Call(Ident("str", span), listOf(Ident("message", span)), span),
            span,
        )
    return HaxClass(
        name = ERROR_CLASS,
        parent = null,
        fields = listOf("message", "kind").map { FieldDecl(it, null, StrLit("", span), false, span) },
        init = FuncDecl(ERROR_CLASS, listOf("message"), listOf(assignMessage), span),
        methods = emptyList(),
        outer = outer,
    )
}
