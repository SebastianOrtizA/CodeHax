package codehax.app

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import codehax.challenge.ChallengeEvent
import codehax.challenge.ChallengeViewModel
import codehax.challenge.ChallengeWorkspaceScreen
import codehax.challenge.ReviewEvent
import codehax.challenge.ReviewScreen
import codehax.challenge.ReviewViewModel
import codehax.challenge.SandboxEvent
import codehax.challenge.SandboxScreen
import codehax.challenge.SandboxViewModel
import codehax.codex.CodexScreen
import codehax.codex.CodexShelf
import codehax.codex.CodexViewModel
import codehax.content.Challenge
import codehax.content.ChallengeLoader
import codehax.content.Codex
import codehax.content.Curriculum
import codehax.content.Lesson
import codehax.content.Onward
import codehax.content.RelayMap
import codehax.content.Story
import codehax.data.ProgressStore
import codehax.data.RoomProgressStore
import codehax.data.SavedChallenge
import codehax.design.AppSettings
import codehax.design.CodeHaxTheme
import codehax.design.CodeSize
import codehax.design.CodeTemplates
import codehax.design.Cue
import codehax.design.DeviceFeedback
import codehax.design.HomeShell
import codehax.design.HomeTab
import codehax.design.LocalAppSettings
import codehax.design.LocalCodeTemplates
import codehax.design.LocalCues
import codehax.design.LocalStyle
import codehax.design.ThemeId
import codehax.design.WORDS
import codehax.design.chapterNameResource
import codehax.lang.SourceFile
import codehax.lesson.LeadsTo
import codehax.lesson.LessonEvent
import codehax.lesson.LessonScreen
import codehax.lesson.LessonViewModel
import codehax.map.MapEvent
import codehax.map.MapViewModel
import codehax.map.ProfileScreen
import codehax.map.RelayMapScreen
import codehax.story.LogEntry
import codehax.story.LogScreen
import codehax.story.StoryScreen
import codehax.toolkit.ToolkitEvent
import codehax.toolkit.ToolkitScreen
import codehax.toolkit.ToolkitViewModel
import kotlinx.coroutines.launch
import java.util.Locale

private const val THEME_KEY = "theme"
private const val CONTENT = "challenges"
private const val LESSONS = "lessons"
private const val SEEN_KEY = "lessons_seen"
private const val TEMPLATES_KEY = "code_templates"
private const val BLOCKS_KEY = "block_mode"
private const val CODE_SIZE_KEY = "code_size"
private const val SOUND_KEY = "sound"
private const val VIBRATION_KEY = "vibration"
private const val STORY = "story.json"
private const val CODEX = "codex.json"

/** From this width up the Codex leaves the code in sight beside it. */
private val BESIDE = 600.dp
private val PANEL = 420.dp
private const val TOLD_KEY = "story_seen"
private const val TOOLKIT_SEEN_KEY = "toolkit_seen"
private const val SETTINGS = "settings"
private const val PLACEMENT = "onboarding"
private const val ONBOARDED_KEY = "onboarded"
private const val SKIPPED_KEY = "acts_skipped"

/** The act the placement test lets the player out of. */
private const val TESTED_ACT = 1

/** Unset until the player picks one, and the phone's is used. */
private const val LANGUAGE_KEY = "language"

// The acts and chapters the player left otherwise than the map would show them.
private const val OPENED_KEY = "map_opened"
private const val CLOSED_KEY = "map_closed"

