# CodeHax: Product, UX and Technical Plan (revision 2: from basics to expert)

## Context
The user wants an original mobile game that teaches programming. It is inspired by the genre of the old Android app *Hacked*. The core loop is:
1. Learn a topic in a short interactive lesson.
2. Write code in the app to solve a challenge.
3. Run it against test cases. Some tests are **visible**; others are **hidden** so the player can't hardcode answers.

The game must be fully original (name, story, art, levels). `D:\Projects\CodeHax` is empty, so this is a new project.

Revision 2 adds a new request: the game must go **from the basics to expert-level programming as it is practised today**. That means objects, SOLID, testing, design patterns, functional style and architecture.

**Decisions made with the user:**
- Native Android first.
- A **custom language, Hax, that grows** to cover classes, interfaces, closures, exceptions and optional types.
- Code runs **offline, on the device**.
- **English and Spanish** from day 1.
- **The MVP includes the basics, objects and SOLID.** (Changed 2026-12-27: the first release includes all five acts.)

The plan comes from three planning agents (Product Owner, UX/UI, Software Engineer). It was then extended for the expert curriculum.

## Unified decisions
- **Language:** **Hax**. Blocks look like `if … then … end`. Keywords are in English; lessons, errors and hints are in both languages. Keywords stay English in the Spanish app too; there are no Spanish aliases (decided 2026-12-29).
- **Setting:** **"Overgrown Relay"**. A data relay has gone quiet in the year 2140, and glowing moss now covers it. Every challenge you solve sends power back to a node, and the node blooms. **Sprig** is a small drone that guides you.
- **Themes:** the player picks Hacker terminal (the default), Overgrown Relay or Clean studio. Themes change the look, not layout or wording. See `.claude/skills/ui-builder/references/design-direction.md`.
  - Later acts give the story more depth: you go from fixing single nodes to *redesigning* the relay's architecture.
- **Stars:**
  - ★1: all tests pass.
  - ★2: quality. Basic challenges measure efficiency (steps or a "par" token count); advanced challenges measure code metrics and design rules.
  - ★3: no hints used.
- **Run** checks only the visible tests. **Submit** checks the visible, hidden and generated tests.

## Curriculum: 5 acts, about 26 chapters
Each chapter has a lesson and 3–5 challenges. Challenge types are explained in the Judge section.

| Act | Chapters | Release |
|---|---|---|
| **I. Fundamentals** | Output and values · Variables and arithmetic · Conditionals · Loops · Strings · Lists · Functions · Nested loops and 2D · Maps and search · Recursion | **v1.0** |
| **II. Objects** | Errors and exceptions (`try/catch/throw`) · Functions as values (lambdas, closures, map/filter/reduce) · Classes and objects (fields, methods, `init`, `self`) · Encapsulation (private members, invariants) · Inheritance and `super` · Interfaces and polymorphism · Composition over inheritance · Optional types (`x: number`, `func f(s: Shape): text`) | **v1.0** |
| **III. Craft** | Clean code (naming, small functions, removing duplication) · Refactoring (extract function or class, replace conditional with polymorphism) · Unit testing and TDD (`test` blocks, `expect`) · **S**ingle Responsibility · **O**pen/Closed · **L**iskov Substitution · **I**nterface Segregation · **D**ependency Inversion and Dependency Injection · Final mission: refactor a "god class" into a SOLID design | **v1.0** |
| **IV. Patterns** | Creational: Factory, Builder, Singleton (and why to avoid it) · Structural: Adapter, Decorator, Composite, Facade · Behavioral: Strategy, Observer, Command, State, Template Method · Choosing the right pattern (when *not* to use one) | **v1.0** |
| **V. Expert** | Immutability and functional style (pure functions, records) · Generics · Data structures and Big-O (stack, queue, set, tree, graph, hash map) · Algorithms (sorting, BFS/DFS, dynamic programming basics) · Async and concurrency (simulated tasks, events, race conditions) · Architecture (layers, hexagonal, ports and adapters) · Domain modelling · Code review mission | **v1.0** |

