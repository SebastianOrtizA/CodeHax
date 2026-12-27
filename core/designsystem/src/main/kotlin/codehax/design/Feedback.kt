package codehax.design

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/** Answers a [Cue]. The app provides it; previews and tests stay quiet. */
val LocalCues = staticCompositionLocalOf<(Cue, ThemeId) -> Unit> { { _, _ -> } }

/** [LocalCues] in the voice of the theme in use. */
@Composable
fun rememberCue(): (Cue) -> Unit {
    val play = LocalCues.current
    val theme = LocalStyle.current.id
    return remember(play, theme) { { cue -> play(cue, theme) } }
}

/** A vibration: how long each step lasts, and how strong it is, from 0 (still) to 255. */
private class Buzz(
    val timings: LongArray,
    val strengths: IntArray,
)

private val BUZZES =
    mapOf(
        Cue.PASS to Buzz(longArrayOf(0, 30), intArrayOf(0, 140)),
        Cue.NUDGE to Buzz(longArrayOf(0, 30), intArrayOf(0, 140)),
        Cue.FAIL to Buzz(longArrayOf(0, 35, 70, 35), intArrayOf(0, 160, 0, 160)),
        Cue.SOLVED to Buzz(longArrayOf(0, 30, 90, 50), intArrayOf(0, 130, 0, 255)),
        Cue.UNLOCK to Buzz(longArrayOf(0, 15, 75, 15, 95, 45), intArrayOf(0, 90, 0, 90, 0, 220)),
        Cue.RESTORED to Buzz(longArrayOf(0, 350), intArrayOf(0, 255)),
    )

/**
 * The sounds and vibrations of the phone. Sounds are made here rather than read from files, and
 * follow the phone's system volume, so a phone on silent stays silent.
 */
class DeviceFeedback(
    private val view: View,
) {
    private val context: Context = view.context
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    private val tracks = mutableMapOf<Pair<Cue, ThemeId>, AudioTrack>()
    private var playing: AudioTrack? = null
    private val attributes =
        AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    val silenced: Boolean get() = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL

    fun sound(
        cue: Cue,
        theme: ThemeId,
    ) {
        if (silenced) return
        val track = tracks[cue to theme] ?: track(tone(cue, theme) ?: return)?.also { tracks[cue to theme] = it }
        if (track == null) return
        // One sound at a time: the newest says what just happened.
        playing?.stop()
        track.reloadStaticData()
        track.play()
        playing = track
    }

    private fun track(samples: ShortArray): AudioTrack? {
        val track =
            AudioTrack
                .Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(
                    AudioFormat
                        .Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(TONE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                ).setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
        // A phone out of audio tracks loses a beep, not the game.
        if (track.write(samples, 0, samples.size) != samples.size) {
            track.release()
            return null
        }
        return track
    }

    fun vibrate(cue: Cue) {
        // Keys use the phone's own tap, which is tuned to its motor.
        if (cue == Cue.KEY) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            return
        }
        val buzz = BUZZES[cue] ?: return
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(buzz.timings, buzz.strengths, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attributes)
        }
    }

    fun release() {
        tracks.values.forEach { it.release() }
        tracks.clear()
        playing = null
    }
}