/** A challenge and the folder of the assets it came from. */
private class Bundled(
    val challenge: Challenge,
    val folder: String,
)

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) {
        val picked = base.getSharedPreferences(SETTINGS, MODE_PRIVATE).getString(LANGUAGE_KEY, null)
        if (picked == null) return super.attachBaseContext(base)
        val locale = Locale.forLanguageTag(picked)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration).apply { setLocale(locale) }
        super.attachBaseContext(base.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences(SETTINGS, MODE_PRIVATE)
        val skippedActs = {
            preferences.getStringSet(SKIPPED_KEY, null).orEmpty().mapTo(mutableSetOf()) { it.toInt() }
        }
        val tasks =
            assets
                .open("$PLACEMENT/index.txt")
                .bufferedReader()
                .use { it.readText() }
                .lines()
                .filter { it.isNotBlank() }
                .map { folder ->
                    fun asset(name: String) =
                        assets.open("$PLACEMENT/$folder/$name").bufferedReader().use { it.readText() }
                    PlacementTask(ChallengeLoader.parse(asset("challenge.json")), asset("starter.hax"))
                }.sortedBy { it.challenge.order }
        val bundled =
            read("index.txt")
                .lines()
                .filter { it.isNotBlank() }
                .map { Bundled(ChallengeLoader.parse(read("$it/challenge.json")), it) }
                .associateBy { it.challenge.id }
        val store = RoomProgressStore.get(this)
        val story = Story.parse(assets.open(STORY).bufferedReader().use { it.readText() })
        val reference = Codex.parse(assets.open(CODEX).bufferedReader().use { it.readText() })
        val chaptersWithLesson = assets.list(LESSONS).orEmpty().map { it.removeSuffix(".json") }

        setContent {
            var theme by remember {
                mutableStateOf(
                    ThemeId.entries.find { it.name == preferences.getString(THEME_KEY, null) } ?: ThemeId.TERMINAL,
                )
            }
            var templates by remember { mutableStateOf(preferences.getBoolean(TEMPLATES_KEY, true)) }
            val codeTemplates =
                CodeTemplates(templates) {
                    templates = it
                    preferences.edit().putBoolean(TEMPLATES_KEY, it).apply()
                }
            val changeLanguage = { code: String ->
                preferences.edit().putString(LANGUAGE_KEY, code).apply()
                recreate()
            }
            var codeSize by remember {
                mutableStateOf(
                    CodeSize.entries.find { it.name == preferences.getString(CODE_SIZE_KEY, null) } ?: CodeSize.NORMAL,
                )
            }
            var blocks by remember { mutableStateOf(preferences.getBoolean(BLOCKS_KEY, false)) }
            var sound by remember { mutableStateOf(preferences.getBoolean(SOUND_KEY, true)) }
            var vibration by remember { mutableStateOf(preferences.getBoolean(VIBRATION_KEY, true)) }
            val view = LocalView.current
            val device = remember(view) { DeviceFeedback(view) }
            DisposableEffect(device) { onDispose { device.release() } }
            // Reads the switches when a cue comes, so it stays the same object while they change.
            val cues =
                remember(device) {
                    { cue: Cue, voice: ThemeId ->
                        if (sound) device.sound(cue, voice)
                        if (vibration) device.vibrate(cue)
                    }
                }
            val appSettings =
                AppSettings(
                    codeSize,
                    setCodeSize = {
                        codeSize = it
                        preferences.edit().putString(CODE_SIZE_KEY, it.name).apply()
                    },
                    setLanguage = changeLanguage,
                    blocks = blocks,
                    setBlocks = {
                        blocks = it
                        preferences.edit().putBoolean(BLOCKS_KEY, it).apply()
                    },
                    sound = sound,
                    setSound = {
                        sound = it
                        preferences.edit().putBoolean(SOUND_KEY, it).apply()
                    },
                    vibration = vibration,
                    setVibration = {
                        vibration = it
                        preferences.edit().putBoolean(VIBRATION_KEY, it).apply()
                    },
                    silenced = { device.silenced },
                )
            CodeHaxTheme(theme) {
                val dark = LocalStyle.current.dark
                SideEffect {
                    val bars =
                        if (dark) {
                            SystemBarStyle.dark(
                                Color.TRANSPARENT,
                            )
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        }
                    enableEdgeToEdge(bars, bars)
                }
                val changeTheme = { picked: ThemeId ->
                    theme = picked
                    preferences.edit().putString(THEME_KEY, picked.name).apply()
                }
                // The challenge being played; the map when there is none.
                var playing by rememberSaveable { mutableStateOf<String?>(null) }
                val mapModel =
                    viewModel<MapViewModel>(
                        factory =
                            viewModelFactory {
                                initializer { MapViewModel(bundled.values.map { it.challenge }, store, skippedActs) }
                            },
                    )
                var seen by remember { mutableStateOf(preferences.getStringSet(SEEN_KEY, null).orEmpty().toSet()) }
                // The chapter whose lesson is being read, and the challenge it leads into.
                var reading by rememberSaveable { mutableStateOf<String?>(null) }
                var target by rememberSaveable { mutableStateOf<String?>(null) }
                // The last challenge looked at, which the map comes back to when it is a side mission.
                var last by rememberSaveable { mutableStateOf<String?>(null) }
                val read = { chapter: String, challenge: String ->
                    seen = seen + chapter
                    preferences.edit().putStringSet(SEEN_KEY, seen).apply()
                    target = challenge
                    reading = chapter
                }
                var folds by remember { mutableStateOf(savedFolds(preferences)) }
                val fold = { key: String, open: Boolean? ->
                    folds = if (open == null) folds - key else folds + (key to open)
                    preferences
                        .edit()
                        .putStringSet(OPENED_KEY, folds.filterValues { it }.keys)
                        .putStringSet(CLOSED_KEY, folds.filterValues { !it }.keys)
                        .apply()
                }
                // The first visit to a chapter goes through its lesson.
                val open = { id: String ->
                    val unread = chaptersWithLesson.toSet() - seen
                    val chapter =
                        mapModel.state.value.map
                            ?.lessonBefore(id, unread)
                    if (chapter != null) read(chapter, id) else playing = id
                }

                // The transmissions already played, the one playing now, and whether their log is open.
                var told by remember { mutableStateOf(preferences.getStringSet(TOLD_KEY, null).orEmpty().toSet()) }
                var telling by rememberSaveable { mutableStateOf<String?>(null) }
                var logOpen by rememberSaveable { mutableStateOf(false) }

                // Whether the toolkit is open, and the code a new tool starts from, if it was opened for that.
                var toolkit by rememberSaveable { mutableStateOf(false) }
                var toolCode by rememberSaveable { mutableStateOf<String?>(null) }
                var toolkitSeen by remember { mutableStateOf(preferences.getBoolean(TOOLKIT_SEEN_KEY, false)) }
                val openToolkit = { code: String? ->
                    toolCode = code
                    toolkit = true
                }
                var tab by rememberSaveable { mutableStateOf(HomeTab.MAP) }
                // Whether the Codex is open, and the lesson being read again from it.
                var codexOpen by rememberSaveable { mutableStateOf(false) }
                var codexLesson by rememberSaveable { mutableStateOf<String?>(null) }
                // The program of the sandbox that is open.
                var program by rememberSaveable { mutableStateOf<Long?>(null) }
                val scope = rememberCoroutineScope()
                // Plays what has just been earned, then goes where the player was heading.
                val tell = { then: () -> Unit ->
                    scope.launch {
                        val stars = store.loadProgress().mapValues { it.value.bestStars }
                        val map = RelayMap.of(bundled.values.map { it.challenge }, stars, skippedActs())
                        telling = story.pending(map, told)?.id
                        then()
                    }
                    Unit
                }
                var onboarded by remember { mutableStateOf(preferences.getBoolean(ONBOARDED_KEY, false)) }
                // Null until it is known whether somebody has played before.
                var newPlayer by rememberSaveable { mutableStateOf<Boolean?>(null) }
                val finishOnboarding = {
                    preferences.edit().putBoolean(ONBOARDED_KEY, true).apply()
                    onboarded = true
                }
                LaunchedEffect(Unit) {
                    if (onboarded || newPlayer != null) return@LaunchedEffect
                    // Whoever played before there was an onboarding goes straight to the map.
                    val played = told.isNotEmpty() || store.loadProgress().isNotEmpty()
                    newPlayer = !played
                    if (played) finishOnboarding()
                }
                // On the way in: the prologue, or what was earned just before the app was closed.
                LaunchedEffect(onboarded) {
                    if (onboarded && playing == null && reading == null && telling == null) tell {}
                }

                val codex: @Composable (Boolean, Modifier) -> Unit = { overCode, modifier ->
                    val state by mapModel.state.collectAsStateWithLifecycle()
                    state.map?.let { map ->
                        val again = codexLesson
                        if (again != null) {
                            Read(again, null, theme, changeTheme, {}) { codexLesson = null }
                        } else {
                            Reference(reference, shelf(map, chaptersWithLesson), overCode, modifier, { chapter ->
                                seen = seen + chapter
                                preferences.edit().putStringSet(SEEN_KEY, seen).apply()
                                codexLesson = chapter
                            }) { codexOpen = false }
                        }
                    }
                }

                CompositionLocalProvider(
                    LocalCodeTemplates provides codeTemplates,
                    LocalAppSettings provides appSettings,
                    LocalCues provides cues,
                ) {
                    val current = playing?.let { bundled[it] }
                    val lesson = reading
                    val transmission = telling?.let(story::find)
                    if (!onboarded) {
                        if (newPlayer != true) {
                            Box(Modifier.fillMaxSize().background(LocalStyle.current.colors.bg))
                        } else {
                            Onboarding(
                                tasks,
                                theme,
                                onLanguage = changeLanguage,
                                // Saved at once, or closing the app now would ask for the test again.
                                onPassed = {
                                    preferences
                                        .edit()
                                        .putStringSet(SKIPPED_KEY, setOf(TESTED_ACT.toString()))
                                        .putBoolean(ONBOARDED_KEY, true)
                                        .apply()
                                },
                                onDone = finishOnboarding,
                            )
                        }
                    } else if (transmission != null) {
                        StoryScreen(transmission, story.number(transmission.id), replay = logOpen) {
                            told = told + transmission.id
                            preferences.edit().putStringSet(TOLD_KEY, told).apply()
                            telling = null
                        }
                    } else if (logOpen) {
                        val state by mapModel.state.collectAsStateWithLifecycle()
                        val map = state.map ?: return@CompositionLocalProvider
                        val entries =
                            story.unlocked(map).map { LogEntry(it, story.number(it.id), new = it.id !in told) }
                        LogScreen(entries, story.next(map)?.id, { telling = it }) {
                            // Having seen the list is enough: what was never watched stops being news.
                            told = told + entries.map { it.transmission.id }
                            preferences.edit().putStringSet(TOLD_KEY, told).apply()
                            logOpen = false
                        }
                    } else if (toolkit) {
                        val state by mapModel.state.collectAsStateWithLifecycle()
                        val unlocked = state.map?.toolkitOpen == true
                        Tools(store, unlocked, toolCode, theme, changeTheme) {
                            toolkit = false
                            toolCode = null
                        }
                        if (unlocked && !toolkitSeen) {
                            SideEffect {
                                toolkitSeen = true
                                preferences.edit().putBoolean(TOOLKIT_SEEN_KEY, true).apply()
                            }
                        }
                    } else if (current != null) {
                        SideEffect { last = current.challenge.id }
                        val leave = {
                            codexOpen = false
                            codexLesson = null
                            tell { playing = null }
                        }
                        BackHandler(onBack = leave)
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            val beside = maxWidth >= BESIDE && codexLesson == null
                            // Under something that covers all of it, a screen reader must not reach the challenge.
                            val covered =
                                if (codexOpen && !beside) Modifier.clearAndSetSemantics {} else Modifier
                            Box(Modifier.fillMaxSize().then(covered)) {
                                // The next challenge takes the place of the solved one with nothing left over from it.
                                key(current.challenge.id) {
                                    val challenges = { bundled.values.map { it.challenge } }
                                    val map = { mapModel.state.value.map }
                                    Play(current, store, theme, changeTheme, leave, challenges, map, openToolkit, {
                                        codexOpen =
                                            true
                                    }) {
                                        val chapter = it.node.challenge.chapter
                                        tell {
                                            if (it.newChapter && chapter in chaptersWithLesson && chapter !in seen) {
                                                playing = null
                                                read(chapter, it.node.id)
                                            } else {
                                                playing = it.node.id
                                            }
                                        }
                                    }
                                }
                            }
                            if (codexOpen) {
                                codex(
                                    true,
                                    if (beside) {
                                        Modifier
                                            // The code is on the right, so it stays in sight.
                                            .align(Alignment.CenterStart)
                                            .width(PANEL)
                                            // What the phone keeps for itself at the far side is not this panel's concern.
                                            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                                            .border(1.dp, LocalStyle.current.colors.accent)
                                    } else {
                                        Modifier
                                    },
                                )
                            }
                        }
                    } else if (lesson != null) {
                        val leadsTo = target?.let { bundled[it]?.challenge } ?: return@CompositionLocalProvider
                        val state by mapModel.state.collectAsStateWithLifecycle()
                        val stars = state.map?.node(leadsTo.id)?.stars ?: 0
                        SideEffect { last = leadsTo.id }
                        Read(lesson, LeadsTo(leadsTo.title, stars), theme, changeTheme, {
                            reading = null
                            playing = leadsTo.id
                        }) { reading = null }
                    } else if (codexOpen) {
                        codex(false, Modifier)
                    } else {
                        val state by mapModel.state.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) { mapModel.onEvent(MapEvent.Shown) }
                        val map = state.map
                        val sandbox =
                            viewModel<SandboxViewModel>(
                                factory = viewModelFactory { initializer { SandboxViewModel(store, store) } },
                            )
                        val written by sandbox.state.collectAsStateWithLifecycle()
                        // A program left open is opened again, even after the system closed the app.
                        LaunchedEffect(Unit) {
                            val id = program
                            if (id != null && sandbox.state.value.id == null) sandbox.onEvent(SandboxEvent.Open(id))
                        }
                        SideEffect { written.id?.let { program = it } }
                        val write = { event: SandboxEvent ->
                            if (event == SandboxEvent.Close) program = null
                            sandbox.onEvent(event)
                        }
                        val unread = map?.let { story.unlocked(it).any { sent -> sent.id !in told } } == true
                        val toolkitNew = map?.toolkitOpen == true && !toolkitSeen
                        // Declared before the screens, so what they have open is closed first.
                        BackHandler(enabled = tab != HomeTab.MAP) { tab = HomeTab.MAP }
                        HomeShell(
                            tab,
                            onSelect = { tab = it },
                            news = unread || toolkitNew,
                            // The editor and the map's full-screen moments need all the room.
                            bar =
                                when (tab) {
                                    HomeTab.MAP -> state.moment == null
                                    HomeTab.SANDBOX -> written.editor == null
                                    HomeTab.PROFILE -> true
                                },
                        ) {
                            when (tab) {
                                HomeTab.MAP ->
                                    RelayMapScreen(
                                        state,
                                        mapModel::onEvent,
                                        open,
                                        theme,
                                        changeTheme,
                                        lessons = chaptersWithLesson.associateWith { it !in seen },
                                        onLesson = { id ->
                                            map?.let { it.chapters + it.side }?.find { it.id == id }?.let { chapter ->
                                                val node =
                                                    chapter.nodes.firstOrNull { !it.solved } ?: chapter.nodes.first()
                                                read(id, node.id)
                                            }
                                        },
                                        folds = folds,
                                        onFold = fold,
                                        from = last,
                                    )
                                HomeTab.SANDBOX -> {
                                    if (map != null) {
                                        // Also on the way back from the toolkit, where the tools may have changed.
                                        LaunchedEffect(Unit) {
                                            val chapter = map.next?.challenge?.chapter ?: Curriculum.chapters.last()
                                            sandbox.onEvent(SandboxEvent.Shown(chapter, map.toolkitOpen))
                                        }
                                    }
                                    SandboxScreen(written, write, theme, changeTheme, openToolkit)
                                }
                                HomeTab.PROFILE -> {
                                    val tools by produceState(0) { value = store.loadTools().size }
                                    ProfileScreen(
                                        map,
                                        transmissions = map?.let { story.unlocked(it).size } ?: 0,
                                        unread = unread,
                                        tools = tools,
                                        toolkitNew = toolkitNew,
                                        onStory = { logOpen = true },
                                        onToolkit = { openToolkit(null) },
                                        onCodex = { codexOpen = true },
                                        learned = map?.let { learned(reference, it) } ?: 0,
                                        words = WORDS.size + reference.builtins.size,
                                        theme = theme,
                                        onThemeChange = changeTheme,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Tools(
        store: ProgressStore,
        unlocked: Boolean,
        code: String?,
        theme: ThemeId,
        changeTheme: (ThemeId) -> Unit,
        onClose: () -> Unit,
    ) {
        val model =
            viewModel<ToolkitViewModel>(
                factory = viewModelFactory { initializer { ToolkitViewModel(store) } },
            )
        val state by model.state.collectAsStateWithLifecycle()
        // Once each time it is opened, so a rotation leaves the tool being written where it was.
        var shown by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!shown) model.onEvent(ToolkitEvent.Shown(unlocked, code))
            shown = true
        }
        // Opened on code from a challenge, leaving the tool goes back to that code.
        ToolkitScreen(state, model::onEvent, theme, changeTheme, onClose, direct = code != null)
    }

    @Composable
    private fun Reference(
        codex: Codex,
        shelf: CodexShelf,
        overCode: Boolean,
        modifier: Modifier,
        onLesson: (String) -> Unit,
        onClose: () -> Unit,
    ) {
        val model = viewModel<CodexViewModel>()
        val state by model.state.collectAsStateWithLifecycle()
        CodexScreen(state, codex, shelf, model::onEvent, onLesson, onClose, modifier, overCode)
    }

    @Composable
    private fun Read(
        chapter: String,
        leadsTo: LeadsTo?,
        theme: ThemeId,
        changeTheme: (ThemeId) -> Unit,
        onStart: () -> Unit,
        onClose: () -> Unit,
    ) {
        val model =
            viewModel<LessonViewModel>(
                key = "lesson-$chapter",
                factory =
                    viewModelFactory {
                        initializer {
                            LessonViewModel({
                                Lesson.parse(
                                    assets.open("$LESSONS/$chapter.json").bufferedReader().use { it.readText() },
                                )
                            })
                        }
                    },
            )
        val state by model.state.collectAsStateWithLifecycle()
        val title = chapterNameResource(chapter)?.let { stringResource(it) } ?: chapter
        // Whichever way the lesson is left, it starts from the beginning next time.
        val leave = { then: () -> Unit ->
            model.onEvent(LessonEvent.Closed)
            then()
        }
        LessonScreen(
            title,
            state,
            leadsTo,
            model::onEvent,
            { leave(onStart) },
            { leave(onClose) },
            theme,
            changeTheme,
        )
    }

    private fun shelf(
        map: RelayMap,
        lessons: List<String>,
    ) = CodexShelf(
        reached = reached(map),
        acts = map.chapters.filter { it.id in lessons }.groupBy({ it.act }, { it.id }),
        side = map.side.map { it.id }.filter { it in lessons },
    )

    /** The chapters and side tracks that are open to the player. */
    private fun reached(map: RelayMap): Set<String> =
        (map.chapters.filterNot { it.shut }.map { it.id } + map.side.filterNot { it.shut }.map { it.id }).toSet()

    private fun learned(
        codex: Codex,
        map: RelayMap,
    ): Int {
        val reached = reached(map)
        return WORDS.count { it.chapter in reached } + codex.builtins.count { it.chapter in reached }
    }

    private fun read(path: String) = assets.open("$CONTENT/$path").bufferedReader().use { it.readText() }

    @Composable
    private fun Play(
        bundled: Bundled,
        store: ProgressStore,
        theme: ThemeId,
        changeTheme: (ThemeId) -> Unit,
        onBack: () -> Unit,
        challenges: () -> List<Challenge>,
        /** The map as the player last saw it. */
        seenMap: () -> RelayMap?,
        onSaveTool: (String) -> Unit,
        onCodex: () -> Unit,
        onNext: (Onward.Play) -> Unit,
    ) {
        val challenge = bundled.challenge

        fun asset(name: String) = read("${bundled.folder}/$name")

        fun factory(saved: SavedChallenge) =
            viewModelFactory {
                initializer {
                    // Only there, and only needed, when the challenge generates tests or is about them.
                    val reference =
                        if (challenge.generator == null && challenge.mutants.isEmpty()) {
                            emptyList()
                        } else {
                            listOf(SourceFile("solution.hax", asset("solution.hax")))
                        }
                    ChallengeViewModel(
                        challenge,
                        challenge.files.map { SourceFile(it.name, asset(it.starter)) },
                        store,
                        saved,
                        reference = reference,
                        mutants = challenge.mutants.map { SourceFile(it.file, asset(it.file)) },
                    )
                }
                initializer { ReviewViewModel(challenge, store, saved) }
            }
        // A view model starts from what was saved, so it waits for that to be read.
        val saved by produceState<SavedChallenge?>(null, challenge.id) { value = store.load(challenge.id) }
        val factory = factory(saved ?: return)
        if (challenge.review != null) {
            val model = viewModel<ReviewViewModel>(key = challenge.id, factory = factory)
            val state by model.state.collectAsStateWithLifecycle()
            val onward = onward(challenge.id, state.solved, store, challenges, seenMap)
            val next = {
                // Coming back to this challenge must not bring the stars up again.
                model.onEvent(ReviewEvent.StarsClosed)
                if (onward is Onward.Play) onNext(onward)
            }
            ReviewScreen(state, model::onEvent, theme, changeTheme, onBack, onward, next, onCodex)
        } else {
            val model = viewModel<ChallengeViewModel>(key = challenge.id, factory = factory)
            val state by model.state.collectAsStateWithLifecycle()
            val onward = onward(challenge.id, state.stars != null, store, challenges, seenMap)
            // Also on the way back from the toolkit, where the tools may have changed.
            LaunchedEffect(Unit) { model.onEvent(ChallengeEvent.Shown) }
            ChallengeWorkspaceScreen(state, model::onEvent, theme, changeTheme, onBack, onward, {
                model.onEvent(ChallengeEvent.StarsClosed)
                if (onward is Onward.Play) onNext(onward)
            }, onSaveTool, onCodex = onCodex)
        }
    }

    /** Where the challenge [id] leads, from what has been saved; null until it is solved and that is read. */
    @Composable
    private fun onward(
        id: String,
        solved: Boolean,
        store: ProgressStore,
        challenges: () -> List<Challenge>,
        seenMap: () -> RelayMap?,
    ): Onward? {
        val onward by produceState<Onward?>(null, id, solved) {
            val seen = seenMap()
            value =
                if (!solved || seen == null) {
                    null
                } else {
                    val stars = store.loadProgress().mapValues { it.value.bestStars }
                    val skipped =
                        seen.chapters
                            .filter { it.skipped }
                            .mapTo(mutableSetOf()) { it.act }
                    RelayMap.of(challenges(), stars, skipped).onward(id, seen)
                }
        }
        return onward
    }

    private fun savedFolds(preferences: SharedPreferences): Map<String, Boolean> =
        preferences.getStringSet(OPENED_KEY, null).orEmpty().associateWith { true } +
            preferences.getStringSet(CLOSED_KEY, null).orEmpty().associateWith { false }
}
