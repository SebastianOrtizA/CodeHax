package codehax.i18n

import codehax.lang.ErrorCode
import java.util.Locale

/**
 * The longer answer to "What does this mean?".
 *
 * @property wrong a short program that stops with this error; null when none can be shown
 * @property right the same program, put right
 */
data class Explanation(
    val title: String,
    val text: String,
    val wrong: String?,
    val right: String?,
)

/** When a player meets an error: the Codex lists them in these groups, in this order. */
enum class ErrorGroup { READING, NAMES, OBJECTS, TYPES, RUNNING }

/** An explanation for every [ErrorCode], in English and Spanish. The examples are the same in both. */
object Explanations {
    fun of(
        code: ErrorCode,
        locale: Locale = Locale.ENGLISH,
    ): Explanation {
        val entry = entries.getValue(code)
        val spanish = locale.language == "es"
        return Explanation(
            if (spanish) entry.titleEs else entry.title,
            if (spanish) entry.textEs else entry.text,
            entry.wrong,
            entry.right,
        )
    }

    private class Entry(
        val title: String,
        val text: String,
        val titleEs: String,
        val textEs: String,
        val wrong: String?,
        val right: String?,
    )

    private val entries = mutableMapOf<ErrorCode, Entry>()
    private val groups = linkedMapOf<ErrorCode, ErrorGroup>()
    private var group = ErrorGroup.READING

    /** Every error, group by group. */
    val grouped: Map<ErrorGroup, List<ErrorCode>>
        get() = ErrorGroup.entries.associateWith { wanted -> groups.filterValues { it == wanted }.keys.toList() }

    private fun explain(
        code: ErrorCode,
        title: String,
        text: String,
        titleEs: String,
        textEs: String,
        wrong: String? = null,
        right: String? = null,
    ) {
        entries[code] = Entry(title, text, titleEs, textEs, wrong, right)
        groups[code] = group
    }

    init {
        reading()
        shapes()
        names()
        objects()
        types()
        values()
        limits()
        modules()
        tasks()
    }

    /** What stops a program from being read at all. */
    private fun reading() {
        group = ErrorGroup.READING
        explain(
            ErrorCode.E_UNEXPECTED_CHAR,
            "A character Hax does not use",
            "Some signs, such as `@`, `;` or `&`, are not part of the language. Delete it, or use the word Hax has for it: `and`, `or`, `not`.",
            "Un carácter que Hax no usa",
            "Algunos signos, como `@`, `;` o `&`, no forman parte del lenguaje. Bórralo o usa la palabra que tiene Hax: `and`, `or`, `not`.",
            "print(true && false)",
            "print(true and false)",
        )
        explain(
            ErrorCode.E_UNTERMINATED_STRING,
            "A text without its end",
            "A text starts and ends with a double quote, both on the same line. Add the one that is missing.",
            "Un texto sin final",
            "Un texto empieza y termina con comillas dobles, las dos en la misma línea. Añade las que faltan.",
            "print(\"Hello)",
            "print(\"Hello\")",
        )
        explain(
            ErrorCode.E_BAD_ESCAPE,
            "A backslash that means nothing",
            "Inside a text, `\\` starts a special character: `\\n` is a new line and `\\\"` is a quote. To write a backslash itself, write two.",
            "Una barra invertida sin sentido",
            "Dentro de un texto, `\\` empieza un carácter especial: `\\n` es una línea nueva y `\\\"` son comillas. Para escribir la barra, pon dos.",
            "print(\"a\\b\")",
            "print(\"a\\\\b\")",
        )
        explain(
            ErrorCode.E_NUMBER_TOO_BIG,
            "A number too big to hold",
            "Whole numbers can have about 18 digits. Use a smaller number.",
            "Un número demasiado grande",
            "Los números enteros pueden tener unas 18 cifras. Usa un número más pequeño.",
            "print(99999999999999999999)",
            "print(999999999999)",
        )
    }

