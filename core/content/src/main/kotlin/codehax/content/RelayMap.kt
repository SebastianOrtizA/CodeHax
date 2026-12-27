package codehax.content

/** The chapters in the order they are played. A chapter with no challenge yet is left off the map. */
object Curriculum {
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
            "boss",
        )
}

/** The part of a chapter that has to be solved before the next one opens. */
private const val PERCENT_TO_PASS = 70

/** @property number the place of the challenge on the whole map, from 1 */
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
) {
    val solved: Int get() = nodes.count { it.solved }

    /** Nothing in it can be played, so the map shows it as one row. */
    val shut: Boolean get() = nodes.none { it.open }

    /** How many challenges are still to be solved before the next chapter opens. */
    val missing: Int get() = maxOf(0, (nodes.size * PERCENT_TO_PASS + 99) / 100 - solved)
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
)

data class RelayMap(val chapters: List<MapChapter>) {
    val nodes: List<MapNode> = chapters.flatMap { it.nodes }

    val stars: Int get() = nodes.sumOf { it.stars }

    val maxStars: Int get() = nodes.size * 3

    val complete: Boolean get() = nodes.all { it.solved }

    /** The first challenge that can be played and is not solved yet. */
    val next: MapNode? get() = nodes.firstOrNull { it.open && !it.solved }

    fun node(id: String): MapNode? = nodes.firstOrNull { it.id == id }

    /**
     * The chapters that were shut until the nodes [unlocked] opened, so their own padlock has yet to
     * be seen opening.
     */
    fun opening(unlocked: List<String>): Set<String> =
        chapters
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
        chapters
            .firstOrNull { chapter -> chapter.nodes.any { it.id == id } }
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
     * this one or else before it.
     *
     * @param seen the map as the player last saw it
     */
    fun onward(
        id: String,
        seen: RelayMap,
    ): Onward {
        val changes = changesSince(seen)
        if (changes.clearedAct != null || changes.restored) return Onward.Celebrate
        val at = nodes.indexOfFirst { it.id == id }
        val next =
            (nodes.drop(at + 1) + nodes.take(maxOf(at, 0))).firstOrNull { it.open && !it.solved }
                ?: return Onward.Map
        val chapter = chapters.first { next in it.nodes }
        return Onward.Play(next, newChapter = chapter.solved == 0)
    }

    fun changesSince(before: RelayMap): MapChanges {
        val solved = nodes.filter { it.solved && before.node(it.id)?.solved == false }
        val unlocked = nodes.filter { it.open && before.node(it.id)?.open == false }
        val left = solved.maxOfOrNull { it.challenge.act }
        val reached = unlocked.maxOfOrNull { it.challenge.act }
        val restored = complete && !before.complete
        return MapChanges(
            solved = solved.map { it.id },
            unlocked = unlocked.map { it.id },
            clearedAct = left?.takeIf { !restored && reached != null && reached > it },
            restored = restored,
        )
    }

    companion object {
        /** @param bestStars by challenge id; missing or 0 means not solved */
        fun of(
            challenges: List<Challenge>,
            bestStars: Map<String, Int>,
        ): RelayMap {
            val byChapter =
                challenges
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
                    val chapter = MapChapter(id, inChapter.first().act, open, nodes)
                    open = open && chapter.missing == 0
                    chapter
                }
            return RelayMap(chapters)
        }
    }
}
