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
    data class Instance(val name: String) : Type() {
        override fun toString() = name
    }

    data class Interface(val name: String) : Type() {
        override fun toString() = name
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
    }
}
