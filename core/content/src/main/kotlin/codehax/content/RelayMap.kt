package codehax.content

/** An optional track of challenges beside the main path, which opens once the chapter [after] is passed. */
data class SideTrack(
    val id: String,
    val after: String,
)

/**
 * The optional mission that closes an act. It opens once every chapter of that act is passed.
 *
 * @property after the last chapter of its act
 */
data class Boss(
    val id: String,
    val after: String,
)

/** The chapters in the order they are played. A chapter with no challenge yet is left off the map. */
object Curriculum {
    /** The side missions, in the order the map lists them. */
    val side: List<SideTrack> =
        listOf(
            SideTrack("series", "functions"),
            SideTrack("binary", "functions"),
            SideTrack("ciphers", "maps"),
            SideTrack("sorting", "recursion"),
            SideTrack("searching", "recursion"),
            SideTrack("networks", "recursion"),
            SideTrack("puzzles", "recursion"),
            SideTrack("linked", "optionals"),
            SideTrack("trees", "optionals"),
        )

    fun sideTrack(id: String): SideTrack? = side.firstOrNull { it.id == id }

    /** The last chapter of Act III: one mission, shown as a boss mission that cannot be skipped. */
    const val FINALE = "boss"

    /** The boss missions that can be skipped. Act III ends in [FINALE], on the main path, instead. */
    val bosses: List<Boss> =
        listOf(
            Boss("boss_basics", "recursion"),
            Boss("boss_objects", "optionals"),
            Boss("boss_patterns", "choosing"),
            Boss("boss_expert", "code_review"),
        )

    fun boss(id: String): Boss? = bosses.firstOrNull { it.id == id }

    /** How far along the main path [chapter] is met; side tracks and bosses count as the chapter they follow. */
    fun position(chapter: String): Int = chapters.indexOf(sideTrack(chapter)?.after ?: boss(chapter)?.after ?: chapter)

    val chapters: List<String> =
        listOf(
            // Act I
            "output",
            "variables",
            "conditionals",
            "loops",
            "strings",
            "lists",
            "functions",
            "grids",
            "maps",
            "recursion",
            // Act II
            "errors",
            "functional",
            "classes",
            "encapsulation",
            "inheritance",
            "interfaces",
            "composition",
            "optionals",
            // Act III
            "clean_code",
            "refactoring",
            "testing",
            "single_responsibility",
            "open_closed",
            "liskov",
            "interface_segregation",
            "dependency_inversion",
            FINALE,
            // Act IV
            "factories",
            "singleton",
            "adapter_facade",
            "decorator_composite",
            "strategy_template",
            "observer",
            "command_state",
            "choosing",
            // Act V
            "immutability",
            "generics",
            "structures",
            "algorithms",
            "concurrency",
            "architecture",
            "domain",
            "code_review",
        )
}

/** The part of a chapter that has to be solved before the next one opens. */
private const val PERCENT_TO_PASS = 70

/** @property number the place of the challenge on the main path, or in its side track, from 1 */
data class MapNode(
    val challenge: Challenge,
    val number: Int,
    val stars: Int,
    val open: Boolean,
) {
    val id: String get() = challenge.id
    val solved: Boolean get() = stars > 0
}

data class MapChapter(
    val id: String,
    val act: Int,
    val open: Boolean,
    val nodes: List<MapNode>,
    /** The player passed the placement test, so nothing here holds anything back. */
    val skipped: Boolean = false,
) {
    val solved: Int get() = nodes.count { it.solved }

    /** Nothing in it can be played, so the map shows it as one row. */
    val shut: Boolean get() = nodes.none { it.open }

    /** How many challenges are still to be solved before the next chapter opens. */
    val missing: Int get() = if (skipped) 0 else maxOf(0, (nodes.size * PERCENT_TO_PASS + 99) / 100 - solved)
}

/** Where a solved challenge leads. */
sealed interface Onward {
    /** @property newChapter nothing in its chapter has been solved yet */
    data class Play(
        val node: MapNode,
        val newChapter: Boolean,
    ) : Onward