    /** How lines and blocks are put together. */
    private fun shapes() {
        explain(
            ErrorCode.E_UNEXPECTED_TOKEN,
            "Something is missing or out of place",
            "Each shape has its words in order: `if ... then`, `while ... do`, `for ... in ... do`, and brackets that close. Read the line again and compare it with the shape.",
            "Falta algo o está fuera de sitio",
            "Cada estructura lleva sus palabras en orden: `if ... then`, `while ... do`, `for ... in ... do`, y paréntesis que se cierran. Relee la línea y compárala.",
            "if true\n  print(1)\nend",
            "if true then\n  print(1)\nend",
        )
        explain(
            ErrorCode.E_EXPECTED_EXPRESSION,
            "A value is missing",
            "Something here needs a value: a number, a text, a name or a calculation. Often the line ends too soon.",
            "Falta un valor",
            "Aquí hace falta un valor: un número, un texto, un nombre o un cálculo. A menudo la línea termina antes de tiempo.",
            "let power =",
            "let power = 10",
        )
        explain(
            ErrorCode.E_EXPECTED_NAME,
            "A name is missing",
            "A name starts with a letter or `_`. Words of the language, such as `end` or `step`, are taken.",
            "Falta un nombre",
            "Un nombre empieza por una letra o `_`. Las palabras del lenguaje, como `end` o `step`, ya están ocupadas.",
            "let step = 2",
            "let size = 2",
        )
        explain(
            ErrorCode.E_MISSING_END,
            "A block that never closes",
            "`if`, `for`, `while`, `repeat`, `func` and `class` each open a block, and each block closes with its own `end`. Indenting helps you see which one is missing.",
            "Un bloque que no se cierra",
            "`if`, `for`, `while`, `repeat`, `func` y `class` abren un bloque, y cada bloque se cierra con su `end`. La sangría ayuda a ver cuál falta.",
            "repeat 2 times\n  print(1)",
            "repeat 2 times\n  print(1)\nend",
        )
        explain(
            ErrorCode.E_STRAY_BLOCK_KEYWORD,
            "One word too many",
            "This `end`, `else` or `elif` has no block to belong to. Delete it, or check that the block above it was not already closed.",
            "Sobra una palabra",
            "Este `end`, `else` o `elif` no pertenece a ningún bloque. Bórralo, o comprueba que el bloque de arriba no esté ya cerrado.",
            "print(1)\nend",
            "print(1)",
        )
        explain(
            ErrorCode.E_BAD_ASSIGN_TARGET,
            "That cannot be given a value",
            "The left side of `=` must be a place that holds a value: a variable, a field, or an item of a list or map.",
            "A eso no se le puede dar un valor",
            "A la izquierda de `=` debe haber un sitio que guarde un valor: una variable, un campo o un elemento de una lista o mapa.",
            "len([1]) = 2",
            "let size = 2",
        )
        explain(
            ErrorCode.E_ASSIGN_IN_CONDITION,
            "`=` where `==` was meant",
            "One `=` gives a value to a name. Two, `==`, ask whether two values are equal.",
            "`=` donde iba `==`",
            "Un `=` da un valor a un nombre. Dos, `==`, preguntan si dos valores son iguales.",
            "let x = 1\nif x = 1 then\n  print(x)\nend",
            "let x = 1\nif x == 1 then\n  print(x)\nend",
        )
        explain(
            ErrorCode.E_CHAINED_COMPARISON,
            "Two comparisons in one",
            "Hax compares two things at a time. Join two comparisons with `and`.",
            "Dos comparaciones en una",
            "Hax compara dos cosas cada vez. Une las dos comparaciones con `and`.",
            "let x = 5\nprint(0 < x < 9)",
            "let x = 5\nprint(0 < x and x < 9)",
        )
        explain(
            ErrorCode.E_FUNC_NOT_TOP_LEVEL,
            "A function inside a block",
            "Write functions on their own, not inside an `if`, a loop or another function. For a small one on the spot, use `fn`.",
            "Una función dentro de un bloque",
            "Escribe las funciones por separado, no dentro de un `if`, un bucle u otra función. Para una pequeña en el sitio, usa `fn`.",
            "if true then\n  func hi()\n  end\nend",
            "func hi()\nend\nif true then\n  hi()\nend",
        )
        explain(
            ErrorCode.E_NESTING_TOO_DEEP,
            "Too many blocks inside each other",
            "Move part of the code into a function of its own.",
            "Demasiados bloques uno dentro de otro",
            "Pasa parte del código a una función propia.",
        )
        explain(
            ErrorCode.E_TRY_WITHOUT_CATCH,
            "A `try` with nothing after it",
            "`try` says something may go wrong. `catch` says what to do then, and `finally` what to do either way.",
            "Un `try` sin continuación",
            "`try` dice que algo puede fallar. `catch` dice qué hacer entonces, y `finally` qué hacer en cualquier caso.",
            "try\n  print(1)\nend",
            "try\n  print(1)\ncatch e\n  print(e.message)\nend",
        )
        explain(
            ErrorCode.E_CLASS_NOT_TOP_LEVEL,
            "A class inside a block",
            "Classes, records, enums and interfaces are written on their own, outside every other block.",
            "Una clase dentro de un bloque",
            "Las clases, records, enums e interfaces se escriben por separado, fuera de cualquier otro bloque.",
            "if true then\n  class Cell\n  end\nend",
            "class Cell\nend\nif true then\n  Cell()\nend",
        )
        explain(
            ErrorCode.E_NOT_IN_RECORD,
            "Something a record cannot have",
            "A record is a plain value: public fields, given in order when it is created, and methods.",
            "Algo que un record no puede tener",
            "Un record es un valor sencillo: campos públicos, que se dan en orden al crearlo, y métodos.",
            "record Cell\n  charge = 1\nend",
            "record Cell\n  charge\nend\nCell(1)",
        )
        explain(
            ErrorCode.E_ENUM_WITHOUT_VALUES,
            "An enum with no values",
            "An enum lists every value its type can have, one to a line.",
            "Un enum sin valores",
            "Un enum enumera todos los valores que puede tener su tipo, uno por línea.",
            "enum Signal\nend",
            "enum Signal\n  RED\n  GREEN\nend",
        )
        explain(
            ErrorCode.E_IMPORT_NOT_TOP_LEVEL,
            "An `import` inside a block",
            "`import` brings a tool into the whole program, so it goes on its own line outside every block.",
            "Un `import` dentro de un bloque",
            "`import` trae una herramienta para todo el programa, así que va en su propia línea, fuera de los bloques.",
            "if true then\n  import clamp\nend",
            "import clamp\nprint(clamp(5, 0, 3))",
        )
    }

