package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AspectRatioOption
import com.example.model.FilterPreset
import com.example.model.GridMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lensaDataStore by preferencesDataStore(name = "lensa_prefs")

data class UserCameraPreferences(
    val gridMode: GridMode = GridMode.NONE,
    val levelEnabled: Boolean = false,
    val motionPhotoEnabled: Boolean = false,
    val saveLocationEnabled: Boolean = false, // Privacy default: OFF
    val aiAutoEnhanceEnabled: Boolean = true,
    val compositionGuideEnabled: Boolean = true,
    val geminiConsentAccepted: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val filterPreset: FilterPreset = FilterPreset.NATURAL
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val GRID_MODE = stringPreferencesKey("grid_mode")
        val LEVEL_ENABLED = booleanPreferencesKey("level_enabled")
        val MOTION_PHOTO = booleanPreferencesKey("motion_photo")
        val SAVE_LOCATION = booleanPreferencesKey("save_location")
        val AI_AUTO_ENHANCE = booleanPreferencesKey("ai_auto_enhance")
        val COMPOSITION_GUIDE = booleanPreferencesKey("composition_guide")
        val GEMINI_CONSENT = booleanPreferencesKey("gemini_consent")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val FILTER_PRESET = stringPreferencesKey("filter_preset")
    }

    val preferencesFlow: Flow<UserCameraPreferences> = context.lensaDataStore.data.map { prefs ->
        UserCameraPreferences(
            gridMode = prefs[Keys.GRID_MODE]?.let { runCatching { GridMode.valueOf(it) }.getOrNull() } ?: GridMode.NONE,
            levelEnabled = prefs[Keys.LEVEL_ENABLED] ?: false,
            motionPhotoEnabled = prefs[Keys.MOTION_PHOTO] ?: false,
            saveLocationEnabled = prefs[Keys.SAVE_LOCATION] ?: false,
            aiAutoEnhanceEnabled = prefs[Keys.AI_AUTO_ENHANCE] ?: true,
            compositionGuideEnabled = prefs[Keys.COMPOSITION_GUIDE] ?: true,
            geminiConsentAccepted = prefs[Keys.GEMINI_CONSENT] ?: false,
            aspectRatio = prefs[Keys.ASPECT_RATIO]?.let { runCatching { AspectRatioOption.valueOf(it) }.getOrNull() } ?: AspectRatioOption.RATIO_4_3,
            filterPreset = prefs[Keys.FILTER_PRESET]?.let { runCatching { FilterPreset.valueOf(it) }.getOrNull() } ?: FilterPreset.NATURAL
        )
    }

    suspend fun setGridMode(mode: GridMode) {
        context.lensaDataStore.edit { it[Keys.GRID_MODE] = mode.name }
    }

    suspend fun setLevelEnabled(enabled: Boolean) {
        context.lensaDataStore.edit { it[Keys.LEVEL_ENABLED] = enabled }
    }

    suspend fun setMotionPhotoEnabled(enabled: Boolean) {
        context.lensaDataStore.edit { it[Keys.MOTION_PHOTO] = enabled }
    }

    suspend fun setSaveLocationEnabled(enabled: Boolean) {
        context.lensaDataStore.edit { it[Keys.SAVE_LOCATION] = enabled }
    }

    suspend fun setAiAutoEnhanceEnabled(enabled: Boolean) {
        context.lensaDataStore.edit { it[Keys.AI_AUTO_ENHANCE] = enabled }
    }

    suspend fun setCompositionGuideEnabled(enabled: Boolean) {
        context.lensaDataStore.edit { it[Keys.COMPOSITION_GUIDE] = enabled }
    }

    suspend fun setGeminiConsentAccepted(accepted: Boolean) {
        context.lensaDataStore.edit { it[Keys.GEMINI_CONSENT] = accepted }
    }

    suspend fun setAspectRatio(ratio: AspectRatioOption) {
        context.lensaDataStore.edit { it[Keys.ASPECT_RATIO] = ratio.name }
    }

    suspend fun setFilterPreset(preset: FilterPreset) {
        context.lensaDataStore.edit { it[Keys.FILTER_PRESET] = preset.name }
    }
}
