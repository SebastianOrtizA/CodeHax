# Hax language specification (v1 draft)

Hax is the beginner-friendly language players write in CodeHax. It grows with the curriculum: Act I uses the core, Act II adds objects, Act III adds tests. Features are unlocked per chapter in the game, but the language itself is one grammar.

## 1. Lexical rules
- Source is UTF-8. Identifiers: letter or `_`, then letters, digits or `_`. Unicode letters (ñ, á) are allowed.
- Comments start with `#` and run to the end of the line.
- Statements end at a newline. There are no semicolons. A line ending in an operator or `,` continues on the next line, as does anything inside `()`, `[]` or `{}`.
- Keywords (English only in v1; the lexer uses a table so aliases can be added):
  `let func return if then elif else end while do for in from to step repeat times break continue and or not true false nil class interface extends implements private init self super try catch finally throw fn test import`
- `module`, `task` and `await` are contextual too: `module` only as the first line of a file, `task` and `await` only with a name right after them.
- `record` and `enum` are **contextual**: they declare a type only at the start of a line with a name after them. Anywhere else they are ordinary names (`journal.record(x)`, `let record = 0`).
- Numbers: `42`, `3.14`. Text: `"..."` with escapes `\n \t \" \\`.

## 2. Types and values
| Type | Notes |
|---|---|
| number | Whole numbers are exact (64-bit; overflow is an error). Decimals are doubles. Prints as `3`, not `3.0`. `2 == 2.0` is true. |
| text | Immutable. `+` joins. `t[i]` indexes from 0. |
| bool | `true`, `false`. |
| list | Mutable, 0-based, `[1, 2, 3]`. |
| map | `{"a": 1}`. Keys are text, numbers or enum values. |
| nil | The absence of a value. |

No implicit conversion: `"a" + 1` is an error with the hint `str(1)`.

## 3. Operators (low to high precedence)
`or` · `and` · `not` · `== != < <= > >=` · `+ -` · `* / // %` · unary `-` · `**` · call, index, member (`f(x)`, `xs[i]`, `o.name`)

`/` always gives a decimal, `//` is whole-number division that rounds **down** (`-7 // 2` is `-4`), and `%` is the matching remainder, which takes the sign of the right-hand side (`-3 % 2` is `1`), so `n % 2 == 1` is a correct "is odd" test for negative numbers too. Dividing by zero (`/`, `//`, `%`) is an error. `**` with whole numbers is exact and an overflow is an error (never a silent wrap-around).

Comparison (`< <= > >=`) works on two numbers or two texts. `==` and `!=` work on anything; values of different types are simply not equal, and lists and maps compare by content.

**Conditions are strict:** `if`, `while`, `not`, `and` and `or` need real `true`/`false` values. `if x then` with a number is an error that tells the player to compare. `and`/`or` short-circuit.

## 4. Statements
```
let x = 1                 # declare
x = 2                     # reassign (error if x was never declared)
x += 1                    # also -=
if c then ... elif d then ... else ... end
while c do ... end
for item in list do ... end
for i from 1 to n [step k] do ... end
repeat n times ... end
break / continue
return [expr]
```

**Scope.** `if` and loop bodies each have their own scope; a variable declared inside is not visible after the `end`. Declaring a name twice in the same scope is an error (use `x = ...` to change it); shadowing a name from an outer scope is allowed. Top-level code sees names in the order they are declared; function bodies see every top-level name, so functions can call each other regardless of order. These checks run **before** the program starts (by the resolver), so a mistake is reported even on a line that would never have run.

**Loops.** `for i from a to b` includes both ends, counts up by 1 unless `step` says otherwise (a negative `step` counts down), and runs zero times when the range is empty. `for x in` walks a list (including items pushed while looping), the characters of a text, or the keys of a map. `repeat n times` needs a whole number `n >= 0`.

## 5. Functions and lambdas
```
func add(a, b)
  return a + b
end
let double = fn(x) -> x * 2
let show = fn(x)
  print(x)
end
```
Functions are first-class values. Recursion is allowed.

**Lambdas** come in two forms: `fn(x) -> expression` (the expression is returned) and `fn(x) ... end` (a block, which may span several lines even inside the parentheses of a call such as `map(xs, fn(x) ... end)`). An arrow body is an *expression*, so it cannot contain `if`, `while` and the like; use the block form for that.

**Closures.** A lambda keeps the scope it was created in alive and shares its variables (it captures the variable, not a copy of the value), so a function can return a lambda that remembers and changes state:
```
func make_counter()
  let n = 0
  return fn()
    n += 1
    return n
  end
end
```
Each iteration of a `for`/`repeat`/`while` body is a fresh scope, so a lambda created in a loop captures that iteration's loop variable. A lambda assigned with `let f = fn ...` is named `f` in error messages, and can call itself through `f`. Inside a lambda, `break`/`continue` cannot reach a loop outside it, and `return` returns from the lambda. Like functions, lambdas see every top-level name, wherever it is declared.