    /** Names, and the words that only work in some places. */
    private fun names() {
        group = ErrorGroup.NAMES
        explain(
            ErrorCode.E_UNDEFINED_VAR,
            "A name the game does not know",
            "A name must exist before you use it. You create it with `let`, or it is a parameter or a loop variable. Most often it is a typing slip, so compare the spelling letter by letter. Capital letters count.",
            "Un nombre que el juego no conoce",
            "Un nombre debe existir antes de usarlo. Lo creas con `let`, o es un parámetro o la variable de un bucle. Casi siempre es un error al teclear: compara letra por letra. Las mayúsculas cuentan.",
            "let signal = 7\nprint(signl)",
            "let signal = 7\nprint(signal)",
        )
        explain(
            ErrorCode.E_ASSIGN_UNDECLARED,
            "Changing something that does not exist",
            "`name = value` changes a variable you already have. The first time, write `let name = value`.",
            "Cambiar algo que no existe",
            "`nombre = valor` cambia una variable que ya tienes. La primera vez, escribe `let nombre = valor`.",
            "total = 5",
            "let total = 5",
        )
        explain(
            ErrorCode.E_ALREADY_DECLARED,
            "The same name twice",
            "`let` creates a new name. To change one you already have, leave out the `let`.",
            "El mismo nombre dos veces",
            "`let` crea un nombre nuevo. Para cambiar uno que ya tienes, quita el `let`.",
            "let power = 1\nlet power = 2",
            "let power = 1\npower = 2",
        )
        explain(
            ErrorCode.E_NAME_RESERVED,
            "A name the tests need",
            "The tests of this challenge use that name for something of their own. Give yours another name.",
            "Un nombre que usan las pruebas",
            "Las pruebas de este reto usan ese nombre para algo suyo. Ponle otro nombre a lo tuyo.",
        )
        explain(
            ErrorCode.E_NO_TESTS,
            "No tests yet",
            "This challenge asks you to write the tests. Each one is a `test` block with at least one `expect`.",
            "Aún no hay pruebas",
            "Este reto te pide escribir las pruebas. Cada una es un bloque `test` con al menos un `expect`.",
        )
        explain(
            ErrorCode.E_BREAK_OUTSIDE_LOOP,
            "`break` with no loop",
            "`break` leaves a loop early. Outside `for`, `while` or `repeat` there is nothing to leave.",
            "`break` sin bucle",
            "`break` sale antes de un bucle. Fuera de `for`, `while` o `repeat` no hay de dónde salir.",
            "break",
            "repeat 3 times\n  break\nend",
        )
        explain(
            ErrorCode.E_CONTINUE_OUTSIDE_LOOP,
            "`continue` with no loop",
            "`continue` jumps to the next turn of a loop, so it only works inside one.",
            "`continue` sin bucle",
            "`continue` salta a la siguiente vuelta de un bucle, así que solo funciona dentro de uno.",
            "continue",
            "repeat 3 times\n  continue\nend",
        )
        explain(
            ErrorCode.E_RETURN_OUTSIDE_FUNCTION,
            "`return` outside a function",
            "`return` gives a function's answer back to whoever called it. Check that the function is not closed too early.",
            "`return` fuera de una función",
            "`return` devuelve la respuesta de una función a quien la llamó. Comprueba que la función no se haya cerrado antes de tiempo.",
            "return 5",
            "func five()\n  return 5\nend",
        )
        explain(
            ErrorCode.E_BUILTIN_BANNED,
            "A shortcut that is switched off",
            "This challenge is about building that yourself, with loops and conditions.",
            "Un atajo desactivado",
            "Este reto consiste en construirlo tú, con bucles y condiciones.",
            "print(max([1, 2]))",
            "let best = 0\nfor n in [1, 2] do\n  if n > best then\n    best = n\n  end\nend\nprint(best)",
        )
        explain(
            ErrorCode.E_TEST_NOT_TOP_LEVEL,
            "A test inside a block",
            "Each `test` block is written on its own, outside everything else.",
            "Una prueba dentro de un bloque",
            "Cada bloque `test` se escribe por separado, fuera de todo lo demás.",
            "if true then\n  test \"one\"\n  end\nend",
            "test \"one\"\n  expect(1).toBe(1)\nend",
        )
        explain(
            ErrorCode.E_UNKNOWN_MATCHER,
            "A check `expect` does not have",
            "After `expect(...)` comes one of `toBe`, `toBeNear`, `toContain` or `toThrow`.",
            "Una comprobación que `expect` no tiene",
            "Después de `expect(...)` va `toBe`, `toBeNear`, `toContain` o `toThrow`.",
            "expect(2).toEqual(2)",
            "expect(2).toBe(2)",
        )
        explain(
            ErrorCode.E_EXPECT_WITHOUT_MATCHER,
            "An `expect` that checks nothing",
            "`expect(value)` only holds the value. Say what it should be, such as `.toBe(4)`.",
            "Un `expect` que no comprueba nada",
            "`expect(valor)` solo guarda el valor. Di cómo debe ser, por ejemplo `.toBe(4)`.",
            "expect(2 + 2)",
            "expect(2 + 2).toBe(4)",
        )
        explain(
            ErrorCode.E_UNKNOWN_TOOL,
            "A tool you do not have",
            "`import` brings in a tool from your toolkit, by its exact name. Make it there first.",
            "Una herramienta que no tienes",
            "`import` trae una herramienta de tu caja, por su nombre exacto. Créala allí primero.",
            "import clamp2\nprint(1)",
            "import clamp\nprint(clamp(5, 0, 3))",
        )
        explain(
            ErrorCode.E_TOOL_BANNED,
            "A tool that uses a shortcut",
            "The tool you imported uses something this challenge switches off. Solve it without that tool.",
            "Una herramienta que usa un atajo",
            "La herramienta que importaste usa algo que este reto desactiva. Resuélvelo sin ella.",
            "import biggest\nprint(biggest([1, 2]))",
            "print(2)",
        )
    }