### Sample advanced challenges
- **OCP "Shape Relay"**
  - Task: `totalArea(shapes)` must work for any shape.
  - The player defines `interface Shape` with an `area()` method, plus `Circle` and `Rect`.
  - **Extension test** (hidden): injects a new `Triangle implements Shape`. It must work without changes to the player's code.
  - **Rule:** no type-checking chains such as `if type(s) == …`.
- **SRP "Report Node"**
  - Starts from a 60-line `Report` class that loads, formats and saves data.
  - Task: split it up. All the existing tests must still pass.
  - **Rules:** each class has at most N methods, no method is longer than 15 lines, and formatting code does not touch storage.
- **LSP "Square Trap"**
  - The base class's **contract suite** runs against every subclass the player writes. A `Square` that breaks how `Rect.setWidth` behaves fails.
- **DIP "Alarm Sensor"**
  - `Alarm` must depend on an interface `Sensor` and receive it through `init`.
  - The hidden tests inject a **fake sensor**. Code that creates `HardwareSensor()` itself fails, because the rule is "no construction of concrete classes".
- **TDD "Bug Hunter"**
  - The player writes `test` blocks for `isLeapYear`.
  - Scored by **mutation testing**: the tests must pass on the reference implementation and fail on 5 hidden buggy versions ("mutants").
- **Review "Spot the smell"**
  - Read some code, then tap the lines that break a principle, or pick which principle is broken. Fast to play on a phone.

## Product (PO)
**Personas:**
- A teen who has never coded.
- An adult switching careers.
- A teacher or parent.
- **New:** a junior developer who knows the syntax and wants solid design skills (SOLID, testing, patterns). This persona is the main reason for the expert acts.

**Epics:**
1. **Onboarding:** pick a language; a 2-minute tutorial that can't be failed; an optional "skip Act I" placement test.
2. **Lessons:** 3–6 cards, under 5 minutes, with "Try it" snippets that run in place. Advanced lessons add before-and-after code comparisons and a class diagram.
3. **Challenge solving:** friendly errors, protection against infinite loops (a `while true` stops in under 2 s), and **multi-file challenges** in Acts II–V.
4. **Test feedback:**
   - Visible tests show their data.
   - A failed hidden test shows "Hidden test 3/5 failed" and a category, never the data.
   - **Design rule violations are shown openly**, for example "Rule: `Alarm` must not create `HardwareSensor`". They are requirements, not secrets.
   - A free nudge appears after 3 failed submits.
5. **Hints:** 3 tiers (concept, approach, code skeleton), never paid.
6. **Progression:**
   - A skill-tree map, with one act per region.
   - The next chapter opens when 70% of the current one is done.
   - Optional "boss" missions close each act: a larger refactor or design task.
7. **Scoring:** 3 stars. Replaying a challenge keeps the best score.
8. **Offline save:** autosave loses at most 5 s of work, and saves survive app updates.
9. **Sandbox:** multi-file free play.
10. **Settings:** switch EN/ES while the app runs, theme, font size, sound and haptics.
11. **Accessibility:** TalkBack, 200% text, WCAG AA, icon plus text for pass/fail (never color alone), and a reduce-motion option.

**Releases:**
- **First release (v1.0):** all five acts, each with a boss mission, plus the sandbox, a Codex reference, a step-through debugger, refactor helpers and block mode (Act I only). Spanish keyword aliases were dropped on 2026-12-29. There is no date: it ships when this is complete. (Updated 2026-12-27; Acts IV and V and these features were planned as v1.1 and v1.2.)
- **v2, after the first release:**
  - Cloud sync, daily challenges, leaderboards.
  - Challenges made by players.
  - A Python, Kotlin or TypeScript mode for the same challenges.
  - iOS and web through Kotlin Multiplatform.

**Monetization:**
- The whole curriculum is free.
- No ads during challenges and no energy timers.
- An optional one-time "Supporter" purchase for cosmetics.
- A classroom license later.

**KPIs:**
- Tutorial completion of 85% or more.
- Retention of at least 40% after 1 day, 20% after 7 days and 10% after 30 days.
- Median time per challenge under 6 minutes in Act I and under 15 in Act III.
- A "stuck" rate under 15%.
- How many players complete each act, which shows how far into the expert curriculum players actually get.

