# CodeHax

An original mobile game that teaches programming from the basics to expert level. The player learns a topic, writes code in the **Hax** language, and runs it against visible and hidden tests. Everything runs offline on the device.

- Plan: `docs/product/plan.md`
- Language spec: `docs/language/hax-spec.md`
- Challenge format: `content/challenge-schema.json`

## Layout
```
core/lang       Hax lexer, parser, resolver, interpreter, built-ins, sandbox (pure Kotlin/JVM)
core/analysis   code metrics and design-rule engine (pure Kotlin/JVM)
core/judge      test runners and star scoring (pure Kotlin/JVM)
core/content    challenge models and bundle loader (pure Kotlin/JVM)
core/i18n       en/es messages for errors and rules (pure Kotlin/JVM)
tools/content-compiler   validates and packs challenges
tools/hax-cli   `hax run file.hax` command-line runner
content/        challenge sources (JSON + .hax)
```
Android modules (`app`, `core/data`, `core/designsystem`, `core/editor`, `feature/*`) are added in Stage 4, once the Android SDK is available.

## Build (JVM modules)
```
./gradlew build
```

## Run a Hax program
```
./gradlew -q :tools:hax-cli:run --args="run path/to/program.hax"
./gradlew -q :tools:hax-cli:run --args="run path/to/program.hax --lang es --steps"
```
A program can span several files; list them in order: `--args="run shape.hax main.hax"`.

Run the `test` blocks of a file with `hax test`:
```
./gradlew -q :tools:hax-cli:run --args="test path/to/program.hax"
```
Errors are printed with a position and a caret, in English or Spanish (`--lang es`), and the exit code is 1.
