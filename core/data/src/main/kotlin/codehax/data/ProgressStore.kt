package codehax.data

/**
 * How far the player has got with one challenge.
 *
 * @property bestStars 0 until it is solved; replaying keeps the best
 * @property hintsShown kept, or a restart would hand back the star for solving without them
 * @property misses wrong answers to a review challenge, or failed submits of a code one
 * @property freeHint the first hint was the free one, so it does not cost the star
 * @property openedAt when it was first opened, which sets what a tool costs there; 0 if never
 */
data class Progress(
    val bestStars: Int = 0,
    val hintsShown: Int = 0,
    val misses: Int = 0,
    val openedAt: Long = 0,
    val freeHint: Boolean = false,
) {
    /** The hints that count against the star for solving without them. */
    val paidHints: Int get() = hintsShown - if (freeHint && hintsShown > 0) 1 else 0

    val solved: Boolean get() = bestStars > 0
}

/** What was saved for one challenge: its [progress] and the player's [files] by name. */
data class SavedChallenge(
    val progress: Progress = Progress(),
    val files: Map<String, String> = emptyMap(),
)

/** A tool the player made. [changedAt] is when its code last changed. */
data class SavedTool(
    val name: String,
    val source: String,
    val changedAt: Long,
)

/** The player's tools. Writes return at once and are applied in the order they were made. */
interface ToolStore {
    /** By name. Includes every write made before the call. */
    suspend fun loadTools(): List<SavedTool>

    /** For each tool that is imported somewhere, by how many challenges. */
    suspend fun toolUses(): Map<String, Int>

    /**
     * Saves [source] as [name]. Saving what is already there changes nothing, so it stays as old as
     * it was.
     *
     * @param replaces the name it had before, which goes away
     */
    fun saveTool(
        name: String,
        source: String,
        replaces: String? = null,
    )

    fun deleteTool(name: String)
}

private val IMPORT = Regex("""(?m)^[ \t]*import[ \t]+([\p{L}_][\p{L}\p{N}_]*)""")

/** @param files by challenge id, the code of each of its files */
internal fun countImports(files: List<Pair<String, String>>): Map<String, Int> =
    files
        .flatMap { (challenge, code) -> IMPORT.findAll(code).map { it.groupValues[1] to challenge }.toList() }
        .distinct()
        .groupingBy { it.first }
        .eachCount()

/** The player's work. Writes return at once and are applied in the order they were made. */
interface ProgressStore : ToolStore {
    /** Includes every write made before the call. */
    suspend fun load(challengeId: String): SavedChallenge

    /** Every challenge with something saved about its progress. Includes every write made before the call. */
    suspend fun loadProgress(): Map<String, Progress>

    fun saveFile(
        challengeId: String,
        name: String,
        content: String,
    )

    fun update(
        challengeId: String,
        change: (Progress) -> Progress,
    )
}

/** Forgets everything with the process: for tests and previews. */
class InMemoryProgressStore : ProgressStore {
    private val saved = mutableMapOf<String, SavedChallenge>()
    private val tools = sortedMapOf<String, SavedTool>()

    override suspend fun loadTools() = tools.values.toList()

    override suspend fun toolUses() =
        countImports(saved.flatMap { (id, challenge) -> challenge.files.values.map { id to it } })

    override fun saveTool(
        name: String,
        source: String,
        replaces: String?,
    ) {
        if (replaces != null && replaces != name) tools -= replaces
        if (tools[name]?.source != source) tools[name] = SavedTool(name, source, System.currentTimeMillis())
    }

    override fun deleteTool(name: String) {
        tools -= name
    }

    fun saved(challengeId: String): SavedChallenge = saved[challengeId] ?: SavedChallenge()

    override suspend fun load(challengeId: String) = saved(challengeId)

    override suspend fun loadProgress() = saved.mapValues { it.value.progress }

    override fun saveFile(
        challengeId: String,
        name: String,
        content: String,
    ) {
        val current = saved(challengeId)
        saved[challengeId] = current.copy(files = current.files + (name to content))
    }

    override fun update(
        challengeId: String,
        change: (Progress) -> Progress,
    ) {
        val current = saved(challengeId)
        saved[challengeId] = current.copy(progress = change(current.progress))
    }
}
