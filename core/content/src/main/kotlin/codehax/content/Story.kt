package codehax.content

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The id of the transmission that opens the game; every other one is named after its chapter. */
const val PROLOGUE = "prologue"

@Serializable
enum class Speaker {
    @SerialName("system")
    SYSTEM,

    @SerialName("sprig")
    SPRIG,

    @SerialName("you")
    YOU,

    @SerialName("unknown")
    UNKNOWN,
}

/** The drawing above a transmission's text. */
@Serializable
enum class Scene {
    @SerialName("uplink")
    UPLINK,

    @SerialName("breach")
    BREACH,

    @SerialName("scan")
    SCAN,

    @SerialName("power")
    POWER,

    @SerialName("decode")
    DECODE,

    @SerialName("core")
    CORE,
}

@Serializable
data class StoryLine(
    val who: Speaker,
    val text: Localized,
)

/**
 * A piece of the story, told when its chapter is passed.
 *
 * @property message what a [Scene.DECODE] drawing uncovers; its title when there is none
 */
@Serializable
data class Transmission(
    val id: String,
    val scene: Scene,
    val title: Localized,
    val lines: List<StoryLine>,
    val message: Localized? = null,
)

/** The whole story, in the order it is told. */
@Serializable
data class Story(val transmissions: List<Transmission>) {
    /** The place of a transmission in the story; the prologue is 0. */
    fun number(id: String): Int = transmissions.indexOfFirst { it.id == id }

    fun find(id: String): Transmission? = transmissions.firstOrNull { it.id == id }

    /** The prologue, and the transmission of every chapter the player has passed. */
    fun unlocked(map: RelayMap): List<Transmission> {
        val passed = map.chapters.filter { it.missing == 0 }.mapTo(mutableSetOf()) { it.id }
        return transmissions.filter { it.id == PROLOGUE || it.id in passed }
    }

    /**
     * The transmission to play now. Only the latest one counts, so that somebody who has already
     * passed many chapters is not made to sit through all of them: the others wait in the log.
     *
     * A skipped chapter was not passed by playing it, so its transmission only goes to the log.
     *
     * @param seen the ids of the transmissions already played
     */
    fun pending(
        map: RelayMap,
        seen: Set<String>,
    ): Transmission? {
        val skipped = map.chapters.filter { it.skipped }.mapTo(mutableSetOf()) { it.id }
        return unlocked(map).lastOrNull { it.id !in skipped }?.takeIf { it.id !in seen }
    }

    /** The chapter that has to be passed for the next transmission; null once all have arrived. */
    fun next(map: RelayMap): MapChapter? {
        val told = transmissions.mapTo(mutableSetOf()) { it.id }
        return map.chapters.firstOrNull { it.missing > 0 && it.id in told }
    }

    companion object {
        private val json = Json

        /** Throws on anything the format does not have, so that a misspelt name is not silently lost. */
        fun parse(text: String): Story = json.decodeFromString(serializer(), text)
    }
}
