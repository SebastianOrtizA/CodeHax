package codehax.design

enum class WordGroup(
    val title: Int,
) {
    VALUES(R.string.words_values),
    DECIDE(R.string.words_decide),
    REPEAT(R.string.words_repeat),
    FUNCTIONS(R.string.words_functions),
    ERRORS(R.string.words_errors),
    OBJECTS(R.string.words_objects),
    TESTS(R.string.words_tests),
    TASKS(R.string.words_tasks),
    MODULES(R.string.words_modules),
}

/** A word of the language, with what the word list says about it. */
class Word(
    val text: String,
    val chapter: String,
    val group: WordGroup,
    val explanation: Int,
    val example: String,
)

val WORDS =
    listOf(
        Word("print", "output", WordGroup.VALUES, R.string.word_print, "print(\"Hi\")"),
        Word("return", "output", WordGroup.VALUES, R.string.word_return, "return total"),
        Word("let", "variables", WordGroup.VALUES, R.string.word_let, "let power = 10"),
        Word("if", "conditionals", WordGroup.DECIDE, R.string.word_if, "if power > 50 then\n  print(\"on\")\nend"),
        Word("elif", "conditionals", WordGroup.DECIDE, R.string.word_elif, "elif power > 10 then"),
        Word("else", "conditionals", WordGroup.DECIDE, R.string.word_else, "else\n  print(\"off\")"),
        Word("and", "conditionals", WordGroup.DECIDE, R.string.word_and, "a > 0 and b > 0"),
        Word("or", "conditionals", WordGroup.DECIDE, R.string.word_or, "a > 0 or b > 0"),
        Word("not", "conditionals", WordGroup.DECIDE, R.string.word_not, "not ready"),
        Word("true", "conditionals", WordGroup.DECIDE, R.string.word_true, "let ready = true"),
        Word("false", "conditionals", WordGroup.DECIDE, R.string.word_false, "let ready = false"),
        Word("for", "loops", WordGroup.REPEAT, R.string.word_for, "for c in cells do\n  print(c)\nend"),
        Word("while", "loops", WordGroup.REPEAT, R.string.word_while, "while power < 9 do\n  power += 1\nend"),
        Word("repeat", "loops", WordGroup.REPEAT, R.string.word_repeat, "repeat 3 times\n  print(\"pulse\")\nend"),
        Word("break", "loops", WordGroup.REPEAT, R.string.word_break, "break"),
        Word("continue", "loops", WordGroup.REPEAT, R.string.word_continue, "continue"),
        Word("func", "functions", WordGroup.FUNCTIONS, R.string.word_func, "func double(n)\n  return n * 2\nend"),
        Word("try", "errors", WordGroup.ERRORS, R.string.word_try, "try\n  load()\ncatch e\n  print(e.message)\nend"),
        Word("throw", "errors", WordGroup.ERRORS, R.string.word_throw, "throw Error(\"empty\")"),
        Word("fn", "functional", WordGroup.FUNCTIONS, R.string.word_fn, "map(list, fn(x) -> x * 2)"),
        Word("class", "classes", WordGroup.OBJECTS, R.string.word_class, "class Cell\nend"),
        Word("init", "classes", WordGroup.OBJECTS, R.string.word_init, "init(size)\n  self.size = size\nend"),
        Word("self", "classes", WordGroup.OBJECTS, R.string.word_self, "self.size"),
        Word("private", "encapsulation", WordGroup.OBJECTS, R.string.word_private, "private size: number"),
        Word("extends", "inheritance", WordGroup.OBJECTS, R.string.word_extends, "class Square extends Rect"),
        Word("super", "inheritance", WordGroup.OBJECTS, R.string.word_super, "super.init(side, side)"),
        Word("interface", "interfaces", WordGroup.OBJECTS, R.string.word_interface, "interface Shape\nend"),
        Word("implements", "interfaces", WordGroup.OBJECTS, R.string.word_implements, "class Dot implements Shape"),
        Word("nil", "optionals", WordGroup.VALUES, R.string.word_nil, "let owner = nil"),
        Word("test", "testing", WordGroup.TESTS, R.string.word_test, "test \"adds\"\n  expect(1 + 1).toBe(2)\nend"),
        Word("expect", "testing", WordGroup.TESTS, R.string.word_expect, "expect(area).toBe(4)"),
        Word("record", "factories", WordGroup.OBJECTS, R.string.word_record, "record Point\n  x: number\nend"),
        Word("enum", "factories", WordGroup.OBJECTS, R.string.word_enum, "enum Color\n  RED, BLUE\nend"),
        Word("task", "concurrency", WordGroup.TASKS, R.string.word_task, "let job = task charge(cell)"),
        Word("await", "concurrency", WordGroup.TASKS, R.string.word_await, "let done = await job"),
        Word("module", "architecture", WordGroup.MODULES, R.string.word_module, "module storage"),
        Word("import", "architecture", WordGroup.MODULES, R.string.word_import, "import storage"),
    )
