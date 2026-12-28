package codehax.analysis

import codehax.lang.Call
import codehax.lang.ClassDecl
import codehax.lang.EnumDecl
import codehax.lang.FuncDecl
import codehax.lang.Ident
import codehax.lang.InterfaceDecl
import codehax.lang.Program
import codehax.lang.Span
import codehax.lang.TypeRef

data class DesignMember(
    val name: String,
    val method: Boolean,
    val private: Boolean,
    val span: Span,
)

enum class DesignKind { CLASS, RECORD, ENUM, INTERFACE }

/**
 * A type of the program, with its members as they are written, top to bottom. The members of an enum
 * are its values.
 */
data class DesignType(
    val name: String,
    val kind: DesignKind,
    val members: List<DesignMember>,
    val span: Span,
) {
    val isInterface: Boolean get() = kind == DesignKind.INTERFACE
}

enum class LinkKind { EXTENDS, IMPLEMENTS, USES }

/**
 * [from] depends on [to], both names of types of the program.
 *
 * @property made where [from] creates a [to] itself, if it does
 */
data class DesignLink(
    val from: String,
    val to: String,
    val kind: LinkKind,
    val made: Span? = null,
)

data class DesignFunction(
    val name: String,
    val span: Span,
)

/** The shape of a program: its types, what depends on what, and the functions outside classes. */
data class Design(
    val types: List<DesignType>,
    val links: List<DesignLink>,
    val functions: List<DesignFunction>,
) {
    companion object {
        fun of(program: Program): Design {
            val types =
                program.body.mapNotNull {
                    when (it) {
                        is ClassDecl -> it.toType()
                        is InterfaceDecl -> it.toType()
                        is EnumDecl -> it.toType()
                        else -> null
                    }
                }
            val names = types.mapTo(mutableSetOf()) { it.name }
            val links = LinkedHashMap<Pair<String, String>, DesignLink>()

            // The first kind found stays, so what a class is comes before what it merely mentions.
            fun link(
                from: String,
                to: String,
                kind: LinkKind,
                made: Span? = null,
            ) {
                if (from == to || to !in names) return
                val old = links[from to to]
                links[from to to] = old?.copy(made = old.made ?: made) ?: DesignLink(from, to, kind, made)
            }

            for (statement in program.body) {
                when (statement) {
                    is ClassDecl -> {
                        statement.superclass?.let { link(statement.name, it.name, LinkKind.EXTENDS) }
                        statement.interfaces.forEach { link(statement.name, it.name, LinkKind.IMPLEMENTS) }
                        statement.mentioned().forEach { link(statement.name, it, LinkKind.USES) }
                        statement
                            .walk()
                            .filterIsInstance<Call>()
                            .forEach { call ->
                                val name = (call.callee as? Ident)?.name ?: return@forEach
                                link(statement.name, name, LinkKind.USES, call.span)
                            }
                    }
                    is InterfaceDecl ->
                        statement.methods
                            .flatMap { it.paramTypes + it.returnType }
                            .flatMap { it.names() }
                            .forEach { link(statement.name, it, LinkKind.USES) }
                    else -> Unit
                }
            }
            val functions = program.body.filterIsInstance<FuncDecl>().map { DesignFunction(it.name, it.span) }
            return Design(types, links.values.toList(), functions)
        }

        private fun ClassDecl.toType(): DesignType {
            val members =
                fields.map { DesignMember(it.name, method = false, private = it.isPrivate, it.span) } +
                    listOfNotNull(init?.let { DesignMember("init", method = true, private = false, it.span) }) +
                    methods.map {
                        DesignMember(it.function.name, method = true, private = it.isPrivate, it.function.span)
                    }
            val kind = if (isRecord) DesignKind.RECORD else DesignKind.CLASS
            return DesignType(name, kind, members.sortedBy { it.span.line }, span)
        }

        private fun EnumDecl.toType() =
            DesignType(name, DesignKind.ENUM, values.map { DesignMember(it.name, false, false, it.span) }, span)

        private fun InterfaceDecl.toType() =
            DesignType(name, DesignKind.INTERFACE, methods.map { DesignMember(it.name, true, false, it.span) }, span)

        /** The type names written in the fields and signatures of a class. */
        private fun ClassDecl.mentioned(): List<String> {
            val functions = listOfNotNull(init) + methods.map { it.function }
            val written = fields.map { it.type } + functions.flatMap { it.paramTypes + it.returnType }
            return written.flatMap { it.names() }
        }

        private fun TypeRef?.names(): List<String> =
            if (this == null) emptyList() else listOf(name) + args.flatMap { it.names() }
    }
}

/**
 * One broken rule that can be pointed at in a picture of the design: a box, a member of it, or an
 * arrow from it [to] another.
 */
data class DesignBreak(
    val rule: String,
    val args: Map<String, String>,
    val type: String,
    val span: Span,
    val member: String? = null,
    val to: String? = null,
)

/**
 * Where [program] breaks [rule] in a way its design shows; empty for rules about the code inside
 * methods. [rule] must be one of [RuleEngine.names].
 */
fun Design.breaks(
    program: Program,
    rule: String,
    params: Map<String, Int> = emptyMap(),
): List<DesignBreak> {
    if (rule !in SHOWN_RULES) return emptyList()
    return RuleEngine.check(program, rule, params).mapNotNull { violation ->
        val args = violation.args
        val type = types.find { it.name == (args["class"] ?: args["name"]) } ?: return@mapNotNull null
        val member = args["field"]?.let { field -> type.members.find { it.name == field } }
        val link = args["made"]?.let { made -> links.find { it.from == type.name && it.to == made } }
        DesignBreak(rule, args, type.name, link?.made ?: member?.span ?: type.span, member?.name, link?.to)
    }
}

private val SHOWN_RULES =
    setOf("noPublicFields", "noConstructionInClasses", "maxMethodsPerClass", "maxInterfaceMethods")
