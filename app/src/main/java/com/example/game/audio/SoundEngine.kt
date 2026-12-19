package com.example.game.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.atomic.AtomicInteger
import com.example.data.local.GameSettings
import com.example.game.engine.PowerUpType
import com.example.game.engine.SoundCue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class SoundTheme(val displayName: String, val tagline: String) {
    ROYAL_ORCHESTRA("Royal Brass", "Warm orchestral horns, harp arpeggios & velvet chimes"),
    MARIMBA_ZEN("Marimba Zen", "Warm wooden percussion, bamboo melodies & earthy clacks"),
    ARCADE_CHIPTUNE("8-Bit Arcade", "Crisp retro square leads, coin sweeps & chiptune fx"),
    CYBER_SYNTH("Cyber Synth", "Futuristic FM plucks, neon laser sweeps & deep bass"),
    ANCIENT_TEMPLE("Temple Mystic", "Resonant tribal drums, mystical flutes & ember tones")
}

private enum class Waveform {
    PURE_SINE,
    HARMONIC_BRASS,
    WOOD_MARIMBA,
    SQUARE_CHIP,
    FM_SYNTH,
    FLUTE_BREATH,
    NOISE_BURST
}

private data class SynthNote(
    val startMs: Int,
    val durationMs: Int,
    val freqStart: Double,
    val freqEnd: Double = freqStart,
    val gain: Float = 1f,
    val waveform: Waveform? = null
)

enum class MusicMood { MENU, CALM, COMPETITIVE }

class SoundEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val activeSfxCount = AtomicInteger(0)
    private val maxConcurrentSfx = 4
    @Volatile private var settings = GameSettings()
    @Volatile private var musicMood: MusicMood = MusicMood.MENU
    @Volatile private var isInBackground = false
    @Volatile private var hasAudioFocus = true
    @Volatile private var focusDuckMultiplier = 1f
    private var musicJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                focusDuckMultiplier = 1f
                if (!isInBackground && settings.musicEnabled) startAmbientMusic()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = true
                focusDuckMultiplier = 0.25f
            }
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                stopAmbientMusic()
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return try {
            val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                    .also { focusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
            hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            hasAudioFocus
        } catch (_: Exception) {
            true
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
        }
    }

    fun setMusicMood(mood: MusicMood) {
        musicMood = mood
    }

    fun onAppBackground() {
        isInBackground = true
        stopAmbientMusic()
        abandonAudioFocus()
    }

    fun onAppForeground() {
        isInBackground = false
        if (settings.musicEnabled) {
            startAmbientMusic()
        }
    }

    fun updateSettings(newSettings: GameSettings) {
        val prevMusic = settings.musicEnabled
        val prevTheme = settings.soundTheme
        settings = newSettings
        if (newSettings.musicEnabled && !prevMusic && !isInBackground) {
            startAmbientMusic()
        } else if (!newSettings.musicEnabled && prevMusic) {
            stopAmbientMusic()
        } else if (newSettings.musicEnabled && prevTheme != newSettings.soundTheme && !isInBackground) {
            stopAmbientMusic()
            startAmbientMusic()
        }
    }

    fun startAmbientMusic() {
        if (!settings.musicEnabled || isInBackground || musicJob?.isActive == true) return
        if (!requestAudioFocus()) return
        musicJob = scope.launch {
            var idx = 0
            while (isActive && settings.musicEnabled && !isInBackground && hasAudioFocus) {
                val vol = (settings.musicVolume * 0.16f * focusDuckMultiplier).coerceIn(0f, 0.22f)
                val theme = settings.soundTheme
                val melody = when (theme) {
                    SoundTheme.ROYAL_ORCHESTRA -> listOf(261.63, 329.63, 392.00, 493.88, 392.00, 329.63, 293.66, 392.00)
                    SoundTheme.MARIMBA_ZEN -> listOf(261.63, 293.66, 329.63, 392.00, 440.00, 392.00, 329.63, 293.66)
                    SoundTheme.ARCADE_CHIPTUNE -> listOf(329.63, 392.00, 523.25, 392.00, 440.00, 349.23, 392.00, 261.63)
                    SoundTheme.CYBER_SYNTH -> listOf(220.00, 261.63, 329.63, 440.00, 392.00, 329.63, 246.94, 293.66)
                    SoundTheme.ANCIENT_TEMPLE -> listOf(220.00, 261.63, 293.66, 329.63, 293.66, 261.63, 196.00, 220.00)
                }
                val moodMultiplier = when (musicMood) {
                    MusicMood.MENU -> 1.0
                    MusicMood.CALM -> 1.0
                    MusicMood.COMPETITIVE -> 1.122 // +2 semitones for tension
                }
                val note = melody[idx % melody.size] * moodMultiplier
                val wf = when (theme) {
                    SoundTheme.ROYAL_ORCHESTRA -> Waveform.HARMONIC_BRASS
                    SoundTheme.MARIMBA_ZEN -> Waveform.WOOD_MARIMBA
                    SoundTheme.ARCADE_CHIPTUNE -> Waveform.SQUARE_CHIP
                    SoundTheme.CYBER_SYNTH -> Waveform.FM_SYNTH
                    SoundTheme.ANCIENT_TEMPLE -> Waveform.FLUTE_BREATH
                }
                if (vol > 0.005f) {
                    val notes = buildList {
                        add(SynthNote(0, if (theme == SoundTheme.ARCADE_CHIPTUNE) 240 else 440, note, note, 1f, wf))
                        if (idx % 4 == 0) {
                            add(SynthNote(0, 520, note * 0.5, note * 0.5, 0.55f, Waveform.PURE_SINE))
                        }
                        if (musicMood == MusicMood.COMPETITIVE && idx % 2 == 1) {
                            add(SynthNote(120, 120, note * 0.25, note * 0.20, 0.35f, Waveform.PURE_SINE))
                        }
                    }
                    playSequence(notes, vol)
                }
                idx++
                val baseDelay = when (theme) {
                    SoundTheme.ARCADE_CHIPTUNE -> 760L
                    SoundTheme.CYBER_SYNTH -> 980L
                    else -> 1320L
                }
                delay(
                    when (musicMood) {
                        MusicMood.MENU -> baseDelay
                        MusicMood.CALM -> (baseDelay * 1.12).toLong()
                        MusicMood.COMPETITIVE -> (baseDelay * 0.72).toLong().coerceAtLeast(480L)
                    }
                )
            }
        }
    }

    fun stopAmbientMusic() {
        musicJob?.cancel()
        musicJob = null
    }

    fun playUiClick() {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.24f
        val wf = themeWaveform()
        playAsync(listOf(SynthNote(0, 38, 660.0, 820.0, 0.9f, wf)), vol)
    }

    fun playThemePreview(theme: SoundTheme) {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.44f
        val wf = when (theme) {
            SoundTheme.ROYAL_ORCHESTRA -> Waveform.HARMONIC_BRASS
            SoundTheme.MARIMBA_ZEN -> Waveform.WOOD_MARIMBA
            SoundTheme.ARCADE_CHIPTUNE -> Waveform.SQUARE_CHIP
            SoundTheme.CYBER_SYNTH -> Waveform.FM_SYNTH
            SoundTheme.ANCIENT_TEMPLE -> Waveform.FLUTE_BREATH
        }
        val notes = when (theme) {
            SoundTheme.ROYAL_ORCHESTRA -> listOf(
                SynthNote(0, 105, 392.0, 392.0, 0.85f, wf),
                SynthNote(110, 105, 493.88, 493.88, 0.9f, wf),
                SynthNote(220, 210, 587.33, 587.33, 1f, wf)
            )
            SoundTheme.MARIMBA_ZEN -> listOf(
                SynthNote(0, 115, 523.25, 523.25, 0.9f, wf),
                SynthNote(95, 115, 659.25, 659.25, 0.95f, wf),
                SynthNote(190, 210, 783.99, 783.99, 1f, wf)
            )
            SoundTheme.ARCADE_CHIPTUNE -> listOf(
                SynthNote(0, 70, 523.25, 523.25, 0.85f, wf),
                SynthNote(70, 70, 659.25, 659.25, 0.9f, wf),
                SynthNote(140, 140, 1046.50, 1046.50, 1f, wf)
            )
            SoundTheme.CYBER_SYNTH -> listOf(
                SynthNote(0, 110, 330.0, 660.0, 0.9f, wf),
                SynthNote(105, 110, 493.88, 740.0, 0.95f, wf),
                SynthNote(210, 220, 880.0, 880.0, 1f, wf)
            )
            SoundTheme.ANCIENT_TEMPLE -> listOf(
                SynthNote(0, 130, 130.0, 88.0, 0.95f, Waveform.PURE_SINE),
                SynthNote(90, 140, 392.0, 440.0, 0.85f, wf),
                SynthNote(210, 220, 523.25, 523.25, 0.9f, wf)
            )
        }
        playAsync(notes, vol)
        vibrate(25L)
    }

    fun playOnlineTurnReady() {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.42f
        val wf = themeWaveform()
        playAsync(
            listOf(
                SynthNote(0, 95, 587.33, 587.33, 0.9f, wf),
                SynthNote(105, 175, 880.0, 880.0, 1f, wf)
            ),
            vol
        )
        vibrate(32L)
    }

    fun playDiceLaunch() {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.34f
        playAsync(
            listOf(
                SynthNote(0, 85, 220.0, 560.0, 0.85f, themeWaveform()),
                SynthNote(0, 55, 400.0, 600.0, 0.30f, Waveform.NOISE_BURST)
            ),
            vol
        )
        vibrate(22L)
    }

    fun playDiceRoll() {
        playDiceLaunch()
    }

    fun playDiceBounce(bounceIndex: Int = 0) {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * (0.42f - bounceIndex * 0.05f).coerceAtLeast(0.22f)
            val jitter = 0.94 + Random.nextDouble() * 0.12
            val baseFreq = when (settings.soundTheme) {
                SoundTheme.ARCADE_CHIPTUNE -> (260.0 + bounceIndex * 65.0) * jitter
                SoundTheme.CYBER_SYNTH -> (360.0 + bounceIndex * 70.0) * jitter
                SoundTheme.MARIMBA_ZEN -> (310.0 + bounceIndex * 55.0) * jitter
                SoundTheme.ANCIENT_TEMPLE -> (210.0 + bounceIndex * 45.0) * jitter
                SoundTheme.ROYAL_ORCHESTRA -> (290.0 + bounceIndex * 52.0) * jitter
            }
            playAsync(
                listOf(
                    SynthNote(0, 42, baseFreq, baseFreq * 0.72, 0.95f, Waveform.WOOD_MARIMBA),
                    SynthNote(0, 26, 900.0 * jitter, 450.0, 0.38f, Waveform.NOISE_BURST)
                ),
                vol
            )
        }
        vibrate((22L - bounceIndex * 3L).coerceAtLeast(10L))
    }

    fun playDiceSettle() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.40f
            playAsync(
                listOf(
                    SynthNote(0, 68, 175.0, 95.0, 0.9f, Waveform.PURE_SINE),
                    SynthNote(12, 48, 520.0, 620.0, 0.65f, themeWaveform())
                ),
                vol
            )
        }
        vibrate(28L)
    }

    fun playDiceBonusBurst() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.48f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 85, 659.25, 659.25, 0.85f, wf),
                    SynthNote(65, 85, 880.00, 880.00, 0.90f, wf),
                    SynthNote(130, 95, 1174.66, 1174.66, 0.95f, wf),
                    SynthNote(200, 220, 1567.98, 1567.98, 1f, wf)
                ),
                vol
            )
        }
        vibrate(50L)
    }

    fun playStep(stepIndex: Int = 0) {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.28f
        val scale = listOf(440.0, 493.88, 523.25, 587.33, 659.25, 783.99, 880.0)
        val freq = scale[stepIndex % scale.size]
        playAsync(
            listOf(SynthNote(0, 46, freq, freq * 1.06, 0.9f, themeWaveform())),
            vol
        )
    }

    fun playOvershootBounce() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.42f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 90, 580.0, 260.0, 0.9f, wf),
                    SynthNote(95, 120, 260.0, 460.0, 0.85f, wf)
                ),
                vol
            )
        }
        vibrate(35L)
    }

    fun playTileReveal(revealKind: String? = null, isPositive: Boolean = true) {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.45f
            val wf = themeWaveform()
            val notes = when (revealKind) {
                "SNAKE", "TRAP" -> listOf(
                    SynthNote(0, 95, 360.0, 240.0, 0.9f, wf),
                    SynthNote(80, 140, 220.0, 140.0, 1f, wf),
                    SynthNote(0, 75, 420.0, 220.0, 0.35f, Waveform.NOISE_BURST)
                )
                "LADDER", "REWARD" -> listOf(
                    SynthNote(0, 80, 523.25, 523.25, 0.85f, wf),
                    SynthNote(70, 80, 659.25, 659.25, 0.9f, wf),
                    SynthNote(140, 170, 1046.50, 1046.50, 1f, wf)
                )
                else -> if (isPositive) {
                    listOf(
                        SynthNote(0, 90, 440.0, 587.33, 0.85f, wf),
                        SynthNote(85, 160, 880.0, 1046.5, 0.95f, wf)
                    )
                } else {
                    listOf(
                        SynthNote(0, 100, 392.0, 293.66, 0.9f, wf),
                        SynthNote(95, 160, 246.94, 174.61, 0.95f, wf)
                    )
                }
            }
            playAsync(notes, vol)
        }
        vibrate(if (isPositive) 40L else 75L)
    }

    fun playLadderClimb() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.45f
            val wf = themeWaveform()
            val notes = listOf(440.0, 523.25, 587.33, 659.25, 783.99, 880.0, 1046.5)
                .mapIndexed { idx, freq -> SynthNote(idx * 42, 78, freq, freq * 1.04, 0.9f, wf) }
            playAsync(notes, vol)
        }
        vibrate(45L)
    }

    fun playSnakeSlide() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.46f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 320, 680.0, 155.0, 0.95f, wf),
                    SynthNote(30, 210, 920.0, 380.0, 0.25f, Waveform.NOISE_BURST)
                ),
                vol
            )
        }
        vibrate(90L)
    }

    fun playShieldBlock() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.48f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 110, 320.0, 640.0, 0.9f, Waveform.FM_SYNTH),
                    SynthNote(55, 220, 987.77, 1318.51, 0.95f, wf)
                ),
                vol
            )
        }
        vibrate(45L)
    }

    fun playCounterattack() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.48f
            playAsync(
                listOf(
                    SynthNote(0, 80, 420.0, 1120.0, 0.9f, Waveform.FM_SYNTH),
                    SynthNote(75, 110, 783.99, 783.99, 0.9f, themeWaveform()),
                    SynthNote(150, 180, 1174.66, 1174.66, 1f, themeWaveform())
                ),
                vol
            )
        }
        vibrate(60L)
    }

    fun playFreeze() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.44f
            playAsync(
                listOf(
                    SynthNote(0, 95, 1650.0, 1280.0, 0.85f, Waveform.FM_SYNTH),
                    SynthNote(65, 95, 2093.0, 1760.0, 0.85f, Waveform.FM_SYNTH),
                    SynthNote(130, 180, 1396.91, 987.77, 0.9f, Waveform.PURE_SINE),
                    SynthNote(0, 120, 1200.0, 600.0, 0.25f, Waveform.NOISE_BURST)
                ),
                vol
            )
        }
        vibrate(65L)
    }

    fun playExplosionTrap() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.50f
            playAsync(
                listOf(
                    SynthNote(0, 260, 180.0, 52.0, 1f, Waveform.PURE_SINE),
                    SynthNote(0, 240, 320.0, 90.0, 0.65f, Waveform.NOISE_BURST)
                ),
                vol
            )
        }
        vibrate(95L)
    }

    fun playWarp(isPositive: Boolean) {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.44f
            val notes = if (isPositive) {
                listOf(
                    SynthNote(0, 150, 340.0, 1180.0, 0.9f, Waveform.FM_SYNTH),
                    SynthNote(110, 180, 660.0, 1320.0, 0.95f, themeWaveform())
                )
            } else {
                listOf(
                    SynthNote(0, 190, 940.0, 185.0, 0.95f, Waveform.FM_SYNTH),
                    SynthNote(120, 170, 380.0, 130.0, 0.85f, themeWaveform())
                )
            }
            playAsync(notes, vol)
        }
        vibrate(55L)
    }

    fun playPoisonOrCurse() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.42f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 120, 311.13, 277.18, 0.9f, wf),
                    SynthNote(100, 130, 233.08, 196.0, 0.95f, wf),
                    SynthNote(210, 180, 185.0, 138.59, 0.95f, wf)
                ),
                vol
            )
        }
        vibrate(65L)
    }

    fun playRobberSteal() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.42f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 70, 587.33, 523.25, 0.9f, wf),
                    SynthNote(75, 70, 440.0, 392.0, 0.9f, wf),
                    SynthNote(150, 140, 293.66, 220.0, 0.95f, wf)
                ),
                vol
            )
        }
        vibrate(55L)
    }

    fun playScannerPing() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.42f
            playAsync(
                listOf(
                    SynthNote(0, 110, 1174.66, 1174.66, 0.9f, Waveform.PURE_SINE),
                    SynthNote(140, 160, 1567.98, 1567.98, 0.7f, Waveform.PURE_SINE),
                    SynthNote(300, 180, 1567.98, 1567.98, 0.35f, Waveform.PURE_SINE)
                ),
                vol
            )
        }
        vibrate(30L)
    }

    fun playTrapSet() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.38f
            playAsync(
                listOf(
                    SynthNote(0, 45, 220.0, 160.0, 0.9f, Waveform.WOOD_MARIMBA),
                    SynthNote(55, 65, 520.0, 420.0, 0.9f, Waveform.SQUARE_CHIP)
                ),
                vol
            )
        }
        vibrate(32L)
    }

    fun playHeal() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.44f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 180, 392.00, 392.00, 0.75f, wf),
                    SynthNote(70, 190, 493.88, 493.88, 0.85f, wf),
                    SynthNote(140, 220, 587.33, 587.33, 0.9f, wf),
                    SynthNote(210, 260, 783.99, 783.99, 1f, wf)
                ),
                vol
            )
        }
        vibrate(35L)
    }

    fun playJackpot() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.48f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 80, 523.25, 523.25, 0.85f, wf),
                    SynthNote(75, 80, 659.25, 659.25, 0.9f, wf),
                    SynthNote(150, 80, 783.99, 783.99, 0.95f, wf),
                    SynthNote(225, 110, 1046.50, 1046.50, 1f, wf),
                    SynthNote(325, 220, 1318.51, 1567.98, 1f, wf)
                ),
                vol
            )
        }
        vibrate(65L)
    }

    fun playDuelFanfare() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.45f
            val wf = themeWaveform()
            playAsync(
                listOf(
                    SynthNote(0, 105, 392.0, 392.0, 0.9f, wf),
                    SynthNote(115, 75, 392.0, 392.0, 0.9f, wf),
                    SynthNote(200, 180, 523.25, 587.33, 1f, wf)
                ),
                vol
            )
        }
        vibrate(45L)
    }

    fun playEnvironmentalSurge() {
        if (settings.sfxEnabled) {
            val vol = settings.sfxVolume * 0.36f
            playAsync(
                listOf(
                    SynthNote(0, 260, 240.0, 540.0, 0.85f, Waveform.FLUTE_BREATH),
                    SynthNote(80, 240, 440.0, 660.0, 0.6f, Waveform.FM_SYNTH)
                ),
                vol
            )
        }
    }

    fun playSoundCue(cue: SoundCue) {
        when (cue) {
            SoundCue.NORMAL_MOVE -> Unit
            SoundCue.OVERSHOOT_BOUNCE -> playOvershootBounce()
            SoundCue.FROZEN_SKIP, SoundCue.ICE_FREEZE_TRAP -> playFreeze()
            SoundCue.LADDER_CLIMB -> playLadderClimb()
            SoundCue.SNAKE_SLIDE -> playSnakeSlide()
            SoundCue.SHIELD_BLOCK, SoundCue.IMMUNITY_BLOCK -> playShieldBlock()
            SoundCue.COUNTERATTACK_REFLECT -> playCounterattack()
            SoundCue.EXPLOSION_TRAP -> playExplosionTrap()
            SoundCue.WARP_TRAP -> playWarp(isPositive = false)
            SoundCue.POISON_CURSE_TRAP -> playPoisonOrCurse()
            SoundCue.ROBBER_GHOST_TRAP -> playRobberSteal()
            SoundCue.HEAL_SANCTUARY -> playHeal()
            SoundCue.JACKPOT_TREASURE -> playJackpot()
            SoundCue.WARP_REWARD, SoundCue.CHAOS_SWAP -> playWarp(isPositive = true)
            SoundCue.BONUS_STAR_REWARD -> playDiceBonusBurst()
            SoundCue.DUEL_CHALLENGE -> playDuelFanfare()
            SoundCue.SCANNER_REVEAL -> playScannerPing()
            SoundCue.ENVIRONMENTAL_SURGE -> playEnvironmentalSurge()
        }
    }

    fun playPowerUp(powerUp: PowerUpType) {
        when (powerUp) {
            PowerUpType.SHIELD, PowerUpType.IMMUNITY -> playShieldBlock()
            PowerUpType.COUNTERATTACK -> playCounterattack()
            PowerUpType.FREEZE_OPPONENT -> playFreeze()
            PowerUpType.TELEPORT -> playWarp(isPositive = true)
            PowerUpType.TRAP_SCANNER -> playScannerPing()
            PowerUpType.TRAP_PLACEMENT -> playTrapSet()
            PowerUpType.DOUBLE_DICE, PowerUpType.LUCKY_REROLL -> playDiceBonusBurst()
            PowerUpType.RESCUE_ROPE, PowerUpType.LUCKY_ESCAPE -> playHeal()
        }
    }

    fun playReward() {
        playJackpot()
    }

    fun playTrap() {
        playPoisonOrCurse()
    }

    fun playVictory() {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.50f
        val wf = themeWaveform()
        playAsync(
            listOf(
                SynthNote(0, 110, 523.25, 523.25, 0.85f, wf),
                SynthNote(110, 110, 659.25, 659.25, 0.90f, wf),
                SynthNote(220, 110, 783.99, 783.99, 0.95f, wf),
                SynthNote(330, 140, 1046.50, 1046.50, 1.0f, wf),
                SynthNote(450, 320, 1318.51, 1318.51, 1.0f, wf)
            ),
            vol
        )
        vibrate(140L)
    }

    fun playAchievementUnlock() {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.48f
        val wf = themeWaveform()
        playAsync(
            listOf(
                SynthNote(0, 80, 587.33, 587.33, 0.85f, wf),
                SynthNote(75, 80, 783.99, 783.99, 0.90f, wf),
                SynthNote(150, 95, 1046.50, 1046.50, 0.95f, wf),
                SynthNote(235, 240, 1567.98, 1567.98, 1.0f, Waveform.PURE_SINE)
            ),
            vol
        )
        vibrate(70L)
    }

    fun playDefeat() {
        if (!settings.sfxEnabled) return
        val vol = settings.sfxVolume * 0.42f
        val wf = themeWaveform()
        playAsync(
            listOf(
                SynthNote(0, 140, 349.23, 329.63, 0.9f, wf),
                SynthNote(135, 140, 293.66, 277.18, 0.9f, wf),
                SynthNote(270, 150, 246.94, 220.00, 0.9f, wf),
                SynthNote(410, 260, 196.00, 164.81, 1.0f, wf)
            ),
            vol
        )
        vibrate(80L)
    }

    private fun themeWaveform(): Waveform = when (settings.soundTheme) {
        SoundTheme.ROYAL_ORCHESTRA -> Waveform.HARMONIC_BRASS
        SoundTheme.MARIMBA_ZEN -> Waveform.WOOD_MARIMBA
        SoundTheme.ARCADE_CHIPTUNE -> Waveform.SQUARE_CHIP
        SoundTheme.CYBER_SYNTH -> Waveform.FM_SYNTH
        SoundTheme.ANCIENT_TEMPLE -> Waveform.FLUTE_BREATH
    }

    private fun vibrate(ms: Long) {
        if (!settings.hapticsEnabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(ms)
            }
        } catch (_: Exception) {
        }
    }

    private fun playAsync(notes: List<SynthNote>, volume: Float) {
        if (volume <= 0.002f || notes.isEmpty() || isInBackground || !hasAudioFocus) return
        if (activeSfxCount.get() >= maxConcurrentSfx) return
        scope.launch {
            activeSfxCount.incrementAndGet()
            try {
                playSequence(notes, volume * focusDuckMultiplier)
            } finally {
                activeSfxCount.decrementAndGet()
            }
        }
    }

    private fun playSequence(notes: List<SynthNote>, volume: Float) {
        if (volume <= 0.002f || notes.isEmpty()) return
        try {
            val sampleRate = 22050
            val totalMs = notes.maxOf { it.startMs + it.durationMs }.coerceAtLeast(30)
            val totalSamples = (sampleRate * totalMs) / 1000
            val mixBuffer = DoubleArray(totalSamples)
            val defaultWf = themeWaveform()
            val noiseRng = Random(totalMs)

            for (note in notes) {
                val wf = note.waveform ?: defaultWf
                val startIdx = ((sampleRate.toLong() * note.startMs) / 1000L).toInt().coerceIn(0, totalSamples - 1)
                val noteSamples = ((sampleRate.toLong() * note.durationMs) / 1000L).toInt().coerceAtLeast(1)
                val endIdx = (startIdx + noteSamples).coerceAtMost(totalSamples)
                var phase = 0.0
                for (i in startIdx until endIdx) {
                    val localIdx = i - startIdx
                    val frac = localIdx.toDouble() / noteSamples
                    val attack = (frac / 0.06).coerceAtMost(1.0)
                    val decay = (1.0 - frac).pow(if (wf == Waveform.WOOD_MARIMBA) 1.65 else 1.15)
                    val env = attack * decay

                    val freq = note.freqStart + (note.freqEnd - note.freqStart) * frac
                    phase += 2.0 * PI * freq / sampleRate

                    val raw = when (wf) {
                        Waveform.PURE_SINE -> sin(phase)
                        Waveform.HARMONIC_BRASS ->
                            0.62 * sin(phase) + 0.28 * sin(2.0 * phase) + 0.14 * sin(3.0 * phase)
                        Waveform.WOOD_MARIMBA -> {
                            val overtone = sin(phase * 3.98) * (1.0 - frac).pow(3.0) * 0.38
                            0.78 * sin(phase) + overtone
                        }
                        Waveform.SQUARE_CHIP ->
                            if (sin(phase) >= 0.0) 0.55 else -0.55
                        Waveform.FM_SYNTH ->
                            sin(phase + 1.45 * (1.0 - frac) * sin(2.0 * phase))
                        Waveform.FLUTE_BREATH ->
                            0.72 * sin(phase) + 0.18 * sin(2.0 * phase) + 0.06 * (noiseRng.nextDouble() * 2.0 - 1.0)
                        Waveform.NOISE_BURST ->
                            noiseRng.nextDouble() * 2.0 - 1.0
                    }
                    mixBuffer[i] += raw * env * note.gain
                }
            }

            val pcm = ShortArray(totalSamples)
            for (i in 0 until totalSamples) {
                val clamped = mixBuffer[i].coerceIn(-1.2, 1.2)
                val scaled = (clamped * 0.8 * volume * Short.MAX_VALUE).toInt()
                pcm[i] = scaled.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep(totalMs.toLong() + 20L)
            track.release()
        } catch (_: Exception) {
        }
    }
}
