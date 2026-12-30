package codehax.lang

/** What the type checker knows about a value. [ANY] stands for "no idea", and fits everywhere. */
internal sealed class Type {
    data class Simple(private val name: String) : Type() {
        override fun toString() = name
    }

    data class ListOf(val item: Type) : Type() {
        override fun toString() = if (item == ANY) "list" else "list<$item>"
    }

    data class MapOf(val key: Type, val value: Type) : Type() {
        override fun toString() = if (key == ANY && value == ANY) "map" else "map<$key, $value>"
    }

    /** An instance of the player's class [name], or of the built-in `Error`. */
    data class Instance(val name: String, val args: List<Type> = emptyList()) : Type() {
        override fun toString() = generic(name, args)
    }

    data class Interface(val name: String, val args: List<Type> = emptyList()) : Type() {
        override fun toString() = generic(name, args)
    }

    /** The `T` of the generic declaration being checked: some type, the same one everywhere in it. */
    data class Var(val name: String) : Type() {
        override fun toString() = name
    }

    /** A task that will give a [result]. */
    data class TaskOf(val result: Type) : Type() {
        override fun toString() = if (result == ANY) "task" else "task<$result>"
    }

    /** A value of the player's enum [name]. */
    data class Enum(val name: String) : Type() {
        override fun toString() = name
    }

    companion object {
        val ANY = Simple("any")
        val NUMBER = Simple("number")
        val TEXT = Simple("text")
        val BOOL = Simple("bool")
        val NIL = Simple("nil")
        val FUNCTION = Simple("function")
        val ERROR = Instance(ERROR_CLASS)

        private fun generic(
            name: String,
            args: List<Type>,
        ) = if (args.all { it == ANY }) name else args.joinToString(", ", "$name<", ">")
    }
}