    /** Classes and interfaces. */
    private fun objects() {
        group = ErrorGroup.OBJECTS
        explain(
            ErrorCode.E_SELF_OUTSIDE_CLASS,
            "`self` outside a class",
            "`self` is the object whose method is running, so it only exists inside the methods of a class.",
            "`self` fuera de una clase",
            "`self` es el objeto cuyo método se está ejecutando, así que solo existe dentro de los métodos de una clase.",
            "print(self)",
            "class Cell\n  func show()\n    print(self)\n  end\nend",
        )
        explain(
            ErrorCode.E_NO_SUPERCLASS,
            "`super` with no parent",
            "`super` reaches the class this one `extends`. Without `extends` there is none.",
            "`super` sin clase madre",
            "`super` llega a la clase que esta extiende con `extends`. Sin `extends` no hay ninguna.",
            "class Cell\n  func show()\n    super.show()\n  end\nend",
            "class Base\n  func show()\n  end\nend\nclass Cell extends Base\n  func show()\n    super.show()\n  end\nend",
        )
        explain(
            ErrorCode.E_NOT_A_CLASS,
            "Extending something that is not a class",
            "After `extends` goes the name of a class. For an interface, use `implements`.",
            "Extender algo que no es una clase",
            "Después de `extends` va el nombre de una clase. Para una interfaz, usa `implements`.",
            "interface Shape\nend\nclass Dot extends Shape\nend",
            "interface Shape\nend\nclass Dot implements Shape\nend",
        )
        explain(
            ErrorCode.E_NOT_AN_INTERFACE,
            "Implementing something that is not an interface",
            "After `implements` go the names of interfaces. For a class, use `extends`.",
            "Implementar algo que no es una interfaz",
            "Después de `implements` van nombres de interfaces. Para una clase, usa `extends`.",
            "class Shape\nend\nclass Dot implements Shape\nend",
            "class Shape\nend\nclass Dot extends Shape\nend",
        )
        explain(
            ErrorCode.E_INHERITANCE_CYCLE,
            "A family that goes in a circle",
            "A class cannot extend itself, directly or through others. Remove one of the `extends`.",
            "Una familia en círculo",
            "Una clase no puede extenderse a sí misma, ni directamente ni a través de otras. Quita uno de los `extends`.",
            "class A extends B\nend\nclass B extends A\nend",
            "class A extends B\nend\nclass B\nend",
        )
        explain(
            ErrorCode.E_MEMBER_CONFLICT,
            "Two things with one name",
            "Inside a class, every field and method needs its own name, counting the ones it inherits.",
            "Dos cosas con un mismo nombre",
            "En una clase, cada campo y cada método necesita su propio nombre, contando los heredados.",
            "class Part\n  level = 1\nend\nclass Cell extends Part\n  func level()\n  end\nend",
            "class Part\n  charge = 1\nend\nclass Cell extends Part\n  func level()\n  end\nend",
        )
        explain(
            ErrorCode.E_OVERRIDE_MISMATCH,
            "A replacement that does not fit",
            "A method that replaces one of the parent's must be usable the same way: the same number of values, and public if the parent's is.",
            "Un reemplazo que no encaja",
            "Un método que reemplaza a uno de la clase madre debe usarse igual: los mismos valores, y público si el original lo es.",
            "class A\n  func add(n)\n  end\nend\nclass B extends A\n  func add()\n  end\nend",
            "class A\n  func add(n)\n  end\nend\nclass B extends A\n  func add(n)\n  end\nend",
        )
        explain(
            ErrorCode.E_INTERFACE_NOT_IMPLEMENTED,
            "A promise not kept",
            "A class that `implements` an interface must have every method the interface lists, public and with the same number of values.",
            "Una promesa sin cumplir",
            "Una clase que implementa una interfaz debe tener todos sus métodos, públicos y con la misma cantidad de valores.",
            "interface Shape\n  func area()\nend\nclass Dot implements Shape\nend",
            "interface Shape\n  func area()\nend\nclass Dot implements Shape\n  func area()\n    return 0\n  end\nend",
        )
        explain(
            ErrorCode.E_CANNOT_INSTANTIATE,
            "An object made from an interface",
            "An interface only lists what a class must do. Create an object of a class that implements it.",
            "Un objeto creado de una interfaz",
            "Una interfaz solo enumera lo que una clase debe hacer. Crea un objeto de una clase que la implemente.",
            "interface Shape\nend\nShape()",
            "interface Shape\nend\nclass Dot implements Shape\nend\nDot()",
        )
        explain(
            ErrorCode.E_RETURN_VALUE_IN_INIT,
            "`init` giving something back",
            "`init` only sets up the new object. The object itself is what you get back.",
            "`init` devolviendo algo",
            "`init` solo prepara el objeto nuevo. Lo que se recibe es el propio objeto.",
            "class Cell\n  init()\n    return 1\n  end\nend",
            "class Cell\n  charge = 0\n  init()\n    self.charge = 1\n  end\nend",
        )
        explain(
            ErrorCode.E_NO_SUCH_MEMBER,
            "A field or method that is not there",
            "What comes after the dot must be something that value has. Check the spelling, and which class the object really is.",
            "Un campo o método que no está",
            "Lo que va después del punto debe ser algo que ese valor tenga. Revisa la escritura y de qué clase es en realidad el objeto.",
            "class Cell\n  charge = 1\nend\nprint(Cell().power)",
            "class Cell\n  charge = 1\nend\nprint(Cell().charge)",
        )
        explain(
            ErrorCode.E_CANNOT_ASSIGN_MEMBER,
            "A field that cannot be changed",
            "Only the fields of your own objects can be set. Methods, and the parts of texts or lists, cannot.",
            "Un campo que no se puede cambiar",
            "Solo se pueden cambiar los campos de tus propios objetos. Ni los métodos ni las partes de textos o listas.",
            "let name = \"relay\"\nname.size = 3",
            "let name = \"relay\"\nprint(len(name))",
        )
        explain(
            ErrorCode.E_RECORD_IMMUTABLE,
            "A record cannot change",
            "Once a record is made its fields stay as they are. To get a different one, create it.",
            "Un record no cambia",
            "Una vez creado un record, sus campos no cambian. Para tener uno distinto, créalo.",
            "record Cell\n  charge\nend\nlet c = Cell(1)\nc.charge = 2",
            "record Cell\n  charge\nend\nlet c = Cell(1)\nc = Cell(2)",
        )
        explain(
            ErrorCode.E_PRIVATE_MEMBER,
            "Something private",
            "Only the code inside the class can use a `private` field or method. Ask the object through a public method.",
            "Algo privado",
            "Solo el código de la clase puede usar un campo o método `private`. Pídeselo al objeto con un método público.",
            "class Cell\n  private charge = 1\nend\nprint(Cell().charge)",
            "class Cell\n  private charge = 1\n  func level()\n    return self.charge\n  end\nend\nprint(Cell().level())",
        )
    }

