package codehax.data

/**
 * How far the player has got with one challenge.
 *
 * @property bestStars 0 until it is solved; replaying keeps the best
 * @property hintsShown kept, or a restart would hand back the star for solving without them
 * @property misses wrong answers to a review challenge, kept for the same reason
 */
data class Progress(
    val bestStars: Int = 0,
    val hintsShown: Int = 0,
    val misses: Int = 0,
) {
    val solved: Boolean get() = bestStars > 0
}

/** What was saved for one challenge: its [progress] and the player's [files] by name. */
data class SavedChallenge(
    val progress: Progress = Progress(),
    val files: Map<String, String> = emptyMap(),
)

/** The player's work. Writes return at once and are applied in the order they were made. */
interface ProgressStore {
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