    /** An act or the whole map has just been finished, which the map shows. */
    data object Celebrate : Onward

    /** A boss mission has just been solved, and the map shows its region restored. */
    data object Region : Onward

    /** Nothing is left to play. */
    data object Map : Onward
}

/** What happened on the map while the player was away from it. */
data class MapChanges(
    /** Challenges solved for the first time. */
    val solved: List<String> = emptyList(),
    /** Challenges that were locked and no longer are. */
    val unlocked: List<String> = emptyList(),
    /** The act just left behind, when the next one opened. */
    val clearedAct: Int? = null,
    /** The last challenge has just been solved. */
    val restored: Boolean = false,
    /** The act whose boss mission has just been solved. */
    val restoredRegion: Int? = null,
)

/**
 * @property chapters the main path
 * @property side the side missions, which never count towards opening a chapter or finishing the map
 * @property bosses the boss missions, which count for stars and nothing else
 */
data class RelayMap(
    val chapters: List<MapChapter>,
    val side: List<MapChapter> = emptyList(),
    val bosses: List<MapChapter> = emptyList(),
) {
    /** The challenges of the main path. */
    val nodes: List<MapNode> = chapters.flatMap { it.nodes }

    val sideNodes: List<MapNode> = side.flatMap { it.nodes }

    val bossNodes: List<MapNode> = bosses.flatMap { it.nodes }

    /** Every challenge on the map, optional ones included. */
    private val all: List<MapNode> get() = nodes + sideNodes + bossNodes

    /** Side and boss missions add to the stars won. */
    val stars: Int get() = all.sumOf { it.stars }

    val maxStars: Int get() = all.size * 3

    val complete: Boolean get() = nodes.all { it.solved }

    /** Making tools opens once the functions chapter is passed. */
    val toolkitOpen: Boolean get() = chapters.any { it.id == "functions" && it.open && it.missing == 0 }

    /**
     * The first challenge that can be played and is not solved yet, leaving what was skipped for when
     * nothing else is left.
     */
    val next: MapNode?
        get() {
            val playable = { node: MapNode -> node.open && !node.solved }
            return chapters.filterNot { it.skipped }.flatMap { it.nodes }.firstOrNull(playable)
                ?: nodes.firstOrNull(playable)
        }

    fun boss(act: Int): MapChapter? = bosses.firstOrNull { it.act == act }

    fun node(id: String): MapNode? = all.firstOrNull { it.id == id }

    /** The chapter or side track that holds the challenge [id]. */
    fun chapterOf(id: String): MapChapter? =
        (chapters + side + bosses).firstOrNull { chapter -> chapter.nodes.any { it.id == id } }

    /** The main chapter that has to be passed for [track] to open. */
    fun chapterBefore(track: MapChapter): MapChapter? {
        val after = Curriculum.sideTrack(track.id)?.after
        return chapters.firstOrNull { it.id == after }
    }

    /**
     * The chapters that were shut until the nodes [unlocked] opened, so their own padlock has yet to
     * be seen opening.
     */
    fun opening(unlocked: List<String>): Set<String> =
        (chapters + side + bosses)
            .filter { chapter -> !chapter.shut && chapter.nodes.all { !it.open || it.id in unlocked } }
            .mapTo(mutableSetOf()) { it.id }

    /**
     * The chapter whose lesson comes before the challenge [id]: one with a lesson that has not been
     * read, and nothing solved yet. Null to go straight to the challenge.
     *
     * @param unread the chapters with a lesson the player has not opened
     */
    fun lessonBefore(
        id: String,
        unread: Set<String>,
    ): String? =
        chapterOf(id)
            ?.takeIf { it.solved == 0 && it.id in unread }
            ?.id

    /**
     * Why a locked chapter is locked: the last open chapter, which needs more solved, and the chapter
     * that opens after it. Null when everything is open.
     */
    fun blocker(): Pair<MapChapter, MapChapter>? {
        val first = chapters.indexOfFirst { !it.open }
        return if (first < 1) null else chapters[first - 1] to chapters[first]
    }

    /**
     * Where to go once [id] is solved: the next challenge that can be played and is not solved, after
     * this one or else before it. A side mission leads on within its track, then back to the map.
     *
     * @param seen the map as the player last saw it
     */
    fun onward(
        id: String,
        seen: RelayMap,
    ): Onward {
        val changes = changesSince(seen)
        if (changes.restoredRegion != null) return Onward.Region
        if (changes.clearedAct != null || changes.restored) return Onward.Celebrate
        val path = (side + bosses).firstOrNull { track -> track.nodes.any { it.id == id } }?.nodes ?: nodes
        val at = path.indexOfFirst { it.id == id }
        val next =
            (path.drop(at + 1) + path.take(maxOf(at, 0))).firstOrNull { it.open && !it.solved }
                ?: return Onward.Map
        val chapter = (chapters + side + bosses).first { next in it.nodes }
        return Onward.Play(next, newChapter = chapter.solved == 0)
    }

    fun changesSince(before: RelayMap): MapChanges {
        val solved = all.filter { it.solved && before.node(it.id)?.solved == false }
        val unlocked = all.filter { it.open && before.node(it.id)?.open == false }
        // Only the main path leaves an act behind.
        val left = solved.filter { it in nodes }.maxOfOrNull { it.challenge.act }
        val reached = unlocked.filter { it in nodes }.maxOfOrNull { it.challenge.act }
        val restored = complete && !before.complete
        return MapChanges(
            solved = solved.map { it.id },
            unlocked = unlocked.map { it.id },
            clearedAct = left?.takeIf { !restored && reached != null && reached > it },
            restored = restored,
            restoredRegion = bosses.firstOrNull { boss -> boss.nodes.any { it in solved } }?.act,
        )
    }

    companion object {
        /**
         * @param bestStars by challenge id; missing or 0 means not solved
         * @param skippedActs the acts the player tested out of
         */
        fun of(
            challenges: List<Challenge>,
            bestStars: Map<String, Int>,
            skippedActs: Set<Int> = emptySet(),
        ): RelayMap {
            val (optional, path) = challenges.partition { Curriculum.sideTrack(it.chapter) != null }
            val (missions, main) = path.partition { Curriculum.boss(it.chapter) != null }
            val byChapter =
                main
                    .sortedWith(compareBy({ Curriculum.chapters.indexOf(it.chapter) }, { it.order }))
                    .groupBy { it.chapter }
            var open = true
            var number = 0
            val chapters =
                byChapter.map { (id, inChapter) ->
                    val nodes =
                        inChapter.map {
                            val stars = bestStars[it.id] ?: 0
                            // What was solved once stays playable, whatever the chapters before it say.
                            MapNode(it, ++number, stars, open || stars > 0)
                        }
                    val act = inChapter.first().act
                    val chapter = MapChapter(id, act, open, nodes, skipped = act in skippedActs)
                    open = open && chapter.missing == 0
                    chapter
                }
            val byTrack = optional.sortedBy { it.order }.groupBy { it.chapter }
            val side =
                Curriculum.side.mapNotNull { track ->
                    val inTrack = byTrack[track.id] ?: return@mapNotNull null
                    val passed = chapters.any { it.id == track.after && it.open && it.missing == 0 }
                    val nodes =
                        inTrack.mapIndexed { i, challenge ->
                            val stars = bestStars[challenge.id] ?: 0
                            MapNode(challenge, i + 1, stars, passed || stars > 0)
                        }
                    MapChapter(track.id, inTrack.first().act, passed, nodes)
                }
            val bosses =
                missions.sortedBy { it.act }.map { challenge ->
                    val act = chapters.filter { it.act == challenge.act }
                    val passed = act.isNotEmpty() && act.all { it.open && it.missing == 0 }
                    val stars = bestStars[challenge.id] ?: 0
                    val node = MapNode(challenge, 1, stars, passed || stars > 0)
                    MapChapter(challenge.chapter, challenge.act, passed, listOf(node))
                }
            return RelayMap(chapters, side, bosses)
        }
    }
}