## UX/UI
**Visual tokens:**
- Backgrounds: base `#0E1412`, surface `#16201C`, editor `#0A0F0D`.
- Text: primary `#E6F2EC`, muted `#8FA39A`.
- Accents: moss `#7CF29A` for main actions, amber `#FFB347` for hints, violet `#B79CFF` for keywords.
- Results: pass is teal `#4FD1C5` with ✔, fail is rose `#FF6B8B` with ✘. These are safe for color-blind players.
- Fonts: JetBrains Mono for code, Space Grotesk for headings, Inter for body text.

**Screens:**
- First launch: Splash → Onboarding → Relay Map.
- The bottom navigation has three tabs: Map, Sandbox and Profile. Settings opens from a gear icon.
- From the map: Chapter sheet → Lesson → **Challenge Workspace** → Results.

**Challenge Workspace:**
- **Portrait:** tabs for Problem, Code, Tests and Output.
- **Landscape or tablet:** two panes, recommended for Acts II–V.
- **Run button states:** idle, running (shows Stop), solved, some failed, syntax error.
- **Errors:** a marker in the gutter, a squiggle under the code, and a banner with "Jump to line" and "What does this mean?".

**New for advanced acts:**
- **File drawer and file tabs.** Examples: `Shape.hax`, `Circle.hax`, `main.hax`. Starter files the player can't edit show a lock icon.
- **Outline view.** Lists classes, methods and fields. Tap an entry to jump to it.
- **Live class diagram.** A small diagram generated from the AST: boxes, plus arrows for "implements", "extends" and "uses". Players *see* their design change. Rule violations are highlighted, for example a red dependency arrow when the DIP is broken.
- **Tests tab groups:**
  - Examples (visible)
  - Hidden
  - Contract
  - Extension
  - Design rules (each rule shows ✔/✘ and a plain explanation)
  - Your tests (for TDD, with the count of mutants caught, e.g. "Mutants caught 4/5")
- **Review mode.** Read-only code. Tap lines to select them, then pick the principle from chips.
- **Refactor helpers**: long-press a selection to get "Extract function", "Rename" or "Extract class".

**Typing on a phone:**
- The phone's keyboard with autocorrect off, plus rows of code keys. A custom code keyboard was dropped on 2026-12-27.
- A symbol bar that changes with context.
- Keyword and template chips, including `class ▢ … end` and `interface ▢ … end`.
- Autocomplete that knows the members of a class (`self.` and `obj.`).
- Auto-indent and automatic `end`.
- Undo and redo up to 100 steps.
- Swipe on the space bar to move the cursor.
- Long-press a gutter line to drag it.

**Feedback:**
- The bloom animation lasts at most 1.2 s and can be skipped.
- Failures get a soft shake.
- Boss missions end with a cinematic in which a region of the relay is restored.

**i18n:** Spanish text runs about 30% longer, so layouts use no fixed widths. Plurals use ICU rules.

**Design-system components:** Button and Run button, Chip, CodeEditor, KeyboardBar, CodeKeyboard, TestCaseRow, TestGroup, RuleRow, ErrorBanner, StarMeter, ProgressNode, LessonCard, OutputConsole, FileDrawer, OutlineView, ClassDiagram, ReviewLineSelector, dialogs and bottom sheets.

## Engineering
**Stack:**
- Kotlin 2.x, Jetpack Compose with Material 3.
- MVI pattern: `StateFlow<UiState>` plus `onEvent`.
- Koin for dependency injection.
- Room for progress and solutions, DataStore for settings.
- kotlinx.serialization, Coroutines, and type-safe Navigation Compose.
- Gradle version catalog and convention plugins.
- minSdk 26, targetSdk 36.
- ktlint, detekt and Android Lint.

