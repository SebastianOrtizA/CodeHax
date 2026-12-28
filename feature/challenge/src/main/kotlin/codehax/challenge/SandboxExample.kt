package codehax.challenge

import codehax.data.PROGRAM_MAIN
import codehax.data.ProgramFile

/** What a new program can start from. */
internal enum class SandboxExample(
    val title: Int,
    val about: Int,
) {
    BLANK(R.string.sandbox_blank, R.string.sandbox_blank_about),
    HELLO(R.string.sandbox_hello, R.string.sandbox_hello_about),
    SHAPES(R.string.sandbox_shapes, R.string.sandbox_shapes_about),
    ;

    /** Its files, with what the code says in the player's language. */
    fun files(spanish: Boolean): List<ProgramFile> =
        when (this) {
            BLANK -> listOf(ProgramFile(PROGRAM_MAIN, ""))
            HELLO -> listOf(ProgramFile(PROGRAM_MAIN, if (spanish) HELLO_ES else HELLO_EN))
            SHAPES ->
                listOf(
                    ProgramFile("Shape.hax", SHAPE),
                    ProgramFile("Square.hax", SQUARE),
                    ProgramFile(PROGRAM_MAIN, shapesMain(if (spanish) "Área:" else "Area:")),
                )
        }
}

private val HELLO_EN =
    """
    # Wake the nodes one by one
    for i from 1 to 3 do
      print("Node", i, "online")
    end

    print("Relay ready")
    """.trimIndent()

private val HELLO_ES =
    """
    # Despierta los nodos uno a uno
    for i from 1 to 3 do
      print("Nodo", i, "en línea")
    end

    print("Repetidor listo")
    """.trimIndent()

private val SHAPE =
    """
    interface Shape
      func area(): number
    end
    """.trimIndent()

private val SQUARE =
    """
    class Square implements Shape
      private side: number

      init(side: number)
        self.side = side
      end

      func area(): number
        return self.side ** 2
      end
    end
    """.trimIndent()

private fun shapesMain(label: String) =
    """
    let shapes = [Square(2), Square(3)]
    let total = 0

    for shape in shapes do
      total += shape.area()
    end

    print("$label", total)
    """.trimIndent()