    /** Type annotations. */
    private fun types() {
        group = ErrorGroup.TYPES
        explain(
            ErrorCode.E_UNKNOWN_TYPE,
            "A type Hax does not know",
            "The types are `number`, `text`, `bool`, `list`, `map`, `function`, and the ones your program declares.",
            "Un tipo que Hax no conoce",
            "Los tipos son `number`, `text`, `bool`, `list`, `map`, `function` y los que declare tu programa.",
            "let x: int = 1",
            "let x: number = 1",
        )
        explain(
            ErrorCode.E_TYPE_ARGUMENTS,
            "The wrong number of types in `< >`",
            "A `list<...>` takes one type, a `map<..., ...>` takes two, and a generic class as many as it declares.",
            "Cantidad de tipos equivocada en `< >`",
            "Una `list<...>` lleva un tipo, un `map<..., ...>` lleva dos y una clase genérica los que declare.",
            "let x: list<number, text> = []",
            "let x: list<number> = []",
        )
        explain(
            ErrorCode.E_WRONG_TYPE,
            "A value of the wrong kind",
            "The annotation says what kind of value goes here. Give that kind, or change the annotation if it is the one that is wrong.",
            "Un valor de otra clase",
            "La anotación dice qué clase de valor va aquí. Da uno de esa clase, o cambia la anotación si es ella la equivocada.",
            "let power: number = \"9\"",
            "let power: number = 9",
        )
        explain(
            ErrorCode.E_SIGNATURE_MISMATCH,
            "Types that do not match",
            "A method must use the same types as the interface or parent class that declares it.",
            "Tipos que no coinciden",
            "Un método debe usar los mismos tipos que la interfaz o la clase madre que lo declara.",
            "interface A\n  func f(): number\nend\nclass B implements A\n  func f(): text\n    return \"\"\n  end\nend",
            "interface A\n  func f(): number\nend\nclass B implements A\n  func f(): number\n    return 0\n  end\nend",
        )
    }

