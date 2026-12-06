package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.privacyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bastion_privacy_prefs"
)

enum class RoutingMode {
    ON_DEVICE,
    CUSTOM_SERVER
}

enum class SearchEngineOption(
    val displayName: String,
    val description: String,
    val searchUrlTemplate: String?
) {
    DUCKDUCKGO_LITE(
        displayName = "DuckDuckGo Lite",
        description = "Lightweight HTML search with no JS tracking",
        searchUrlTemplate = "https://lite.duckduckgo.com/lite/?q={query}"
    ),
    STARTPAGE(
        displayName = "Startpage",
        description = "Private search results without IP logging",
        searchUrlTemplate = "https://www.startpage.com/sp/search?query={query}"
    ),
    BRAVE_SEARCH(
        displayName = "Brave Search",
        description = "Independent index with zero user profiling",
        searchUrlTemplate = "https://search.brave.com/search?q={query}"
    ),
    MOJEEK(
        displayName = "Mojeek",
        description = "Crawler-based no-tracking search engine",
        searchUrlTemplate = "https://www.mojeek.com/search?q={query}"
    ),
    CUSTOM_SEARXNG(
        displayName = "Custom SearXNG / Self-Hosted",
        description = "Route queries strictly to your own search URL",
        searchUrlTemplate = null
    ),
    DIRECT_ONLY(
        displayName = "Direct URLs Only",
        description = "Never send omnibox text to any search engine",
        searchUrlTemplate = null
    )
}

data class PrivacyPreferences(
    val routingMode: RoutingMode = RoutingMode.ON_DEVICE,
    val customServerBaseUrl: String = "",
    val customServerHeaderName: String = "Authorization",
    val customServerHeaderValue: String = "",
    val searchEngine: SearchEngineOption = SearchEngineOption.DUCKDUCKGO_LITE,
    val customSearchUrlTemplate: String = "",
    val httpsOnlyEnabled: Boolean = true,
    val globalBlockAdsTrackers: Boolean = true,
    val globalBlockThirdPartyCookies: Boolean = true,
    val globalAntiFingerprinting: Boolean = true,
    val globalBlockJavaScript: Boolean = false,
    val stripTrackingParams: Boolean = true,
    val instantBurnNoPrompt: Boolean = false,
    val burnClearsBookmarks: Boolean = false,
    val totalAdsBlocked: Long = 0L,
    val totalTrackersBlocked: Long = 0L,
    val totalBytesSavedKb: Long = 0L
)

class PrivacyPreferencesRepository(private val context: Context) {

    private object Keys {
        val ROUTING_MODE = stringPreferencesKey("routing_mode")
        val CUSTOM_SERVER_URL = stringPreferencesKey("custom_server_url")
        val CUSTOM_SERVER_HEADER_NAME = stringPreferencesKey("custom_server_header_name")
        val CUSTOM_SERVER_HEADER_VALUE = stringPreferencesKey("custom_server_header_value")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val CUSTOM_SEARCH_TEMPLATE = stringPreferencesKey("custom_search_template")
        val HTTPS_ONLY = booleanPreferencesKey("https_only")
        val BLOCK_ADS_TRACKERS = booleanPreferencesKey("block_ads_trackers")
        val BLOCK_3P_COOKIES = booleanPreferencesKey("block_3p_cookies")
        val ANTI_FINGERPRINTING = booleanPreferencesKey("anti_fingerprinting")
        val BLOCK_JS = booleanPreferencesKey("block_js")
        val STRIP_TRACKING_PARAMS = booleanPreferencesKey("strip_tracking_params")
        val INSTANT_BURN = booleanPreferencesKey("instant_burn")
        val BURN_CLEARS_BOOKMARKS = booleanPreferencesKey("burn_clears_bookmarks")
        val TOTAL_ADS_BLOCKED = longPreferencesKey("total_ads_blocked")
        val TOTAL_TRACKERS_BLOCKED = longPreferencesKey("total_trackers_blocked")
        val TOTAL_BYTES_SAVED_KB = longPreferencesKey("total_bytes_saved_kb")
    }

