package codehax.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import codehax.content.Challenge
import codehax.content.MapChanges
import codehax.content.RelayMap
import codehax.data.ProgressStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A full-screen moment, shown once. */
sealed interface Moment {
    data class ActUnlocked(
        val cleared: Int,
    ) : Moment

    data object Restored : Moment

    /** The boss mission of [act] has been solved. */
    data class RegionRestored(
        val act: Int,
    ) : Moment
}

data class MapUiState(
    /** Null until the saved progress has been read. */
    val map: RelayMap? = null,
    val failed: Boolean = false,
    /** What is new since the map was last shown, and still has to be animated. */
    val changes: MapChanges = MapChanges(),
    val moment: Moment? = null,
    /** The side tracks that have opened and that the player has not been taken to. */
    val newTracks: List<String> = emptyList(),
)

sealed interface MapEvent {
    /** The map came on screen. */
    data object Shown : MapEvent

    data object Animated : MapEvent

    data object MomentClosed : MapEvent

    /** The player asked to see the new side tracks, or went to one. */
    data object TracksSeen : MapEvent
}

class MapViewModel(
    private val challenges: List<Challenge>,
    private val store: ProgressStore,
    /** Read on every load: the placement test may have changed it. */
    private val skippedActs: () -> Set<Int> = { emptySet() },
) : ViewModel() {
    private val mutableState = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = mutableState.asStateFlow()

    fun onEvent(event: MapEvent) {
        when (event) {
            MapEvent.Shown -> load()
            MapEvent.Animated -> mutableState.update { it.copy(changes = MapChanges()) }
            MapEvent.MomentClosed -> mutableState.update { it.copy(moment = null) }
            MapEvent.TracksSeen -> mutableState.update { it.copy(newTracks = emptyList()) }
        }
    }

    private fun load() {
        mutableState.update { it.copy(failed = false) }
        viewModelScope.launch {
            val progress =
                try {
                    store.loadProgress()
                } catch (e: CancellationException) {
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") e: Exception,
                ) {
                    mutableState.update { it.copy(failed = true) }
                    return@launch
                }
            val map = RelayMap.of(challenges, progress.mapValues { it.value.bestStars }, skippedActs())
            mutableState.update {
                val before = it.map
                if (before == null || before == map) return@update it.copy(map = map)
                val changes = map.changesSince(before)
                val cleared = changes.clearedAct
                val region = changes.restoredRegion
                val moment =
                    when {
                        changes.restored -> Moment.Restored
                        cleared != null -> Moment.ActUnlocked(cleared)
                        region != null -> Moment.RegionRestored(region)
                        else -> null
                    }
                val opened =
                    map.side.filter { track ->
                        track.open &&
                            before.side.any { t -> t.id == track.id && !t.open }
                    }
                it.copy(
                    map = map,
                    changes = changes,
                    moment = moment,
                    newTracks = (it.newTracks + opened.map { track -> track.id }).distinct(),
                )
            }
        }
    }
}
