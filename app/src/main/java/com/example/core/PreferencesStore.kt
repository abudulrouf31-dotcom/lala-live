package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.live.network.VideoQualityLadder
import com.example.live.zego.ZegoBeautyPreset
import com.example.live.zego.ZegoBeautySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lalaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lala_live_prefs")

data class AppPreferences(
    val darkMode: Boolean = true,
    val themePreset: String = "royal_amethyst",
    val language: String = "English",
    val watchHistoryEnabled: Boolean = true,
    val messageNotifications: Boolean = true,
    val autoPlayVideo: Boolean = true,
    val savedPartyCountry: String = "Popular",
    val savedPartyLanguage: String = "All",
    val savedPartyCategory: String = "All",
    val profileDob: String = "",
    val profileInterestTags: List<String> = emptyList(),
    val profilePhotoWall: List<String> = emptyList(),
    val readAnnouncementIds: Set<String> = emptySet(),
    val beautySettings: ZegoBeautySettings = ZegoBeautySettings(),
    val autoStreamQuality: Boolean = true,
    val preferredVideoQuality: String = VideoQualityLadder.HD_720P
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val LANGUAGE = stringPreferencesKey("language")
        val WATCH_HISTORY_ENABLED = booleanPreferencesKey("watch_history_enabled")
        val MESSAGE_NOTIFICATIONS = booleanPreferencesKey("message_notifications")
        val AUTO_PLAY_VIDEO = booleanPreferencesKey("auto_play_video")
        val SAVED_PARTY_COUNTRY = stringPreferencesKey("saved_party_country")
        val SAVED_PARTY_LANGUAGE = stringPreferencesKey("saved_party_language")
        val SAVED_PARTY_CATEGORY = stringPreferencesKey("saved_party_category")
        val PROFILE_DOB = stringPreferencesKey("profile_dob")
        val PROFILE_INTEREST_TAGS = stringPreferencesKey("profile_interest_tags")
        val PROFILE_PHOTO_WALL = stringPreferencesKey("profile_photo_wall")
        val READ_ANNOUNCEMENT_IDS = stringPreferencesKey("read_announcement_ids")
        val BEAUTY_ENABLED = booleanPreferencesKey("beauty_enabled")
        val BEAUTY_SMOOTH = intPreferencesKey("beauty_smooth")
        val BEAUTY_WHITEN = intPreferencesKey("beauty_whiten")
        val BEAUTY_ROSY = intPreferencesKey("beauty_rosy")
        val BEAUTY_SHARPEN = intPreferencesKey("beauty_sharpen")
        val BEAUTY_MASTER = intPreferencesKey("beauty_master")
        val BEAUTY_LOWLIGHT = booleanPreferencesKey("beauty_lowlight")
        val BEAUTY_PRESET = stringPreferencesKey("beauty_preset")
        val AUTO_STREAM_QUALITY = booleanPreferencesKey("auto_stream_quality")
        val PREFERRED_VIDEO_QUALITY = stringPreferencesKey("preferred_video_quality")
    }

    val preferencesFlow: Flow<AppPreferences> = context.lalaPrefsDataStore.data.map { prefs ->
        AppPreferences(
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            themePreset = prefs[Keys.THEME_PRESET] ?: "royal_amethyst",
            language = prefs[Keys.LANGUAGE] ?: "English",
            watchHistoryEnabled = prefs[Keys.WATCH_HISTORY_ENABLED] ?: true,
            messageNotifications = prefs[Keys.MESSAGE_NOTIFICATIONS] ?: true,
            autoPlayVideo = prefs[Keys.AUTO_PLAY_VIDEO] ?: true,
            savedPartyCountry = prefs[Keys.SAVED_PARTY_COUNTRY] ?: "Popular",
            savedPartyLanguage = prefs[Keys.SAVED_PARTY_LANGUAGE] ?: "All",
            savedPartyCategory = prefs[Keys.SAVED_PARTY_CATEGORY] ?: "All",
            profileDob = prefs[Keys.PROFILE_DOB] ?: "",
            profileInterestTags = prefs[Keys.PROFILE_INTEREST_TAGS]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList(),
            profilePhotoWall = prefs[Keys.PROFILE_PHOTO_WALL]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.take(5)
                ?: emptyList(),
            readAnnouncementIds = prefs[Keys.READ_ANNOUNCEMENT_IDS]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            beautySettings = ZegoBeautySettings(
                enabled = prefs[Keys.BEAUTY_ENABLED] ?: true,
                smoothIntensity = prefs[Keys.BEAUTY_SMOOTH] ?: 45,
                whitenIntensity = prefs[Keys.BEAUTY_WHITEN] ?: 35,
                rosyIntensity = prefs[Keys.BEAUTY_ROSY] ?: 25,
                sharpenIntensity = prefs[Keys.BEAUTY_SHARPEN] ?: 20,
                masterIntensity = prefs[Keys.BEAUTY_MASTER] ?: 80,
                lowLightAuto = prefs[Keys.BEAUTY_LOWLIGHT] ?: true,
                presetKey = prefs[Keys.BEAUTY_PRESET] ?: ZegoBeautyPreset.NATURAL.key
            ).clamped(),
            autoStreamQuality = prefs[Keys.AUTO_STREAM_QUALITY] ?: true,
            preferredVideoQuality = prefs[Keys.PREFERRED_VIDEO_QUALITY] ?: VideoQualityLadder.HD_720P
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.lalaPrefsDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setThemePreset(presetKey: String) {
        context.lalaPrefsDataStore.edit { it[Keys.THEME_PRESET] = presetKey.ifBlank { "royal_amethyst" } }
    }

    suspend fun setLanguage(lang: String) {
        context.lalaPrefsDataStore.edit { it[Keys.LANGUAGE] = lang }
    }

    suspend fun setWatchHistoryEnabled(enabled: Boolean) {
        context.lalaPrefsDataStore.edit { it[Keys.WATCH_HISTORY_ENABLED] = enabled }
    }

    suspend fun setMessageNotifications(enabled: Boolean) {
        context.lalaPrefsDataStore.edit { it[Keys.MESSAGE_NOTIFICATIONS] = enabled }
    }

    suspend fun setAutoPlayVideo(enabled: Boolean) {
        context.lalaPrefsDataStore.edit { it[Keys.AUTO_PLAY_VIDEO] = enabled }
    }

    suspend fun savePartyFilters(country: String, language: String, category: String) {
        context.lalaPrefsDataStore.edit {
            it[Keys.SAVED_PARTY_COUNTRY] = country
            it[Keys.SAVED_PARTY_LANGUAGE] = language
            it[Keys.SAVED_PARTY_CATEGORY] = category
        }
    }

    suspend fun setProfileDob(dob: String) {
        context.lalaPrefsDataStore.edit { it[Keys.PROFILE_DOB] = dob.trim().take(20) }
    }

    suspend fun setProfileInterestTags(tags: List<String>) {
        context.lalaPrefsDataStore.edit {
            it[Keys.PROFILE_INTEREST_TAGS] = tags.distinct().take(12).joinToString("|")
        }
    }

    suspend fun setProfilePhotoWall(uris: List<String>) {
        context.lalaPrefsDataStore.edit {
            it[Keys.PROFILE_PHOTO_WALL] = uris.filter { u -> u.isNotBlank() }.take(5).joinToString("|")
        }
    }

    suspend fun markAnnouncementsRead(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.lalaPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.READ_ANNOUNCEMENT_IDS]
                ?.split("|")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            current.addAll(ids)
            prefs[Keys.READ_ANNOUNCEMENT_IDS] = current.take(200).joinToString("|")
        }
    }

    suspend fun saveBeautySettings(settings: ZegoBeautySettings) {
        val safe = settings.clamped()
        context.lalaPrefsDataStore.edit { prefs ->
            prefs[Keys.BEAUTY_ENABLED] = safe.enabled
            prefs[Keys.BEAUTY_SMOOTH] = safe.smoothIntensity
            prefs[Keys.BEAUTY_WHITEN] = safe.whitenIntensity
            prefs[Keys.BEAUTY_ROSY] = safe.rosyIntensity
            prefs[Keys.BEAUTY_SHARPEN] = safe.sharpenIntensity
            prefs[Keys.BEAUTY_MASTER] = safe.masterIntensity
            prefs[Keys.BEAUTY_LOWLIGHT] = safe.lowLightAuto
            prefs[Keys.BEAUTY_PRESET] = safe.presetKey
        }
    }

    suspend fun setAutoStreamQuality(enabled: Boolean) {
        context.lalaPrefsDataStore.edit { it[Keys.AUTO_STREAM_QUALITY] = enabled }
    }

    suspend fun setPreferredVideoQuality(preset: String) {
        context.lalaPrefsDataStore.edit { it[Keys.PREFERRED_VIDEO_QUALITY] = preset }
    }
}
