package com.example.data

import android.content.Context

data class GlobalUserSearchPage(
    val users: List<PublicProfile>,
    val lastCursorUserId: String?,
    val hasMore: Boolean
)

/**
 * Paginated global user search helper + persistent recent search history store.
 * Queries Firestore `publicProfiles` with strict page limits (never downloading the full user DB)
 * and keeps recent searches stored locally per device.
 */
object GlobalUserSearchStore {
    private const val PREFS_NAME = "lala_global_user_search_prefs"
    private const val KEY_RECENT_QUERIES = "recent_queries_csv"
    private const val MAX_RECENT_QUERIES = 10

    suspend fun searchUsersPaginated(
        context: Context,
        query: String,
        pageSize: Int = 20,
        lastCursorUserId: String? = null
    ): Result<GlobalUserSearchPage> {
        return SocialEconomyRepository(context.applicationContext)
            .searchAllRegisteredUsersPaginated(
                rawQuery = query,
                pageSize = pageSize,
                lastUserId = lastCursorUserId
            )
    }

    /**
     * Scores a [PublicProfile] against a user search query so exact numeric Lala ID matches
     * (including formats like "20052849", "ID:20052849", "#20052849", "2005 2849") always rank #1.
     */
    fun scorePublicProfile(profile: PublicProfile, rawQuery: String): Int {
        val parsed = CeoAdminEconomyEngine.normalizeQuery(rawQuery)
        if (parsed.lower.isEmpty() && parsed.digitsOnly.isEmpty()) return 0

        val uid = CeoAdminEconomyEngine.cleanSearchText(profile.userId.ifBlank { profile.id }).lowercase()
        val rawId = CeoAdminEconomyEngine.normalizeLalaIdValue(profile.lalaId)
        val idDigits = rawId.filter { it in '0'..'9' }
        val name = CeoAdminEconomyEngine.cleanSearchText(profile.displayName).lowercase()
        val country = CeoAdminEconomyEngine.cleanSearchText(profile.countryName.orEmpty()).lowercase()
        val countryCode = CeoAdminEconomyEngine.cleanSearchText(profile.countryCode.orEmpty()).lowercase()

        return when {
            rawId.isNotEmpty() && rawId == parsed.strippedId -> 100
            parsed.digitsOnly.isNotEmpty() && (rawId == parsed.digitsOnly || idDigits == parsed.digitsOnly) -> 99
            uid.isNotEmpty() && (uid == parsed.lower || uid == parsed.strippedId) -> 97
            rawId.isNotEmpty() && parsed.strippedId.length >= 2 && rawId.startsWith(parsed.strippedId) -> 92
            parsed.digitsOnly.length >= 2 && (rawId.startsWith(parsed.digitsOnly) || idDigits.startsWith(parsed.digitsOnly)) -> 90
            name.isNotEmpty() && name == parsed.lower -> 86
            rawId.isNotEmpty() && parsed.strippedId.length >= 2 && rawId.contains(parsed.strippedId) -> 82
            parsed.digitsOnly.length >= 2 && (rawId.contains(parsed.digitsOnly) || idDigits.contains(parsed.digitsOnly)) -> 80
            name.isNotEmpty() && name.startsWith(parsed.lower) -> 76
            name.isNotEmpty() && name.contains(parsed.lower) -> 70
            parsed.lower.length >= 2 && (country.startsWith(parsed.lower) || countryCode == parsed.lower) -> 60
            uid.isNotEmpty() && parsed.lower.length >= 4 && uid.contains(parsed.lower) -> 55
            else -> 0
        }
    }

    /**
     * Filters and sorts [profiles] by relevance to [rawQuery], putting exact Lala ID matches first.
     */
    fun rankPublicProfilesByQuery(
        profiles: List<PublicProfile>,
        rawQuery: String
    ): List<PublicProfile> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return profiles
        return profiles
            .distinctBy { it.userId.ifBlank { it.id } }
            .mapNotNull { profile ->
                val score = scorePublicProfile(profile, trimmed)
                if (score > 0) profile to score else null
            }
            .sortedWith(
                compareByDescending<Pair<PublicProfile, Int>> { it.second }
                    .thenByDescending { it.first.online }
                    .thenByDescending { it.first.userLevel }
                    .thenBy { it.first.displayName.lowercase() }
            )
            .map { it.first }
    }

    /**
     * Real-time single-user resolver for coin transfer & direct send inputs.
     * Prioritizes exact numeric Lala ID match, then UID match, then best prefix/name match.
     */
    suspend fun findBestUserByIdOrQuery(
        context: Context,
        rawQuery: String
    ): PublicProfile? {
        val parsed = CeoAdminEconomyEngine.normalizeQuery(rawQuery)
        if (parsed.lower.isEmpty() && parsed.digitsOnly.isEmpty()) return null
        val page = searchUsersPaginated(
            context = context.applicationContext,
            query = rawQuery,
            pageSize = 10
        ).getOrNull() ?: return null
        val ranked = rankPublicProfilesByQuery(page.users, rawQuery)
        return ranked.firstOrNull() ?: page.users.firstOrNull()
    }

    fun loadRecentSearches(context: Context): List<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENT_QUERIES, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split("\u001F").map { it.trim() }.filter { it.isNotBlank() }.take(MAX_RECENT_QUERIES)
    }

    fun saveRecentSearch(context: Context, rawQuery: String): List<String> {
        val cleaned = rawQuery.trim().replace("\u001F", " ").take(48)
        if (cleaned.isBlank()) return loadRecentSearches(context)
        val current = loadRecentSearches(context)
            .filterNot { it.equals(cleaned, ignoreCase = true) }
        val updated = (listOf(cleaned) + current).take(MAX_RECENT_QUERIES)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT_QUERIES, updated.joinToString("\u001F"))
            .apply()
        return updated
    }

    fun clearRecentSearches(context: Context): List<String> {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_RECENT_QUERIES)
            .apply()
        return emptyList()
    }

    fun buildSuggestions(
        rawQuery: String,
        recentSearches: List<String>,
        localProfiles: List<PublicProfile>
    ): List<String> {
        val q = rawQuery.trim()
        if (q.isEmpty()) return emptyList()
        val suggestions = linkedSetOf<String>()
        recentSearches
            .filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
            .take(3)
            .forEach { suggestions.add(it) }
        localProfiles.forEach { p ->
            if (suggestions.size >= 6) return@forEach
            if (p.displayName.contains(q, ignoreCase = true) && !p.displayName.equals(q, ignoreCase = true)) {
                suggestions.add(p.displayName)
            } else if (p.lalaId.contains(q, ignoreCase = true) && p.lalaId != q) {
                suggestions.add(p.lalaId)
            }
        }
        return suggestions.take(6)
    }
}