    /** What can only be seen once the values are there. */
    private fun values() {
        group = ErrorGroup.RUNNING
        explain(
            ErrorCode.E_NOT_CALLABLE,
            "Calling something that is not a function",
            "Brackets after a name run it. Only functions, methods and classes can be run.",
            "Llamar a algo que no es una función",
            "Los paréntesis tras un nombre lo ejecutan. Solo se ejecutan funciones, métodos y clases.",
            "let x = 5\nx()",
            "let x = 5\nprint(x)",
        )
        explain(
            ErrorCode.E_WRONG_ARG_COUNT,
            "Too many values, or too few",
            "A call gives one value for each name between the brackets of the function.",
            "Valores de más o de menos",
            "Una llamada da un valor por cada nombre entre los paréntesis de la función.",
            "func add(a, b)\n  return a + b\nend\nadd(1)",
            "func add(a, b)\n  return a + b\nend\nadd(1, 2)",
        )
        explain(
            ErrorCode.E_TYPE_MISMATCH,
            "Values that do not go together",
            "Hax never turns one kind of value into another by itself. To join a number to a text, use `str(...)` first.",
            "Valores que no combinan",
            "Hax nunca convierte un valor en otra clase por su cuenta. Para unir un número a un texto, usa `str(...)` antes.",
            "print(\"Node \" + 4)",
            "print(\"Node \" + str(4))",
        )
        explain(
            ErrorCode.E_EXPECTED_BOOL,
            "A condition that is not yes or no",
            "`if`, `while`, `and`, `or` and `not` need `true` or `false`. A comparison gives one.",
            "Una condición que no es sí o no",
            "`if`, `while`, `and`, `or` y `not` necesitan `true` o `false`. Una comparación da uno.",
            "let x = 1\nif x then\nend",
            "let x = 1\nif x > 0 then\nend",
        )
        explain(
            ErrorCode.E_EXPECTED_NUMBER,
            "A number was needed",
            "This place only takes a number. To read one from a text, use `num(...)`.",
            "Hacía falta un número",
            "Aquí solo vale un número. Para leerlo de un texto, usa `num(...)`.",
            "for i from 1 to \"3\" do\nend",
            "for i from 1 to 3 do\nend",
        )
        explain(
            ErrorCode.E_EXPECTED_INTEGER,
            "A whole number was needed",
            "Positions and counts have no decimals. `//` divides and drops them.",
            "Hacía falta un número entero",
            "Las posiciones y las cantidades no llevan decimales. `//` divide y los quita.",
            "let xs = [1, 2]\nprint(xs[0.5])",
            "let xs = [1, 2]\nprint(xs[1 // 2])",
        )
        explain(
            ErrorCode.E_NOT_ITERABLE,
            "Nothing to go through",
            "`for ... in` walks a list, a text or a map. To count, use `for i from 1 to n do` or `repeat n times`.",
            "No hay nada que recorrer",
            "`for ... in` recorre una lista, un texto o un mapa. Para contar, usa `for i from 1 to n do` o `repeat n times`.",
            "for i in 3 do\nend",
            "for i from 1 to 3 do\nend",
        )
        explain(
            ErrorCode.E_DIV_ZERO,
            "Dividing by zero",
            "No number is the answer to that. Check the divisor before you divide.",
            "Dividir entre cero",
            "Ningún número es la respuesta. Revisa el divisor antes de dividir.",
            "let n = 0\nprint(8 / n)",
            "let n = 0\nif n != 0 then\n  print(8 / n)\nend",
        )
        explain(
            ErrorCode.E_INDEX_OUT_OF_RANGE,
            "A position that does not exist",
            "Positions start at 0, so the last one is `len(list) - 1`.",
            "Una posición que no existe",
            "Las posiciones empiezan en 0, así que la última es `len(list) - 1`.",
            "let xs = [1, 2]\nprint(xs[2])",
            "let xs = [1, 2]\nprint(xs[len(xs) - 1])",
        )
        explain(
            ErrorCode.E_KEY_NOT_FOUND,
            "A key that is not in the map",
            "Reading a map only works for keys it has. `has(map, key)` asks first.",
            "Una clave que no está en el mapa",
            "Solo se pueden leer las claves que el mapa tiene. `has(map, key)` pregunta antes.",
            "let m = {\"a\": 1}\nprint(m[\"b\"])",
            "let m = {\"a\": 1}\nif has(m, \"b\") then\n  print(m[\"b\"])\nend",
        )
        explain(
            ErrorCode.E_UNHASHABLE_KEY,
            "A key that cannot be one",
            "The keys of a map are texts, numbers or enum values.",
            "Una clave que no puede serlo",
            "Las claves de un mapa son textos, números o valores de un enum.",
            "let m = {}\nm[[1]] = 2",
            "let m = {}\nm[1] = 2",
        )
        explain(
            ErrorCode.E_CANNOT_INDEX,
            "Square brackets on the wrong thing",
            "`[...]` picks an item from a list, a text or a map.",
            "Corchetes donde no van",
            "`[...]` elige un elemento de una lista, un texto o un mapa.",
            "let x = 5\nprint(x[0])",
            "let x = [5]\nprint(x[0])",
        )
        explain(
            ErrorCode.E_CANNOT_ASSIGN_INDEX,
            "A position that cannot be changed",
            "You can change the items of a list or a map. A text cannot be changed: build a new one.",
            "Una posición que no se puede cambiar",
            "Puedes cambiar los elementos de una lista o un mapa. Un texto no se puede cambiar: construye otro.",
            "let s = \"ab\"\ns[0] = \"c\"",
            "let s = \"ab\"\ns = \"c\" + s[1]",
        )
        explain(
            ErrorCode.E_BAD_ARG_TYPE,
            "The wrong kind of value for a function",
            "Each built-in function takes certain kinds of value. The message says which one, and in which place.",
            "Un valor de otra clase para una función",
            "Cada función incorporada admite ciertas clases de valor. El mensaje dice cuál, y en qué posición.",
            "print(upper(5))",
            "print(upper(\"a\"))",
        )
        explain(
            ErrorCode.E_BAD_ARGUMENT,
            "A value the function cannot work with",
            "The kind is right but the value is not, such as the largest item of an empty list. Check for that case first.",
            "Un valor con el que la función no puede",
            "La clase es correcta, pero el valor no: por ejemplo, el mayor de una lista vacía. Revisa ese caso antes.",
            "print(max([]))",
            "print(max([1]))",
        )
        explain(
            ErrorCode.E_INT_OVERFLOW,
            "A number that grew too big",
            "A calculation passed the largest whole number. Check what keeps growing.",
            "Un número que creció demasiado",
            "Un cálculo superó el mayor número entero. Revisa qué no deja de crecer.",
            "print(9000000000000000000 * 2)",
            "print(9000 * 2)",
        )
        explain(
            ErrorCode.E_ENTRY_NOT_FOUND,
            "The function the challenge asks for is missing",
            "The tests call your function by name. Use the exact name from the problem.",
            "Falta la función que pide el reto",
            "Las pruebas llaman a tu función por su nombre. Usa el nombre exacto del enunciado.",
        )
        explain(
            ErrorCode.E_THROW_NOT_ERROR,
            "Throwing something that is not an error",
            "`throw` takes an error, such as `Error(\"message\")` or an object of a class that extends `Error`.",
            "Lanzar algo que no es un error",
            "`throw` lanza un error, como `Error(\"mensaje\")` o un objeto de una clase que extienda `Error`.",
            "throw \"empty\"",
            "try\n  throw Error(\"empty\")\ncatch e\n  print(e.message)\nend",
        )
        explain(
            ErrorCode.E_UNCAUGHT,
            "An error nobody caught",
            "The program threw an error and no `catch` was waiting for it. Catch it where you can do something about it.",
            "Un error que nadie atrapó",
            "El programa lanzó un error y ningún `catch` lo esperaba. Atrápalo donde puedas hacer algo con él.",
            "throw Error(\"empty\")",
            "try\n  throw Error(\"empty\")\ncatch e\n  print(e.message)\nend",
        )
        explain(
            ErrorCode.E_EXPECT_FAILED,
            "A test that did not pass",
            "What `expect` was given is not what the matcher says. One of the two is wrong: the code or the test.",
            "Una prueba que no pasó",
            "Lo que recibió `expect` no es lo que dice la comprobación. Una de las dos está mal: el código o la prueba.",
            "expect(2 + 2).toBe(5)",
            "expect(2 + 2).toBe(4)",
        )
    }

