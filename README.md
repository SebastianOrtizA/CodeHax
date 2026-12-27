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
core/content    challenge models and loader (pure Kotlin/JVM)
core/i18n       en/es messages for errors and rules (pure Kotlin/JVM)
tools/content-compiler   validates challenges and lessons, and will pack them
tools/hax-cli   `hax run file.hax` command-line runner
content/        challenge and lesson sources (JSON + .hax), and the story
app             Android app: the Relay Map, then the lesson or challenge picked on it
core/designsystem   themes, fonts and colours generated from design/tokens/tokens.json
core/data       saved drafts, stars, hints and misses (Room)
core/editor     the code editor
feature/challenge   the challenge workspace screen
feature/map         the Relay Map and its unlock animations
feature/story       the story told between chapters, and the log of it
feature/onboarding  the first launch: language, tutorial and the placement test around it
feature/lesson      the short cards before a chapter's challenges, with code to try
```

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

## Android app
Needs the Android SDK; put its path in `local.properties` (`sdk.dir=...`).
```
./gradlew :app:assembleDebug
./gradlew verifyRoborazziDebug     # compare screens with the saved screenshots
./gradlew recordRoborazziDebug     # save new screenshots after a deliberate change
```
Screen design starts as a mockup in `docs/design/mockups/`. In Claude Code, `/ui-builder <what you want>` runs that workflow.

## Release build
Google Play takes an app bundle signed with your upload key. Create the key once, outside this folder, and keep a copy of it and its password somewhere safe:
```
keytool -genkeypair -v -keystore C:/keys/codehax-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```
Then create `keystore.properties` next to this file. Git ignores it.
```
storeFile=C:/keys/codehax-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```
`./gradlew :app:bundleRelease` writes `app/build/outputs/bundle/release/app-release.aab`. Raise `versionCode` in `app/build.gradle.kts` before each upload.