    val preferencesFlow: Flow<PrivacyPreferences> = context.privacyDataStore.data.map { prefs ->
        PrivacyPreferences(
            routingMode = prefs[Keys.ROUTING_MODE]?.let {
                runCatching { RoutingMode.valueOf(it) }.getOrNull()
            } ?: RoutingMode.ON_DEVICE,
            customServerBaseUrl = prefs[Keys.CUSTOM_SERVER_URL] ?: "",
            customServerHeaderName = prefs[Keys.CUSTOM_SERVER_HEADER_NAME] ?: "Authorization",
            customServerHeaderValue = prefs[Keys.CUSTOM_SERVER_HEADER_VALUE] ?: "",
            searchEngine = prefs[Keys.SEARCH_ENGINE]?.let {
                runCatching { SearchEngineOption.valueOf(it) }.getOrNull()
            } ?: SearchEngineOption.DUCKDUCKGO_LITE,
            customSearchUrlTemplate = prefs[Keys.CUSTOM_SEARCH_TEMPLATE] ?: "",
            httpsOnlyEnabled = prefs[Keys.HTTPS_ONLY] ?: true,
            globalBlockAdsTrackers = prefs[Keys.BLOCK_ADS_TRACKERS] ?: true,
            globalBlockThirdPartyCookies = prefs[Keys.BLOCK_3P_COOKIES] ?: true,
            globalAntiFingerprinting = prefs[Keys.ANTI_FINGERPRINTING] ?: true,
            globalBlockJavaScript = prefs[Keys.BLOCK_JS] ?: false,
            stripTrackingParams = prefs[Keys.STRIP_TRACKING_PARAMS] ?: true,
            instantBurnNoPrompt = prefs[Keys.INSTANT_BURN] ?: false,
            burnClearsBookmarks = prefs[Keys.BURN_CLEARS_BOOKMARKS] ?: false,
            totalAdsBlocked = prefs[Keys.TOTAL_ADS_BLOCKED] ?: 0L,
            totalTrackersBlocked = prefs[Keys.TOTAL_TRACKERS_BLOCKED] ?: 0L,
            totalBytesSavedKb = prefs[Keys.TOTAL_BYTES_SAVED_KB] ?: 0L
        )
    }

    suspend fun setRoutingMode(mode: RoutingMode) {
        context.privacyDataStore.edit { it[Keys.ROUTING_MODE] = mode.name }
    }

    suspend fun updateCustomServerConfig(baseUrl: String, headerName: String, headerValue: String) {
        context.privacyDataStore.edit {
            it[Keys.CUSTOM_SERVER_URL] = baseUrl.trim()
            it[Keys.CUSTOM_SERVER_HEADER_NAME] = headerName.trim().ifEmpty { "Authorization" }
            it[Keys.CUSTOM_SERVER_HEADER_VALUE] = headerValue.trim()
        }
    }

    suspend fun setSearchEngine(option: SearchEngineOption) {
        context.privacyDataStore.edit { it[Keys.SEARCH_ENGINE] = option.name }
    }

    suspend fun setCustomSearchTemplate(template: String) {
        context.privacyDataStore.edit { it[Keys.CUSTOM_SEARCH_TEMPLATE] = template.trim() }
    }

    suspend fun setHttpsOnly(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.HTTPS_ONLY] = enabled }
    }

    suspend fun setGlobalBlockAdsTrackers(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.BLOCK_ADS_TRACKERS] = enabled }
    }

    suspend fun setGlobalBlockThirdPartyCookies(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.BLOCK_3P_COOKIES] = enabled }
    }

    suspend fun setGlobalAntiFingerprinting(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.ANTI_FINGERPRINTING] = enabled }
    }

    suspend fun setGlobalBlockJavaScript(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.BLOCK_JS] = enabled }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.STRIP_TRACKING_PARAMS] = enabled }
    }

    suspend fun setInstantBurnNoPrompt(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.INSTANT_BURN] = enabled }
    }

    suspend fun setBurnClearsBookmarks(enabled: Boolean) {
        context.privacyDataStore.edit { it[Keys.BURN_CLEARS_BOOKMARKS] = enabled }
    }

    suspend fun recordBlockedHit(isTracker: Boolean, estimatedKbSaved: Long = 24L) {
        context.privacyDataStore.edit { prefs ->
            if (isTracker) {
                prefs[Keys.TOTAL_TRACKERS_BLOCKED] = (prefs[Keys.TOTAL_TRACKERS_BLOCKED] ?: 0L) + 1L
            } else {
                prefs[Keys.TOTAL_ADS_BLOCKED] = (prefs[Keys.TOTAL_ADS_BLOCKED] ?: 0L) + 1L
            }
            prefs[Keys.TOTAL_BYTES_SAVED_KB] = (prefs[Keys.TOTAL_BYTES_SAVED_KB] ?: 0L) + estimatedKbSaved
        }
    }

    suspend fun resetStats() {
        context.privacyDataStore.edit { prefs ->
            prefs[Keys.TOTAL_ADS_BLOCKED] = 0L
            prefs[Keys.TOTAL_TRACKERS_BLOCKED] = 0L
            prefs[Keys.TOTAL_BYTES_SAVED_KB] = 0L
        }
    }
}
