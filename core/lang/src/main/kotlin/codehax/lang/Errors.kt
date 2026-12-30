package codehax.lang

/**
 * 1-based position of a token or node in the source.
 * @property file the name of the source file, empty for a program compiled from a single text
 */
data class Span(val line: Int, val col: Int, val length: Int = 1, val file: String = "")

/**
 * Stable identifiers for everything the language can complain about.
 * The text shown to the player lives in core/i18n, keyed by these names (and optionally by a
 * `reason` entry in [HaxError.args], which selects a more specific message variant).
 */
enum class ErrorCode {
    // Lexer
    E_UNEXPECTED_CHAR,
    E_UNTERMINATED_STRING,
    E_BAD_ESCAPE,
    E_NUMBER_TOO_BIG,

    // Parser
    E_UNEXPECTED_TOKEN,
    E_EXPECTED_EXPRESSION,
    E_EXPECTED_NAME,
    E_MISSING_END,
    E_STRAY_BLOCK_KEYWORD,
    E_BAD_ASSIGN_TARGET,
    E_ASSIGN_IN_CONDITION,
    E_CHAINED_COMPARISON,
    E_FUNC_NOT_TOP_LEVEL,
    E_NESTING_TOO_DEEP,
    E_TRY_WITHOUT_CATCH,
    E_CLASS_NOT_TOP_LEVEL,
    E_IMPORT_NOT_TOP_LEVEL,

    /** `init`, `private`, `extends` or a default value in a `record`; `reason` says which. */
    E_NOT_IN_RECORD,
    E_ENUM_WITHOUT_VALUES,

    // Resolver (found before the program runs)
    E_UNDEFINED_VAR,
    E_ASSIGN_UNDECLARED,
    E_ALREADY_DECLARED,

    /** The challenge's tests declare or rely on the name, so the player cannot. */
    E_NAME_RESERVED,

    /** A challenge asks for tests and the player wrote none. */
    E_NO_TESTS,
    E_BREAK_OUTSIDE_LOOP,
    E_CONTINUE_OUTSIDE_LOOP,
    E_RETURN_OUTSIDE_FUNCTION,
    E_BUILTIN_BANNED,
    E_TEST_NOT_TOP_LEVEL,
    E_UNKNOWN_MATCHER,
    E_EXPECT_WITHOUT_MATCHER,
    E_SELF_OUTSIDE_CLASS,
    E_NO_SUPERCLASS,
    E_NOT_A_CLASS,
    E_NOT_AN_INTERFACE,
    E_INHERITANCE_CYCLE,
    E_MEMBER_CONFLICT,
    E_OVERRIDE_MISMATCH,
    E_INTERFACE_NOT_IMPLEMENTED,
    E_CANNOT_INSTANTIATE,
    E_RETURN_VALUE_IN_INIT,

    // Tools brought in with `import`
    E_UNKNOWN_TOOL,

    /** A tool uses a built-in the challenge forbids. */
    E_TOOL_BANNED,

    // Type checker (found before the program runs)
    E_UNKNOWN_TYPE,
    E_TYPE_ARGUMENTS,
    E_WRONG_TYPE,
    E_SIGNATURE_MISMATCH,

    // Runtime
    E_NOT_CALLABLE,
    E_WRONG_ARG_COUNT,
    E_TYPE_MISMATCH,
    E_EXPECTED_BOOL,
    E_EXPECTED_NUMBER,
    E_EXPECTED_INTEGER,
    E_NOT_ITERABLE,
    E_DIV_ZERO,
    E_INDEX_OUT_OF_RANGE,
    E_KEY_NOT_FOUND,
    E_UNHASHABLE_KEY,
    E_CANNOT_INDEX,
    E_CANNOT_ASSIGN_INDEX,
    E_BAD_ARG_TYPE,
    E_BAD_ARGUMENT,
    E_INT_OVERFLOW,
    E_ENTRY_NOT_FOUND,
    E_THROW_NOT_ERROR,
    E_UNCAUGHT,
    E_NO_SUCH_MEMBER,
    E_CANNOT_ASSIGN_MEMBER,
    E_PRIVATE_MEMBER,

    /** A field of a record was assigned. Found before running when the record's type is known. */
    E_RECORD_IMMUTABLE,
    E_EXPECT_FAILED,

    // Modules
    E_MODULE_NOT_FIRST,
    E_PRIVATE_OUTSIDE_MODULE,
    E_NOT_IMPORTED,
    E_PRIVATE_NAME,

    // Tasks
    E_TASK_NEEDS_CALL,
    E_NOT_A_TASK,
    E_TASK_DEADLOCK,
    E_TASK_LIMIT,

    // Sandbox limits
    E_STEP_LIMIT,
    E_RECURSION_DEPTH,
    E_MEMORY_LIMIT,
    E_OUTPUT_LIMIT,
    E_TIMEOUT,

    // Bugs in the game itself, never the player's fault
    E_INTERNAL,
}

/** A problem found in player code. [args] fill the placeholders of the localized message. */
data class HaxError(
    val code: ErrorCode,
    val span: Span,
    val args: Map<String, String> = emptyMap(),
)

/**
 * Errors a program may catch with `try ... catch`. The sandbox limits are deliberately not
 * catchable: otherwise `try ... catch` inside a loop could swallow the "ran too long" error and
 * keep running, and the limits would stop protecting anything.
 */
val ErrorCode.isCatchable: Boolean
    get() =
        when (this) {
            ErrorCode.E_STEP_LIMIT,
            ErrorCode.E_RECURSION_DEPTH,
            ErrorCode.E_MEMORY_LIMIT,
            ErrorCode.E_OUTPUT_LIMIT,
            ErrorCode.E_TIMEOUT,
            ErrorCode.E_INTERNAL,
            ErrorCode.E_TASK_LIMIT,
            -> false
            else -> true
        }

/**
 * Thrown while a program runs; always converted into a [HaxError] by [Hax].
 * @property value the error value the program sees in `catch`, when it was created by a `throw`
 */
class HaxException(
    val error: HaxError,
    val value: HaxObject? = null,
) : RuntimeException(error.code.name, null, false, false)
