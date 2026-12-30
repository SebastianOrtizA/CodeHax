package codehax.i18n

internal object English {
    val templates: Map<String, String> =
        mapOf(
            // Lexer
            "E_UNEXPECTED_CHAR" to "I don't understand the character `{char}` here.",
            "E_UNTERMINATED_STRING" to "This text is missing its closing quote (\").",
            "E_BAD_ESCAPE" to "`\\{char}` is not a valid escape. Use \\n, \\t, \\\" or \\\\.",
            "E_NUMBER_TOO_BIG" to "The number {text} is too big.",
            // Parser
            "E_UNEXPECTED_TOKEN" to "I expected {expected} here, but found {found}.",
            "E_EXPECTED_EXPRESSION" to "I expected a value here, but found {found}.",
            "E_EXPECTED_NAME" to "I expected a name here, but found {found}.",
            "E_EXPECTED_NAME.reserved" to
                "`{found}` is a reserved word, so it can't be used as a name. Pick another one.",
            "E_MISSING_END" to "The `{keyword}` on line {line} needs an `end`.",
            "E_STRAY_BLOCK_KEYWORD" to "This `{keyword}` doesn't match any block.",
            "E_BAD_ASSIGN_TARGET" to "You can only assign to a variable, a field, or an item of a list or map.",
            "E_ASSIGN_IN_CONDITION" to "A condition compares with `==`. A single `=` assigns a value.",
            "E_CHAINED_COMPARISON" to "Comparisons can't be chained. Write `a < b and b < c` instead.",
            "E_FUNC_NOT_TOP_LEVEL" to "Functions must be defined at the top level, not inside another block.",
            "E_NESTING_TOO_DEEP" to "This code is nested too deeply to read.",
            "E_TRY_WITHOUT_CATCH" to "A `try` needs a `catch` or a `finally` part.",
            // Resolver
            "E_UNDEFINED_VAR" to "I don't know `{name}`. Did you mean `{suggestion}`?",
            "E_UNDEFINED_VAR.plain" to "I don't know `{name}`. Did you create it with `let` first?",
            "E_UNDEFINED_VAR.member" to "`{name}` belongs to the object. Write `self.{name}`.",
            "E_ASSIGN_UNDECLARED.member" to "`{name}` belongs to the object. Write `self.{name}`.",
            "E_ASSIGN_UNDECLARED" to
                "`{name}` doesn't exist yet. Did you mean `{suggestion}`? (Use `let` to create a new variable.)",
            "E_ASSIGN_UNDECLARED.plain" to "`{name}` doesn't exist yet. Use `let {name} = ...` to create it.",
            "E_ALREADY_DECLARED" to "`{name}` already exists here. Use `{name} = ...` to change it.",
            "E_NO_TESTS" to "Write at least one `test` block.",
            "E_NAME_RESERVED" to "The tests of this challenge use the name `{name}`. Choose another name for yours.",
            "E_BREAK_OUTSIDE_LOOP" to "`break` only works inside a loop.",
            "E_CONTINUE_OUTSIDE_LOOP" to "`continue` only works inside a loop.",
            "E_RETURN_OUTSIDE_FUNCTION" to "`return` only works inside a function.",
            "E_BUILTIN_BANNED" to "`{name}` is not allowed in this challenge. Build it yourself!",
            "E_IMPORT_NOT_TOP_LEVEL" to "`import` goes on its own line, outside every block.",
            "E_NOT_IN_RECORD" to "A record only has fields and methods.",
            "E_NOT_IN_RECORD.init" to
                "A record has no `init`: its fields are given in order when it is created.",
            "E_NOT_IN_RECORD.private" to "Every field and method of a record is public.",
            "E_NOT_IN_RECORD.extends" to "A record can't extend anything. It can implement interfaces.",
            "E_NOT_IN_RECORD.default" to "A record's fields have no default: each one is given when it is created.",
            "E_ENUM_WITHOUT_VALUES" to "`{name}` needs at least one value between `enum` and `end`.",
            "E_RECORD_IMMUTABLE" to
                "`{record}` is a record, so `{name}` can't be changed. Make a new `{record}` instead.",
            "E_UNKNOWN_TOOL" to "There is no tool called `{name}`. Did you mean `{suggestion}`?",
            "E_UNKNOWN_TOOL.plain" to "There is no tool called `{name}`. Make it in your toolkit first.",
            "E_UNKNOWN_TOOL.module" to "There is no module or tool called `{name}`.",
            "E_MODULE_NOT_FIRST" to "`module` goes on the first line of its file.",
            "E_PRIVATE_OUTSIDE_MODULE" to
                "`private` here needs a module. Start the file with `module` and a name.",
            "E_PRIVATE_OUTSIDE_MODULE.what" to
                "`private` goes before a `func`, `class`, `record`, `enum`, `interface` or `let`.",
            "E_NOT_IMPORTED" to "`{name}` is in the module `{module}`. Add `import {module}` to this file.",
            "E_PRIVATE_NAME" to "`{name}` is private to the module `{module}`, so only that file can use it.",
            "E_TASK_NEEDS_CALL" to "`task` goes before a call, such as `task load()`.",
            "E_NOT_A_TASK" to "`await` waits for a task, but this is {got}.",
            "E_TASK_DEADLOCK" to "Every task is waiting for another one, so none of them can go on.",
            "E_TASK_LIMIT" to
                "More than {max} tasks were waiting to finish. Await some before starting more.",
            "E_TOOL_BANNED" to "The tool `{name}` uses `{builtin}`, which this challenge does not allow.",
            // Runtime
            "E_NOT_CALLABLE" to "A value of type {type} can't be called like a function.",
            "E_WRONG_ARG_COUNT" to "`{name}` takes {expected} value(s) but got {got}.",
            "E_TYPE_MISMATCH" to "Can't use `{op}` with {left} and {right}.",
            "E_TYPE_MISMATCH.use_str" to
                "Can't use `{op}` with {left} and {right}. Use `str(...)` to turn a value into text first.",
            "E_TYPE_MISMATCH.unary" to "Can't use `{op}` with a value of type {left}.",
            "E_EXPECTED_BOOL" to
                "A condition must be true or false, but this is a value of type {got}. " +
                "Compare with `==`, `<`, ... to get one.",
            "E_EXPECTED_NUMBER" to "I expected a number here, but got a value of type {got}.",
            "E_EXPECTED_INTEGER" to "I expected a whole number here, but got {got}.",
            "E_NOT_ITERABLE" to "You can only loop over a list, text or map, not a value of type {type}.",
            "E_DIV_ZERO" to "You can't divide by zero.",
            "E_INDEX_OUT_OF_RANGE" to
                "Position {index} doesn't exist. This has {length} item(s), and positions start at 0.",
            "E_KEY_NOT_FOUND" to "The key {key} isn't in the map. Check with `has(map, key)` first.",
            "E_UNHASHABLE_KEY" to "Map keys must be text, numbers or enum values, not a value of type {type}.",
            "E_CANNOT_INDEX" to "A value of type {type} can't be indexed with `[...]`.",
            "E_CANNOT_ASSIGN_INDEX" to "A value of type {type} can't be changed by position.",
            "E_BAD_ARG_TYPE" to
                "`{function}` expected {expected} for argument {position}, but got a value of type {got}.",
            "E_BAD_ARGUMENT" to "`{function}` can't use that value.",
            "E_BAD_ARGUMENT.empty_list" to "`{function}` needs a list with at least one item.",
            "E_BAD_ARGUMENT.negative" to "`{function}` can't use a negative number here.",
            "E_BAD_ARGUMENT.not_a_number" to "`{function}` can't turn \"{value}\" into a number.",
            "E_BAD_ARGUMENT.out_of_range" to "`{function}` got a number that is out of range.",
            "E_BAD_ARGUMENT.zero_step" to "The step of a `{function}` can't be 0.",
            "E_BAD_ARGUMENT.empty_separator" to "`{function}` needs a separator that isn't empty.",
            "E_BAD_ARGUMENT.empty_pattern" to "`{function}` needs text to look for that isn't empty.",
            "E_BAD_ARGUMENT.mixed_types" to "`{function}` can sort numbers or text, but not a mix of both.",
            "E_INT_OVERFLOW" to "That number got too big to handle.",
            "E_ENTRY_NOT_FOUND" to "This challenge needs a function named `{name}`.",
            "E_THROW_NOT_ERROR" to
                "You can only throw an error, like `throw Error(\"message\")`. This is a value of type {got}.",
            "E_UNCAUGHT" to "Your program threw an error that nothing caught: {message}",
            "E_NO_SUCH_MEMBER" to "A value of type {type} has no `{name}`.",
            "E_CLASS_NOT_TOP_LEVEL" to "Classes, records, enums and interfaces must be defined at the top level.",
            "E_SELF_OUTSIDE_CLASS" to "`self` and `super` only work inside the methods of a class.",
            "E_NO_SUPERCLASS" to "This class doesn't extend another one, so there is no `super`.",
            "E_NOT_A_CLASS" to "`{name}` isn't a class, so it can't be extended.",
            "E_NOT_AN_INTERFACE" to "`{name}` isn't an interface, so it can't be implemented.",
            "E_INHERITANCE_CYCLE" to "`{class}` ends up extending itself.",
            "E_MEMBER_CONFLICT" to "`{class}` already has something called `{name}`. Pick another name.",
            "E_OVERRIDE_MISMATCH" to
                "`{name}` replaces a method of `{class}`, so it must take the same {expected} value(s).",
            "E_OVERRIDE_MISMATCH.private" to
                "`{name}` replaces a public method of `{class}`, so it can't be private.",
            "E_INTERFACE_NOT_IMPLEMENTED" to
                "`{class}` implements `{interface}`, but it has no `{method}` method.",
            "E_INTERFACE_NOT_IMPLEMENTED.private" to
                "`{method}` in `{class}` can't be private, because `{interface}` requires it.",
            "E_INTERFACE_NOT_IMPLEMENTED.parameters" to
                "`{method}` in `{class}` must take {expected} value(s), as `{interface}` says.",
            "E_CANNOT_INSTANTIATE" to "`{name}` is an interface. Create a class that implements it instead.",
            "E_CANNOT_INSTANTIATE.enum" to "`{name}` is an enum. Use one of its values, such as `{name}.{value}`.",
            "E_RETURN_VALUE_IN_INIT" to "`init` sets up the object; it can't return a value.",
            "E_UNKNOWN_TYPE" to
                "I don't know the type `{name}`. Use number, text, bool, list, map, function or a type of your program.",
            "E_TYPE_ARGUMENTS" to "`{name}` takes {expected} type(s) between `<` and `>`.",
            "E_WRONG_TYPE.variable" to "`{name}` holds {expected}, but this is {got}.",
            "E_WRONG_TYPE.argument" to "Value {position} of `{name}` must be {expected}, but this is {got}.",
            "E_WRONG_TYPE.return" to "`{name}` returns {expected}, but this is {got}.",
            "E_WRONG_TYPE.key" to "The keys of this map are {expected}, but this is {got}.",
            "E_WRONG_TYPE" to "Expected {expected}, but this is {got}.",
            "E_SIGNATURE_MISMATCH" to
                "The types of `{name}` in `{class}` don't match the ones `{other}` declares.",
            "E_TEST_NOT_TOP_LEVEL" to "Tests must be written at the top level, not inside another block.",
            "E_UNKNOWN_MATCHER" to "`expect` has no `{name}`. Use toBe, toBeNear, toContain or toThrow.",
            "E_EXPECT_WITHOUT_MATCHER" to "This `expect` checks nothing. Add something like `.toBe(...)`.",
            "E_EXPECT_FAILED" to "An expectation was not met.",
            "E_EXPECT_FAILED.be" to "Expected {expected}, but got {actual}.",
            "E_EXPECT_FAILED.near" to "Expected a number close to {expected}, but got {actual}.",
            "E_EXPECT_FAILED.contain" to "Expected {actual} to contain {expected}.",
            "E_EXPECT_FAILED.not_a_container" to "`toContain` needs text, a list or a map, but got {actual}.",
            "E_EXPECT_FAILED.throw" to "Expected an error, but nothing was thrown.",
            "E_EXPECT_FAILED.not_a_function" to
                "`toThrow` needs a function, like `expect(fn() -> f(1)).toThrow()`. It got {actual}.",
            "E_CANNOT_ASSIGN_MEMBER" to "You can't change `.` fields of a value of type {type}.",
            "E_CANNOT_ASSIGN_MEMBER.method" to "`{name}` is a method, so it can't be assigned a value.",
            "E_PRIVATE_MEMBER" to "`{name}` is private: only the code inside `{class}` can use it.",
            // Sandbox limits
            "E_STEP_LIMIT" to "Your program ran too long. Is there an infinite loop?",
            "E_RECURSION_DEPTH" to "Too many function calls inside each other. Does your recursion ever stop?",
            "E_MEMORY_LIMIT" to "Your program is trying to use too much memory (a {what} grew too big).",
            "E_OUTPUT_LIMIT" to "Your program printed too much.",
            "E_TIMEOUT" to "Your program took too long to finish.",
            "E_INTERNAL" to "Something went wrong inside the game (not your fault). Details: {detail}",
        )
}