## 6. Classes and interfaces (Act II)
```
interface Shape
  func area(): number
end

class Circle implements Shape
  private r: number
  init(r: number)
    self.r = r
  end
  func area(): number
    return 3.14159 * self.r ** 2
  end
end

class TimedLogger extends Logger
  func log(msg: text)
    super.log("[t] " + msg)
  end
end
```
- Classes and interfaces are declared at the top level and, like functions, can be used before their declaration. They share one namespace with functions.
- **Objects** are created by calling the class: `Circle(2)`. Two objects are equal only if they are the same object. `type(obj)` is the class name.
- **Fields** are declared in the class body, optionally with a type and a default: `count = 0`, `private items: list<text> = []`. A field without a default starts as `nil`. Defaults are evaluated for each new object, parents first, and cannot use `self`. Using a field that was not declared is an error.
- **Methods** reach the object through `self` (`self.r`, never just `r`). `obj.method` without a call is a function value bound to `obj`.
- **`init`** is the constructor. A class without one uses its parent's. It cannot return a value.
- **`private`** members are accessible only to code written inside the class that declares them (on any object of that class), not to subclasses.
- **Inheritance** is single (`extends`). A method with the same name as a parent's public method overrides it and must take the same number of parameters; it cannot be private. A subclass cannot declare a field that a parent already has. `super.method(...)` calls the parent's version and `super.init(...)` the parent's constructor; it is not called automatically when the subclass has its own `init`.
- **Interfaces** list method signatures. A class may implement several (`implements A, B`). A missing, private or wrong-arity method is an error before the program runs.
- `print` shows an object's public fields: `Point(x: 1, y: 2)`.

### Records and enums (Act IV)
```
record Point
  x: number
  y: number
  func moved(dx: number): Point
    return Point(self.x + dx, self.y)
  end
end

enum Color
  RED
  GREEN, BLUE
end

let p = Point(1, 2)
print(p == Point(1, 2), Color.RED)    # true Color.RED
```
- Both are declared at the top level, can be used before their declaration and share the namespace of classes.
- A **record** is a value. It is created with all its fields, in the order declared, and they **cannot be changed** (`E_RECORD_IMMUTABLE`, found before running when the type is known). This is shallow: a list in a field can still be pushed to.
- Two records of the same type with equal fields are equal. They cannot be map keys.
- A record can have methods and `implements` interfaces. It has no `init`, `private`, `extends` or field defaults (`E_NOT_IN_RECORD`), and a class cannot extend it.
- `print` shows it like any object: `Point(x: 1, y: 2)`.
- An **enum** has a fixed set of values, one or several (comma separated) to a line, at least one. `Color.RED` is a value, `Color.values` a new list of all of them in order, and `value.name` its name as text.
- Each value is equal only to itself, can be a map key, prints as `Color.RED`, and `type(Color.RED)` is `"Color"`. A value the enum does not have is an error before the program runs.

## 7. Errors (Act II)
```
try
  throw Error("bad input")
catch e
  print(e.message)
finally
  print("done")
end
class NotFound extends Error end
```
`Error(message)` creates an error object, and `throw` accepts only error objects (anything else is an error that says so). The variable after `catch` holds the error and has two fields: `e.message` (text; for errors the language raises, this is the same message the player would see, in their language) and `e.kind` (`"Error"` for errors the program created, or the error code, such as `"E_DIV_ZERO"`, for errors the language raised). `print(e)` shows `kind: message`.

- Runtime problems (division by zero, index out of range, wrong types, ...) are caught the same way as thrown errors.
- **The sandbox limits cannot be caught** (steps, call depth, memory, output, timeout, internal errors): otherwise a `try`/`catch` inside a loop could swallow "ran too long" and run on. `finally` still runs when one of them stops the program.
- `finally` always runs: after the body, after the handler, and when the body returns, breaks, continues, or throws something not caught. A `return`/`break` inside `finally` replaces whatever was pending.
- `throw e` inside a handler re-throws; for a language error it keeps the original code and position. An error nothing catches ends the program with `E_UNCAUGHT` (for errors created with `Error(...)`) or the original code, and the output printed so far is kept.
- The `catch` variable exists only inside its handler. A `try` needs a `catch`, a `finally`, or both.
- `Error` is a built-in class. A program can extend it (`class NotFound extends Error end`); `e.kind` is then the class name. A subclass with its own `init` sets the message with `super.init(text)`. `message` and `kind` can be read but not assigned from outside the error class.