    /** The limits that keep a program from running for ever. */
    private fun limits() {
        explain(
            ErrorCode.E_STEP_LIMIT,
            "A program that does not finish",
            "Usually a loop whose condition never becomes false. Check that something inside it changes.",
            "Un programa que no termina",
            "Suele ser un bucle cuya condición nunca se vuelve falsa. Comprueba que algo cambie dentro.",
            "let n = 1\nwhile n > 0 do\n  n += 1\nend",
            "let n = 3\nwhile n > 0 do\n  n -= 1\nend",
        )
        explain(
            ErrorCode.E_RECURSION_DEPTH,
            "Calls that never stop",
            "A function that calls itself needs a case where it does not, and each call must get closer to it.",
            "Llamadas que no paran",
            "Una función que se llama a sí misma necesita un caso en el que no lo haga, y cada llamada debe acercarse a él.",
            "func down(n)\n  return down(n - 1)\nend\ndown(3)",
            "func down(n)\n  if n == 0 then\n    return 0\n  end\n  return down(n - 1)\nend\ndown(3)",
        )
        explain(
            ErrorCode.E_MEMORY_LIMIT,
            "Something grew too big",
            "A list, text or map kept growing. Look for a loop that adds without end.",
            "Algo creció demasiado",
            "Una lista, un texto o un mapa no dejó de crecer. Busca un bucle que añada sin fin.",
            "let s = \"ab\"\nrepeat 40 times\n  s = s + s\nend",
            "let s = \"ab\"\nrepeat 4 times\n  s = s + s\nend",
        )
        explain(
            ErrorCode.E_OUTPUT_LIMIT,
            "Too much printing",
            "Print less, or look for a loop that prints without end.",
            "Demasiado texto impreso",
            "Imprime menos, o busca un bucle que imprima sin fin.",
            "let s = \"aaaaaaaa\"\nrepeat 8 times\n  s = s + s\nend\nrepeat 100 times\n  print(s)\nend",
            "print(\"done\")",
        )
        explain(
            ErrorCode.E_TIMEOUT,
            "It took too long",
            "Look for a loop inside a loop that could do less work.",
            "Tardó demasiado",
            "Busca un bucle dentro de otro que pueda trabajar menos.",
        )
        explain(
            ErrorCode.E_INTERNAL,
            "A fault in the game",
            "This one is not yours. Changing the code a little may get round it.",
            "Un fallo del juego",
            "Este no es culpa tuya. Cambiar un poco el código puede evitarlo.",
        )
    }

