package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.audio.SoundTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "snl_settings")

enum class GameSpeed(
    val displayName: String,
    val stepDelayMs: Long,
    val diceDurationMs: Int,
    val revealDelayMs: Long,
    val slideDurationMs: Long
) {
    RELAXED("Relaxed", 190L, 1080, 820L, 760L),
    NORMAL("Normal", 125L, 880, 620L, 580L),
    FAST("Fast", 65L, 560, 360L, 340L),
    INSTANT("Instant", 0L, 140, 180L, 0L)
}

enum class GraphicsQuality(val displayName: String, val particleScale: Float) {
    AUTO("Auto", 0.75f),
    LOW("Low", 0.25f),
    BALANCED("Balanced", 0.75f),
    HIGH("High", 1.0f)
}

data class GameSettings(
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val musicVolume: Float = 0.35f,
    val sfxVolume: Float = 0.75f,
    val reducedMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val soundTheme: SoundTheme = SoundTheme.ROYAL_ORCHESTRA,
    val updateManifestUrl: String = "",
    val gameSpeed: GameSpeed = GameSpeed.NORMAL,
    val autoCameraTracking: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.AUTO,
    val highContrastText: Boolean = false,
    val colorblindIndicators: Boolean = false,
    val largerText: Boolean = false,
    val tutorialCompleted: Boolean = false
)

class SettingsPreferences(private val context: Context) {
    private object Keys {
        val MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        val SFX_ENABLED = booleanPreferencesKey("sfx_enabled")
        val MUSIC_VOLUME = floatPreferencesKey("music_volume")
        val SFX_VOLUME = floatPreferencesKey("sfx_volume")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SOUND_THEME = stringPreferencesKey("sound_theme")
        val UPDATE_MANIFEST_URL = stringPreferencesKey("update_manifest_url")
        val GAME_SPEED = stringPreferencesKey("game_speed")
        val AUTO_CAMERA_TRACKING = booleanPreferencesKey("auto_camera_tracking")
        val GRAPHICS_QUALITY = stringPreferencesKey("graphics_quality")
        val HIGH_CONTRAST_TEXT = booleanPreferencesKey("high_contrast_text")
        val COLORBLIND_INDICATORS = booleanPreferencesKey("colorblind_indicators")
        val LARGER_TEXT = booleanPreferencesKey("larger_text")
        val TUTORIAL_COMPLETED = booleanPreferencesKey("tutorial_completed")
    }

    private fun parseTheme(raw: String?): SoundTheme =
        SoundTheme.entries.firstOrNull { it.name == raw } ?: SoundTheme.ROYAL_ORCHESTRA

    private fun parseGameSpeed(raw: String?): GameSpeed =
        GameSpeed.entries.firstOrNull { it.name == raw } ?: GameSpeed.NORMAL

    private fun parseGraphicsQuality(raw: String?): GraphicsQuality =
        GraphicsQuality.entries.firstOrNull { it.name == raw } ?: GraphicsQuality.AUTO

    val settingsFlow: Flow<GameSettings> = context.settingsDataStore.data.map { prefs ->
        GameSettings(
            musicEnabled = prefs[Keys.MUSIC_ENABLED] ?: true,
            sfxEnabled = prefs[Keys.SFX_ENABLED] ?: true,
            musicVolume = prefs[Keys.MUSIC_VOLUME] ?: 0.35f,
            sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.75f,
            reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            soundTheme = parseTheme(prefs[Keys.SOUND_THEME]),
            updateManifestUrl = prefs[Keys.UPDATE_MANIFEST_URL] ?: "",
            gameSpeed = parseGameSpeed(prefs[Keys.GAME_SPEED]),
            autoCameraTracking = prefs[Keys.AUTO_CAMERA_TRACKING] ?: true,
            graphicsQuality = parseGraphicsQuality(prefs[Keys.GRAPHICS_QUALITY]),
            highContrastText = prefs[Keys.HIGH_CONTRAST_TEXT] ?: false,
            colorblindIndicators = prefs[Keys.COLORBLIND_INDICATORS] ?: false,
            largerText = prefs[Keys.LARGER_TEXT] ?: false,
            tutorialCompleted = prefs[Keys.TUTORIAL_COMPLETED] ?: false
        )
    }

    suspend fun updateSettings(transform: (GameSettings) -> GameSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = GameSettings(
                musicEnabled = prefs[Keys.MUSIC_ENABLED] ?: true,
                sfxEnabled = prefs[Keys.SFX_ENABLED] ?: true,
                musicVolume = prefs[Keys.MUSIC_VOLUME] ?: 0.35f,
                sfxVolume = prefs[Keys.SFX_VOLUME] ?: 0.75f,
                reducedMotion = prefs[Keys.REDUCED_MOTION] ?: false,
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                soundTheme = parseTheme(prefs[Keys.SOUND_THEME]),
                updateManifestUrl = prefs[Keys.UPDATE_MANIFEST_URL] ?: "",
                gameSpeed = parseGameSpeed(prefs[Keys.GAME_SPEED]),
                autoCameraTracking = prefs[Keys.AUTO_CAMERA_TRACKING] ?: true,
                graphicsQuality = parseGraphicsQuality(prefs[Keys.GRAPHICS_QUALITY]),
                highContrastText = prefs[Keys.HIGH_CONTRAST_TEXT] ?: false,
                colorblindIndicators = prefs[Keys.COLORBLIND_INDICATORS] ?: false,
                largerText = prefs[Keys.LARGER_TEXT] ?: false,
                tutorialCompleted = prefs[Keys.TUTORIAL_COMPLETED] ?: false
            )
            val updated = transform(current)
            prefs[Keys.MUSIC_ENABLED] = updated.musicEnabled
            prefs[Keys.SFX_ENABLED] = updated.sfxEnabled
            prefs[Keys.MUSIC_VOLUME] = updated.musicVolume.coerceIn(0f, 1f)
            prefs[Keys.SFX_VOLUME] = updated.sfxVolume.coerceIn(0f, 1f)
            prefs[Keys.REDUCED_MOTION] = updated.reducedMotion
            prefs[Keys.HAPTICS_ENABLED] = updated.hapticsEnabled
            prefs[Keys.SOUND_THEME] = updated.soundTheme.name
            prefs[Keys.UPDATE_MANIFEST_URL] = updated.updateManifestUrl.trim().take(500)
            prefs[Keys.GAME_SPEED] = updated.gameSpeed.name
            prefs[Keys.AUTO_CAMERA_TRACKING] = updated.autoCameraTracking
            prefs[Keys.GRAPHICS_QUALITY] = updated.graphicsQuality.name
            prefs[Keys.HIGH_CONTRAST_TEXT] = updated.highContrastText
            prefs[Keys.COLORBLIND_INDICATORS] = updated.colorblindIndicators
            prefs[Keys.LARGER_TEXT] = updated.largerText
            prefs[Keys.TUTORIAL_COMPLETED] = updated.tutorialCompleted
        }
    }
}