## 8. Optional types (Act II onward)
Annotations are optional: `x: number`, `func f(s: Shape): text`, `list<Shape>`. The type names are `number`, `text`, `bool`, `function`, `list`, `map` (the last two bare or as `list<T>` and `map<K, V>`), `any`, `Error`, and any class, interface, record or enum.

The type checker is **gradual** and runs before the program. It only reports what is certain to disagree with an annotation:
- Types come from annotations, literals and object creation. Anything else, including an unannotated variable or parameter, is `any`, which fits everywhere. `nil` also fits every type.
- Annotated variables, fields, parameters and return values are checked wherever a value is given to them, including `push`/`insert` into a `list<T>`.
- A class fits its ancestors and the interfaces they implement. Lists and maps fit by their item types.
- A value typed as an interface offers **only the interface's methods**. This is what enforces the Dependency Inversion challenges.
- Overrides and interface implementations must accept at least what the declared method accepts and return no more than it returns.

It does not check operators on their own (`"a" + 1` is still a run-time error), that every path of a function returns, or values that arrive through `any`: those are not re-checked while the program runs.

## 9. Tests (Act III)
```
test "leap years"
  expect(isLeapYear(2000)).toBe(true)
  expect(fn() -> isLeapYear("x")).toThrow()
end
```
- `test "name" ... end` goes at the top level. Names must be unique. A normal run skips test blocks; the host runs them (`hax test file.hax`).
- Each test runs on its own: the top-level code runs again first, so tests cannot affect each other, and each has the full sandbox limits.
- `expect(value)` needs a matcher, and an `expect` without one is an error before the program runs:
  - `toBe(x)`: equal as `==` sees it (lists and maps by content, objects by identity).
  - `toBeNear(x)` or `toBeNear(x, tolerance)`: numbers no further apart than the tolerance, 0.001 by default.
  - `toContain(x)`: part of a text, item of a list, or key of a map.
  - `toThrow()`: calls a function without parameters and requires an error. Sandbox limits do not count: they still stop the test.
- A failed expectation stops its test with `E_EXPECT_FAILED`; the other tests still run. `expect` also works outside `test` blocks, which the judge's test scripts use.

## 10. Built-in functions
- General: `print len str num int type`
- Testing: `expect` (see section 9)
- Math: `abs min max round floor ceil sqrt pow`
- Text: `upper lower trim split join contains substr replace chars index_of`
- Lists: `push pop insert remove_at sort reverse range sum copy`
- Maps: `keys values has`
- Higher-order (Act II): `map(list, f)`, `filter(list, predicate)`, `reduce(list, f, start)` (or `reduce(list, f)`, which starts from the first item; an empty list is then an error). Callbacks are called with one item (two for `reduce`: the running total, then the item) and may be lambdas, the player's functions or built-ins such as `str`. `filter`'s predicate must return `true`/`false`. These return new values and leave the list alone.
- Errors: `Error(message)`

Behaviour worth knowing:
- `print(a, b, ...)` prints its arguments separated by spaces, then a newline. Text inside lists and maps is shown quoted: `["a", 1]`.
- `push`, `pop`, `insert`, `remove_at` change the list they are given. `sort`, `reverse` and `copy` return a **new** value and leave their argument alone. `reverse` also works on text.
- `range(n)` is `[0, 1, ..., n-1]`; `range(a, b)` stops before `b`; `range(a, b, step)` may count down. (Unlike `for ... from ... to ...`, `range` excludes its end, as in Python.)
- `min`/`max` take several numbers or one list. `round` rounds halves away from zero; `round(x, digits)` keeps decimals. `floor`, `ceil`, `round`, `int` give whole numbers. `int` cuts toward zero; `num` and `int` accept text such as `"42"`.
- `split` needs a non-empty separator; `join` needs a list of text (use `str` first for numbers); `substr(text, start, length)` clamps `length` to the end; `replace` replaces every occurrence.
- Indexes and positions are whole numbers starting at 0; `10 / 2` (which is `5.0`) is accepted where a whole number is needed. Negative positions are an error, not "from the end".
- Maps keep insertion order. Keys are text, numbers or enum values; `2` and `2.0` are the same key. Reading a missing key is an error, so check with `has` first.
- A function the player defines may reuse a built-in's name; it then replaces that built-in for the program.

Challenges can ban built-ins (`bannedBuiltins`); using a banned one is reported before the program runs.

## 11. Program entry and I/O
There is no `input()` in v1. A challenge names a function, such as `func solve(a, b)`; the judge calls it and compares the **return value**. `print` output is always captured, and a challenge may compare stdout instead (`check: "stdout"`). 

**Multi-file programs** list their files in order and form one program with one set of top-level names (a name declared in two files is an error). Each file must be complete on its own: a block cannot start in one and end in another. Top-level code runs file by file, so it sees the variables of earlier files only; functions, classes and interfaces are visible from every file. Errors name the file they are in. The files of one program see each other without `import`, except modules (section 15).