**Modules.** The language and judge modules are pure Kotlin/JVM, so they can be tested without an emulator and later moved to Kotlin Multiplatform.
```
app/
core/lang      (JVM)  lexer, parser, AST, resolver, type checker, interpreter, built-ins, limits
core/analysis  (JVM)  NEW: metrics (method length, method count, complexity, coupling) + design-rule engine
core/judge     (JVM)  runner, comparators, generators, script/contract/extension tests, mutation testing, stars
core/content   (JVM)  challenge models (multi-file), bundle loader
core/i18n      (JVM)  error and rule messages en/es
core/data      (Android) Room, DataStore, repositories, SyncEngine (does nothing in v1)
core/designsystem, core/editor (Android)  editor, file drawer, outline, class diagram
feature/home, lesson, challenge, review, progress, settings
tools/content-compiler (JVM CLI + Gradle task)
content/  source JSON + .hax files
```

### The Hax language
**Core (Act I):**
- Variables: `let x = 1` declares, `x = 2` reassigns. Comments start with `#`. Statements end at a newline.
- Types: number (an exact whole number or a decimal), text, bool, list, map, nil.
- Values are never converted to another type automatically.
- Control flow: `if/elif/else … end`, `while … do … end`, `for x in xs do … end`, `for i from 1 to n [step k] do … end`, `repeat n times … end`, `break`, `continue`.
- Functions: `func f(a, b) … end`, including recursion.
- Built-in functions for math, text and lists, as listed in revision 1.

**Act II additions** (each unlocked as its chapter is reached):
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

class Logger
  func log(msg: text) print(msg) end
end
class TimedLogger extends Logger
  func log(msg: text) super.log("[t] " + msg) end
end

let doubled = map([1, 2, 3], fn(x) -> x * 2)
try
  throw Error("bad input")
catch e
  print(e.message)
