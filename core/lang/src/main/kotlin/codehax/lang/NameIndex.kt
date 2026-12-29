package codehax.lang

/**
 * Where every name and statement of one file is, which the syntax tree does not keep. The [Parser]
 * fills it in when given one; [Refactoring] reads it.
 */
internal class NameIndex {
    class Scope(
        val parent: Scope?,
    )

    /** One place a name is written. */
    class Name(
        val token: Token,
        val scope: Scope,
        val declares: Boolean,
        /** A field, a method or a value of an enum, found through its owner and not through scopes. */
        val member: Boolean,
    ) {
        /** It is the target of `=`, `+=` or `-=`. */
        var assigned = false
    }

    /** One statement, with the block it is directly in. The top level is block 0. */
    class Statement(
        val first: Token,
        val last: Token,
        val block: Int,
        val lambdas: Int,
        val stmt: Stmt,
    )

    class Member(
        val owner: String,
        val name: String,
        val method: Boolean,
        val private: Boolean,
        val first: Token,
        val last: Token,
    )

    val global = Scope(null)
    val names = mutableListOf<Name>()
    val statements = mutableListOf<Statement>()
    val members = mutableListOf<Member>()

    private var scope = global
    private var blocks = 0
    var block = 0
        private set
    var lambdas = 0

    fun <T> scoped(body: () -> T): T {
        val outer = scope
        scope = Scope(outer)
        try {
            return body()
        } finally {
            scope = outer
        }
    }

    fun <T> block(body: () -> T): T {
        val outer = block
        block = ++blocks
        try {
            return scoped(body)
        } finally {
            block = outer
        }
    }

    fun declare(token: Token) {
        names += Name(token, scope, declares = true, member = false)
    }

    fun use(token: Token) {
        names += Name(token, scope, declares = false, member = false)
    }

    fun member(
        token: Token,
        declares: Boolean = false,
    ) {
        names += Name(token, scope, declares, member = true)
    }

    fun assigned(span: Span) {
        names.lastOrNull { it.token.span == span }?.assigned = true
    }
}