**Tools.** `import name` brings in a tool the player saved: one function or one small class, named after it. It goes at the top level (`E_IMPORT_NOT_TOP_LEVEL` elsewhere) unless a module of the program has that name (section 15). The caller passes the saved sources in `CompileOptions.tools`; a name that is not there is `E_UNKNOWN_TOOL`, and a tool that uses a built-in the challenge bans is `E_TOOL_BANNED`. A tool is checked when it is saved: it compiles on its own, with at most 12 lines, complexity 5, 4 parameters and 5 methods (`ToolCheck` in `core/analysis`). In the size of a solution, an `import` line is not counted and each imported tool adds its price once.

## 12. Sandbox limits (defaults)
- 1,000,000 steps (every statement and call counts); exceeding it raises `E_STEP_LIMIT`.
- Call depth 256 (`E_RECURSION_DEPTH`). The interpreter runs on a thread with a 16 MB stack.
- Collections at most 100,000 items, text at most 100,000 characters, output at most 64 KB / 10,000 lines.
- 2 s timeout (5 s for multi-file and mutation runs), checked every 1,024 steps.
- No access to files, network, reflection or the host.

Limits live in `RunLimits`; a challenge may change them. The program runs on its own thread, so a runaway program can never freeze the caller: `Hax.execute` always returns, with the output printed so far, the steps used and (on failure) the error.

## 13. Errors reported to the player
Every error is `HaxError(code, span, args)`; the text comes from `core/i18n` in English and Spanish (a test fails if a code has no message in either language, or if the two languages use different placeholders). An optional `reason` argument selects a more specific wording of the same code (for example `E_UNDEFINED_VAR` with and without a "did you mean"). The authoritative list of codes is `ErrorCode` in `core/lang`. Examples:
- `E_UNDEFINED_VAR {name, suggestion}`: "I don't know `cuont`. Did you mean `count`?"
- `E_MISSING_END {opened_at}`: "This `if` on line 3 needs an `end`."
- `E_TYPE_MISMATCH {expected, got}`
- `E_STEP_LIMIT`: "Your program ran too long. Is there an infinite loop?"
- `E_INTERFACE_NOT_IMPLEMENTED {class, method}`

## 14. Generics
```
class Stack<T>
  private items: list<T> = []
  func add(x: T)
    push(self.items, x)
  end
end
func first<T>(xs: list<T>): T
  return xs[0]
end
let s: Stack<number> = Stack()
```
- Functions, methods, classes, records and interfaces can take type parameters. `extends` and `implements` can give them: `implements Source<number>`. A type parameter cannot repeat or take the name of a type.
- Types are never written at a call (`Stack<number>()` is not Hax). They come from the annotation on the variable, or are worked out from the arguments of a function, a record or an `init`. With neither, they are `any`.
- They are checked before running only, like other annotations (section 8). Inside the declaration, `T` is one unknown type: a number is not a `T`.
- There are no bounds such as `T implements Shape`.

## 15. Modules
```
# storage.hax
module storage
private let items = []
func save(item)
  push(items, item)
end

# main.hax
import storage
save("a")
```
- A file whose first line is `module name` is a module. What it declares at the top level is seen by that file and by files that `import name`. `private` before a `func`, `class`, `record`, `enum`, `interface` or `let` keeps it to the file.
- Files without the line share their names with every file, modules included, as in section 11.
- There is still one set of top-level names: two files cannot declare the same one, private or not. Imports are not passed on, and two modules may import each other.
- An `import` names a module of the program or, failing that, one of the player's tools. Test scripts written by the game need no `import`, but see no private names.

## 16. Tasks
```
func deposit(account, amount)
  let seen = account.balance
  pause()
  account.balance = seen + amount
end
let a = task deposit(account, 10)
let b = task deposit(account, 5)
await a
await b
```
- `task f(x)` works out `f` and `x` at once and gives back a task for the call, which has not started yet. `task` goes only before a call.
- One task runs at a time, and it is only left at `await` or `pause`. Tasks take their turns in the order they were made, so a program behaves the same on every run.
- `await t` lets the others have a turn, even when `t` is done, and then gives its result, or raises the error it ended with. Any function can use it. Tasks that wait for each other stop with `E_TASK_DEADLOCK`.
- `pause()` gives the others a turn. `pause(n)` waits for `n` ticks of made-up time, which only moves when every task is waiting.
- When the program's own code ends, the tasks left run to their end. An error nobody awaited stops the program then. A test block, and the function the judge calls, wait the same way.
- The step, output and time limits are shared by all tasks. At most 100 tasks may be unfinished (`E_TASK_LIMIT`), and calls are counted per task.
- The type of a task is `task` or `task<number>`, `type(t)` is `"task"` and it prints as `<task>`.