    private fun modules() {
        group = ErrorGroup.NAMES
        explain(
            ErrorCode.E_MODULE_NOT_FIRST,
            "A `module` line in the wrong place",
            "`module` names the whole file, so it goes on its first line.",
            "Una línea `module` fuera de sitio",
            "`module` da nombre a todo el archivo, así que va en su primera línea.",
            "print(1)\nmodule storage",
            "module storage\nprint(1)",
        )
        explain(
            ErrorCode.E_PRIVATE_OUTSIDE_MODULE,
            "`private` with nothing to hide from",
            "Outside a class, `private` keeps a name inside its module. The file has to start with `module`.",
            "`private` sin de quién esconder",
            "Fuera de una clase, `private` deja un nombre dentro de su módulo. El archivo debe empezar con `module`.",
            "private func secret()\nend",
            "module vault\nprivate func secret()\nend",
        )
        explain(
            ErrorCode.E_NOT_IMPORTED,
            "A name from a module you have not imported",
            "A module shares its names only with the files that ask for it. Add `import` and its name.",
            "Un nombre de un módulo sin importar",
            "Un módulo solo comparte sus nombres con los archivos que lo piden. Añade `import` y su nombre.",
        )
        explain(
            ErrorCode.E_PRIVATE_NAME,
            "A name the module keeps to itself",
            "A `private` name can only be used in its own file. Use what the module offers instead.",
            "Un nombre que el módulo se guarda",
            "Un nombre `private` solo se usa en su propio archivo. Usa lo que el módulo ofrece.",
        )
    }

    private fun tasks() {
        group = ErrorGroup.RUNNING
        explain(
            ErrorCode.E_TASK_NEEDS_CALL,
            "`task` without a call",
            "A task is a call that waits for its turn, so `task` goes before a function call.",
            "`task` sin una llamada",
            "Una tarea es una llamada que espera su turno, así que `task` va antes de llamar a una función.",
            "let n = 1\nlet t = task n",
            "let t = task str(1)",
        )
        explain(
            ErrorCode.E_NOT_A_TASK,
            "Waiting for something that is not a task",
            "`await` takes what `task` gave back.",
            "Esperar algo que no es una tarea",
            "`await` recibe lo que devolvió `task`.",
            "let n = 1\nawait n",
            "let t = task str(1)\nawait t",
        )
        explain(
            ErrorCode.E_TASK_DEADLOCK,
            "Tasks waiting for each other",
            "A task cannot end while it waits for one that is waiting for it. Break the circle.",
            "Tareas que se esperan entre sí",
            "Una tarea no puede terminar si espera a otra que la está esperando a ella. Rompe el círculo.",
            "func f()\n  await t\nend\nlet t = task f()\nawait t",
            "func f()\nend\nlet t = task f()\nawait t",
        )
        explain(
            ErrorCode.E_TASK_LIMIT,
            "Too many tasks at once",
            "Only so many tasks can be unfinished. Await some before you start more.",
            "Demasiadas tareas a la vez",
            "Solo puede haber cierto número de tareas sin terminar. Espera algunas antes de empezar más.",
            "func f()\nend\nrepeat 200 times\n  task f()\nend",
            "func f()\nend\nrepeat 200 times\n  await task f()\nend",
        )
    }
}
