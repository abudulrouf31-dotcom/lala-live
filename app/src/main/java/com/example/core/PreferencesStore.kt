package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lalaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "lala_live_prefs")

data class AppPreferences(
    val darkMode: Boolean = true,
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
    val readAnnouncementIds: Set<String> = emptySet()
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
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
    }

    val preferencesFlow: Flow<AppPreferences> = context.lalaPrefsDataStore.data.map { prefs ->
        AppPreferences(
            darkMode = prefs[Keys.DARK_MODE] ?: true,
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
                ?: emptySet()
        )
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.lalaPrefsDataStore.edit { it[Keys.DARK_MODE] = enabled }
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
}
