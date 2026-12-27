---
name: install-unlocked
description: Installs a CodeHax debug build with every chapter unlocked on the Android emulator, for testing. Use when the user asks for an unlocked version or build, to open or unlock all chapters or challenges on the emulator, or runs /install-unlocked.
argument-hint: "[emulator name]"
---

# Install the unlocked build

The unlocked build is for testing only and never goes into the repo. The script patches the one
line in `RelayMap.kt` that locks chapters, installs, and puts the file back.

Run it from the PowerShell tool (Git Bash has no `java`), with a 600000 ms timeout:

```powershell
& .\.claude\skills\install-unlocked\install.ps1              # running emulator, or starts one
& .\.claude\skills\install-unlocked\install.ps1 -Avd <name>  # which one to start
```

Pass `$ARGUMENTS` as `-Avd` if it names an emulator.

Afterwards run `git status --short` and check that `RelayMap.kt` is not listed as modified because
of this run. If the script was killed midway, the file can still hold the line marked
`TEMPORARY unlocked build`: change it back to `open = open && chapter.missing == 0`, keeping any
other edits in the file. Never commit that line.

Saved progress is kept. To go back to the normal build: `.\gradlew.bat :app:installDebug`.