end
```
- **Classes:**
  - Single inheritance with `extends` and `super`.
  - A class can implement several interfaces with `implements A, B`.
  - Members can be `private`.
  - `init` is the constructor and `self` refers to the current object.
- **Functions as values:** lambdas are written `fn(x) -> expr` or `fn(x) … end`. They are closures and can be passed around like any other value.
- **Errors:** `try / catch / finally / throw`, with custom error classes via `class NotFound extends Error`.
- **Optional types:** types can be added with annotations such as `x: number`, `s: Shape` or `list<Shape>`.
  - A static **type checker** runs when annotations are present.
  - Act III and later need it so that interfaces and DIP are enforced.
  - Before Act II, annotations are optional.
- **Testing:** `test "name" … end` blocks with `expect(a).toBe(b)` and `expect(fn).toThrow()`. Introduced in Act III.
- **Later additions:**
  - Before the first release: `enum` and `record` (immutable).
  - Before the first release: generics (`class Stack<T>`), simulated async with `task`/`await` running on a deterministic scheduler, and `module`/`import` across files.

**Interpreter:**
- Lexer → parser with error recovery → sealed-class AST → Resolver → TypeChecker (gradual) → **tree-walking interpreter**.
- Classes are runtime objects with a field map and a method table (vtable).
- Interfaces are checked when the code is analysed, before it runs.

**Sandbox limits:**
- At most 1M steps, recursion depth of 256 on a thread with a 16 MB stack, collections of 100k items, and 64 KB of output.
- A 2 s timeout (5 s for multi-file and mutation runs), checked every 1024 steps.
- The code has no access to the host device.
- Every internal error becomes `HaxError.Internal`.

### Judge: challenge types
The challenge JSON is the revision 1 schema with these additions:
- `files[]` with `{name, starter, readonly}`.
- `type`: one of `io | api | refactor | tdd | review`.
- `contractSuites`, `extensionTests`, `rules[]`, `metrics`, `mutants[]`, and `review{answerLines, principle}`.

| Type | How it's judged |
|---|---|
| **io** (Act I) | `solve(...)` return value or stdout, compared with expected output. Includes generated tests worked out by the reference solution, which stops players hardcoding answers. |
| **api** | Hidden tests are **Hax scripts** that build the player's classes and call their methods (`let c = Circle(2); expect(c.area()).toBeNear(12.566)`). |
| **contract (LSP)** | The base type's contract suite runs against **every** subclass or implementation the player wrote. |
| **extension (OCP and DIP)** | Hidden tests **inject new code**, such as a new class or a fake dependency, and the player's code must work without being changed. |
| **rules (SRP, ISP, DIP, encapsulation, clean code)** | `core/analysis` checks the AST. Examples: `noTypeSwitch`, `noConcreteNew(in: Alarm, of: HardwareSensor)`, `mustImplement(Circle, Shape)`, `maxMethodLines: 15`, `maxMethodsPerClass: 7`, `maxCyclomatic: 5`, `noPublicFields`, `noUnusedInterfaceMethods` (for ISP), and `dependsOnlyOnAbstractions`. Rules are declared as data in the JSON and their messages are i18n keys. |
| **refactor** | Messy starter code, with all the original tests kept. To pass, every test must still pass **and** the rule and metric targets must be met. ★2 goes to beating the "par" metrics. |
| **tdd** | The player writes the tests. **Mutation testing** runs them: they must pass against the reference and fail against every hidden mutant. |
| **review** | The player picks lines and principles. This is a deterministic answer check, so no code runs. |

**Anti-cheating defenses, in layers:**
- Generated tests each run, for io challenges.
- Extension and contract tests that *add* new code, which a hardcoded answer can't predict.
- R8. Content is not encrypted, as this repository is public.
- Hidden test data never appears in the UI.
- `bannedBuiltins`, which blocks shortcut built-ins.

### Data
- **Room tables:**
  - `challenge_progress`: status, best stars, attempts, hints used, best metrics, updated time, dirty flag.
  - `solution`: one row per challenge **per file**, autosaved with a debounce, keeping the last N versions.
  - `run_history`.
- **DataStore:** locale, theme, font size, and sound and haptics settings.
- Stable challenge ids, so progress survives content updates.
- A `SyncEngine` interface as the hook for cloud sync later.

## Remaining work, in order
Updated 2026-12-27. Steps 1–6 are on `main`. Each step gets its own branch off `main`, and is tried on the emulator before the next one starts. New screens go through `/ui-builder`: an HTML mockup first, then Compose. All text is in English and Spanish.

1. **Side missions** (`side-missions`). Optional classic algorithms and data structures, in their own foldable section on the map.
   - Tracks, and the chapter each opens after: Series and Binary (Functions) · Codes and ciphers (Maps) · Sorting, Searching, Networks and Puzzles (Recursion) · Linked lists and Trees (Optional types). 36 challenges and 9 lessons.
   - First Series, Binary, Ciphers and Sorting, to try on the emulator; then the other five.
   - They never count towards the 70%, an act or "Relay restored". Their stars add to the total. "Next" stays in the track, then goes to the map.
   - ★2 uses a step limit with a large hidden input, so the faster algorithm earns it. `bannedBuiltins` blocks shortcuts.
2. **Reusable tools** (`toolkit`). The player saves one function or small class and uses it with `import`.
   - Opens after Functions. Checked on save: at most 12 lines, complexity 5, 4 parameters, 5 methods; compiles alone; unique name.
   - A tool built before a challenge was first opened costs a flat 5 pieces; one built or changed after counts in full. Not available in `tdd` and `review` challenges.
   - Needs `import` in `core/lang`, a Room migration that keeps progress, and a `feature/toolkit` module.
   - Built on `toolkit` and tried on the emulator. A tool can also be saved from a function in the challenge's code, and deleted even if challenges use it (their stars stay).
3. **Onboarding** (`onboarding`): pick English or Spanish, then a short tutorial that can't be failed. Placement test to skip Act I.
   - The test is three small programs in `content/onboarding/`. Passing opens Act II; Act I stays playable with no stars.
   - Offered only on first launch. Players with saved progress never see it.
4. **Settings** (`settings`): switch language while the app runs, theme and code size, in the panel the gear opens. The language screen says it can be changed there.
   - Code size changes only code; the rest of the text follows the phone.
   - Sound and haptics switches come with step 6, when there is something for them to control.
   - Built on `settings` and tried on the emulator.
5. **Boss missions** to close Acts I and II. Done: one optional challenge per act ("The night watch", "The switchboard"), opening with the next act; solving it shows "Region restored". Mockup: `docs/design/mockups/boss-missions.html`.
6. **Feel and accessibility:** sound, haptics, a TalkBack and large-text pass.
   - Sound and vibration built on `feel`, with a switch for each in Settings; the sounds are generated, one voice per theme. Mockup: `docs/design/mockups/sound-and-vibration.html`. The TalkBack and large-text pass is done too.
7. **Release hardening** (`release-hardening`): R8, editor benchmark. Done; the closed beta moved to step 20.
   - R8 and resource shrinking are on for release builds, and CI builds one.
   - Challenge content is not encrypted: this repository is public, so its solutions and hidden tests can be read there anyway.
   - `:benchmark` times typing and scrolling in the editor: `.\gradlew.bat :benchmark:connectedBenchmarkAndroidTest`. On a Xiaomi 15, typing and scrolling keep up at 60 lines, the length of the longest program in the game; typing runs slightly late at 150 and badly at 500. The editor stays as it is for v1. A low-end phone has not been tried.

**Planned for the MVP and not built yet**

8. **Multi-file challenges** (`multi-file`): file tabs and drawer, locked starter files, and two panes in landscape and on tablets. Built on `multi-file` and tried on the emulator, with three Act III challenges split into files (Shape Relay, Alarm Sensor, Swap the store). Mockup: `docs/design/mockups/multi-file.html`.
9. **Editor help** (`editor-help`): autocomplete for members, "Jump to line" and "What does this mean?" on errors, and the free nudge after 3 failed submits on code challenges. The key bar stays for v1; no full code keyboard (decided 2026-12-27).
   - Built on `editor-help`. Suggestions take the place of the word keys; the nudge is the first hint, free. Mockup: `docs/design/mockups/editor-help.html`.
10. **See the design** (`class-diagram`): the outline view and the live class diagram, in the workspace and in lessons.
   - Built on `class-diagram` and tried on the emulator. A Design button by the file names on phones, a tab on wide screens; four design rules are marked on the diagram as you type. Mockup: `docs/design/mockups/class-diagram.html`.
11. **Sandbox and Profile** (`sandbox`): multi-file free play and the bottom navigation (Map, Sandbox, Profile). Programs here can be longer than any challenge, so run the editor benchmark again.
   - Built on `sandbox` and tried on the emulator. The player keeps several named programs, `main.hax` runs last, and the story and Toolkit moved from the map to Profile. Mockup: `docs/design/mockups/sandbox-profile.html`. The editor benchmark has not been run again yet; it needs a phone.

**Act IV and its tools**

12. **Records and enums** (`records`): `enum` and `record` in the language, spec and error messages.
   - Built on `records`. `record` and `enum` are contextual words, so a method called `record` still works. Records show in the class diagram, and are left out of the `noPublicFields` and `noConstructionInClasses` rules. The key bar gets the two words with Act IV's lessons.
13. **Act IV: Patterns** (`act4`): lessons, challenges and a boss mission.
   - Built on `act4`: eight chapters (Factories and builders, Singleton, Adapter and Facade, Decorator and Composite, Strategy and Template Method, Observer, Command and State, Choosing a pattern), 31 challenges and the boss mission "The switching yard". Reviews gained a YAGNI answer and the rules a `maxTypes` limit.
14. **Codex** (`codex`): the in-game reference.
   - Built on `codex` and tried on the emulator: words and built-in functions, principles and patterns, lessons and error explanations, with one search over all four. It opens from Profile and from a book button in a challenge; sideways it sits over the task and leaves the code in sight. New texts are in `content/codex.json`. Mockup: `docs/design/mockups/codex.html`.
15. **Step-through debugger** (`debugger`).
    - Built on `debugger` and tried on the emulator: each visible example can be run line by line, forwards and back, with variables, calls, output, stop marks and a sentence for what just happened; the Sandbox has a button of its own. It records 2000 steps and costs no star. Not offered in `tdd` and `review` challenges. Mockup: `docs/design/mockups/debugger.html`.
16. **Refactor helpers** (`refactor-helpers`): extract function, rename, extract class.
    - Built on `refactor-helpers` and tried on the emulator: tap a name to rename it everywhere it is meant, tap line numbers to extract a function (a private method when the lines use `self`), and select a class line to extract a class that keeps passing the calls on. The change is shown before it is made, can be undone, costs no star and works in challenges too; names the tests use stay. Mockup: `docs/design/mockups/refactor-helpers.html`.
17. **Easier entry** (`easy-entry`): block mode for Act I. Blocks are added by tapping, and a Blocks / Text switch in every Act I challenge shows the same program either way (decided 2026-12-29).
    - Built on `easy-entry` and tried on the emulator. The blocks are drawn from the code itself, so undo, saving and running are the same in both views. Mockup: `docs/design/mockups/block-mode.html`.

**Act V**

18. **Language for Act V** (`lang-v5`): generics, `module`/`import` across files, and `task`/`await` on a deterministic scheduler. Tasks switch only at `await` and `pause`, and a file becomes a module with a `module name` first line (decided 2026-12-29).
    - Built on `lang-v5`, tested on the desktop and on the emulator. The key bar, the Codex entry for `pause` and highlighting of the new words come with Act V's lessons.
19. **Act V: Expert** (`act5`): lessons, challenges and the code review mission.
    - Built on `act5`: eight chapters (Immutability, Generics, Data structures, Algorithms, Concurrency, Architecture, Domain modelling, Code review), 32 challenges and the boss mission "The fast lane". The code review mission is the last chapter of the main path. `task`, `await`, `module`, `import` and `pause` are in the key bar, the Codex and the highlighting.

**Release**

20. **First release** (`release`):
    - Spanish reviewed by a native speaker; Acts III–V checked by a senior developer.
    - Playtests with each persona, and a try on a low-end phone.
    - Upload key, privacy policy (name, email, date, public address), store graphics and screenshots, and the listing updated for five acts.
    - `versionName` 1.0, then a closed beta on Play and the release. The app has no analytics, so ask testers how far they got.

Then v2.

## Implementation stages
Rough total to the MVP beta is **about 30 weeks for one developer**. Each stage ends with something that runs.

**Stage 0: Foundations (about 1 week)**
- Write the Hax spec v1 (core, plus objects, plus tests), covering `docs/language/hax-spec.md`.
- Write the challenge schema v1, covering all the challenge types.
- Set up the Gradle multi-module skeleton, linters, and GitHub Actions CI.
- *Done when:* the CI build passes.

**Stage 1: Hax core (about 3 weeks)**
- Lexer, parser, AST, resolver, and interpreter for the Act I features.
- Built-in functions, run limits, error catalogs in en/es.
- Golden tests (`golden/*.hax` paired with `.out`/`.err`), property tests (no host exceptions), and limit tests.
- A command-line tool: `hax run file.hax`.
- *Done when:* the golden and limit tests pass, and `while true do end` stops in under 2 s.

**Stage 2: Hax objects and types (about 4 weeks)**
- Lambdas and closures, exceptions.
- Classes, `private`, inheritance and `super`, interfaces.
- Multi-file programs.
- The gradual type checker, and `test`/`expect` blocks.
- *Done when:* there are golden tests for every Act II and III feature, and a sample SOLID program (Shapes, Alarm with DI) runs and type-checks.

**Stage 3: Judge, analysis and content pipeline (about 4 weeks)**
- `core/judge`: io, api, contract, extension, tdd (mutation), and review judges, plus star scoring.
- `core/analysis`: metrics and the rule engine.
- `tools/content-compiler`, which checks every challenge:
  - the schema is valid;
  - the reference solution passes everything;
  - the starter code fails, and a fake hardcoded solution fails;
  - for refactor challenges, the starter breaks at least one rule;
  - every reference test suite kills all of its mutants;
  - every en/es key exists.
- 8 sample challenges, at least one per type.
- *Done when:* the content compiler fails CI when a challenge is bad.

**Stage 4: Playable vertical slice (about 4 weeks)**
- The design system.
- The editor: highlighting, gutter, squiggles, auto `end`, symbol bar and chips, undo and redo.
- The file drawer and outline view.
- The challenge workspace: tabs or panes, Run and Submit, grouped test results, rule rows, Results screen.
- The review mode screen.
- *Done when:* on a real device you can solve one io challenge, one OCP extension challenge, and one review challenge.
- Fallback if the editor is too slow: the Sora Editor view.

**Stage 5: Game shell and progression (about 3 weeks)**
- Room and DataStore with autosave.
- The Relay Map with acts as regions and unlock rules.
- Lessons with "Try it" snippets and the class diagram component.
- Hints and nudges.
- Settings with switching EN/ES while the app runs.
- Onboarding, tutorial, and the placement test.
- *Done when:* the full loop works and progress survives the app being killed.

**Stage 6: MVP content and polish (about 10–11 weeks, split by act)**
- Act I: about 30 challenges and 10 lessons.
- Act II: about 28 challenges and 8 lessons.
- Act III: about 30 challenges, 9 lessons, and boss missions.
- All in en/es, reviewed by a native Spanish speaker and by a senior developer (to check the SOLID content is correct).
- Animations, haptics, sound, and the custom keyboard.
- An accessibility pass.
- Roborazzi screenshot tests, a Macrobenchmark of the editor, and R8 turned on.
- Playtests with each persona, especially the junior developer for Act III.
- *Done when:* a closed beta is on the Play internal track, crash-free sessions are above 99.5%, and the funnel for each act is measured.

The stages and the estimate above cover Acts I–III only. What is left for the first release is listed in "Remaining work".

**Stage 7: After launch**
- v2: sync, daily challenges, leaderboards, player-made challenges, a mode in a real language, iOS and web.

## Critical files (all new)
- Docs: `docs/language/hax-spec.md`, `docs/product/requirements.md`, `docs/product/curriculum.md`.
- Content: `content/challenge-schema.json`, and `content/challenges/act3_solid/ocp_shape_relay/{challenge.json,*.hax}`.
- Language (`core/lang/src/main/kotlin/codehax/lang/`): `Lexer`, `Parser`, `Ast`, `Resolver`, `TypeChecker`, `Interpreter`, `Builtins`, `RunLimits`, `runtime/HaxObject.kt`.
- Analysis (`core/analysis/src/main/kotlin/codehax/analysis/`): `Metrics.kt`, `RuleEngine.kt`, `rules/*.kt`.
- Judge (`core/judge/src/main/kotlin/codehax/judge/`): `Judge.kt`, `IoJudge`, `ScriptTestJudge`, `MutationJudge`, `ReviewJudge`, `StarScorer`.
- Content compiler: `tools/content-compiler/src/main/kotlin/codehax/tools/ContentCompiler.kt`.
- Editor and UI:
  - `core/editor/.../{CodeEditor,SyntaxHighlighter,KeyboardBar,FileDrawer,OutlineView}.kt`
  - `core/designsystem/.../ClassDiagram.kt`
  - `feature/challenge/.../ChallengeWorkspaceScreen.kt`
- Resources: `app/src/main/res/values{,-es}/strings.xml`.

## Verification
- `./gradlew test` runs the language golden, property and limit tests, the type checker tests, the analysis rule tests (for each rule, one snippet that breaks it and one that passes), and the judge tests. All run on the JVM in seconds.
- `./gradlew validateContent` checks every challenge:
  - The reference solution passes.
  - The starter and the fake hardcoded solutions fail.
  - Refactor starters break their rules.
  - The reference test suites catch every mutant.
  - No i18n keys are missing.
- Instrumented and Gradle Managed Device tests: type → Run → Submit → stars, for each challenge type.
- Screenshot tests in en/es and both themes.
- Manual checks on a phone:
  - Solve the OCP challenge, and confirm the hidden Triangle extension test runs.
  - Confirm a DIP violation shows a rule row and a red diagram arrow.
  - Confirm an infinite loop leaves the UI responsive.
  - Switch language while the app runs.
  - Kill the app and confirm drafts of a multi-file challenge are still there.
  - Use TalkBack to play a review challenge.
