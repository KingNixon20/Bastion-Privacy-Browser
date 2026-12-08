package com.example.data.local

import kotlinx.coroutines.flow.Flow

data class OmniboxSuggestion(
    val title: String,
    val url: String,
    val isBookmark: Boolean
)

class BastionRepository(
    private val dao: BastionDao,
    val prefs: PrivacyPreferencesRepository
) {
    val bookmarks: Flow<List<BookmarkEntity>> = dao.observeBookmarks()
    val pinnedBookmarks: Flow<List<BookmarkEntity>> = dao.observePinnedBookmarks()
    val history: Flow<List<HistoryEntity>> = dao.observeHistory()
    val filterRules: Flow<List<FilterRuleEntity>> = dao.observeFilterRules()
    val siteShields: Flow<List<SiteShieldEntity>> = dao.observeAllSiteShields()

    suspend fun seedBuiltInRulesIfNeeded() {
        if (dao.countFilterRules() == 0) {
            dao.insertFilterRules(BuiltInFilterCatalog.defaultRules())
        }
    }

    suspend fun localAutocomplete(query: String): List<OmniboxSuggestion> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val bookmarkHits = dao.searchBookmarks(trimmed).map {
            OmniboxSuggestion(title = it.title, url = it.url, isBookmark = true)
        }
        val historyHits = dao.searchHistory(trimmed)
            .filter { h -> bookmarkHits.none { it.url == h.url } }
            .map { OmniboxSuggestion(title = it.title, url = it.url, isBookmark = false) }
        return (bookmarkHits + historyHits).take(6)
    }

    suspend fun recordVisit(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        dao.insertHistory(
            HistoryEntity(
                title = title.ifBlank { url },
                url = url,
                visitedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun isBookmarked(url: String): Boolean = dao.getBookmarkByUrl(url) != null

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val existing = dao.getBookmarkByUrl(url)
        return if (existing != null) {
            dao.deleteBookmarkById(existing.id)
            false
        } else {
            dao.insertBookmark(
                BookmarkEntity(
                    title = title.ifBlank { url },
                    url = url,
                    isPinned = true
                )
            )
            true
        }
    }

    suspend fun addBookmark(title: String, url: String, pinned: Boolean = true) {
        dao.insertBookmark(BookmarkEntity(title = title.ifBlank { url }, url = url, isPinned = pinned))
    }

    suspend fun toggleBookmarkPinned(bookmark: BookmarkEntity) {
        dao.updateBookmark(bookmark.copy(isPinned = !bookmark.isPinned))
    }

    suspend fun deleteBookmark(id: Long) = dao.deleteBookmarkById(id)

    suspend fun deleteHistoryEntry(id: Long) = dao.deleteHistoryById(id)

    suspend fun upsertSiteShield(shield: SiteShieldEntity) = dao.upsertSiteShield(shield)

    suspend fun addCustomFilterRule(pattern: String, type: FilterRuleType, category: String = "Custom") {
        val cleaned = pattern.trim().lowercase()
        if (cleaned.isNotEmpty()) {
            dao.insertFilterRule(
                FilterRuleEntity(
                    pattern = cleaned,
                    ruleType = type,
                    category = category,
                    isEnabled = true,
                    isBuiltIn = false
                )
            )
        }
    }

    suspend fun setFilterRuleEnabled(id: Long, enabled: Boolean) = dao.setFilterRuleEnabled(id, enabled)

    suspend fun setFilterRulesEnabledByCategory(category: String, enabled: Boolean) =
        dao.setFilterRulesEnabledByCategory(category, enabled)

    suspend fun deleteFilterRule(id: Long) = dao.deleteFilterRuleById(id)

    suspend fun burnLocalDatabase(clearBookmarksToo: Boolean) {
        dao.clearAllHistory()
        dao.clearSiteShields()
        if (clearBookmarksToo) {
            dao.clearAllBookmarks()
        }
    }
}

object BuiltInFilterCatalog {
    fun defaultRules(): List<FilterRuleEntity> {
        val adDomains = listOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "pagead2.googlesyndication.com", "adnxs.com",
            "adsrvr.org", "advertising.com", "amazon-adsystem.com", "taboola.com",
            "outbrain.com", "criteo.com", "pubmatic.com", "rubiconproject.com",
            "openx.net", "casalemedia.com", "moatads.com", "media.net",
            "revcontent.com", "mgid.com", "bidswitch.net", "smartadserver.com",
            "yieldmo.com", "sharethrough.com", "triplelift.com", "33across.com",
            "adform.net", "adroll.com", "zemanta.com", "teads.tv",
            "vungle.com", "unityads.unity3d.com", "applovin.com", "inmobi.com",
            "chartboost.com", "mopub.com", "flurry.com", "smaato.net",
            "buysellads.com", "carbonads.net", "ethicalads.io"
        ).map {
            FilterRuleEntity(
                pattern = it,
                ruleType = FilterRuleType.BLOCK_DOMAIN,
                category = "Ads",
                isEnabled = true,
                isBuiltIn = true
            )
        }

        val trackerDomains = listOf(
            "google-analytics.com", "googletagmanager.com", "analytics.google.com",
            "connect.facebook.net", "pixel.facebook.com", "analytics.tiktok.com",
            "ads-twitter.com", "analytics.twitter.com", "bat.bing.com",
            "hotjar.com", "fullstory.com", "mouseflow.com", "clarity.ms",
            "segment.io", "segment.com", "mixpanel.com", "amplitude.com",
            "heapanalytics.com", "kissmetrics.com", "optimizely.com", "crazyegg.com",
            "newrelic.com", "nr-data.net", "sentry.io", "bugsnag.com",
            "scorecardresearch.com", "quantserve.com", "comscore.com", "chartbeat.com",
            "omtrdc.net", "demdex.net", "bluekai.com", "krxd.net",
            "exelator.com", "eyeota.net", "rlcdn.com", "liveramp.com",
            "branch.io", "appsflyer.com", "adjust.com", "kochava.com",
            "fingerprintjs.com", "fpjs.io", "perimeterx.net", "datadome.co"
        ).map {
            FilterRuleEntity(
                pattern = it,
                ruleType = FilterRuleType.BLOCK_DOMAIN,
                category = "Trackers",
                isEnabled = true,
                isBuiltIn = true
            )
        }

        val substrings = listOf(
            "/pagead/", "/adserver/", "/adbanner", "/adsense/", "/doubleclick/",
            "utm_source=", "/pixel.gif", "/beacon.js", "/telemetry/", "/collect?v=",
            "gtag/js", "fbevents.js", "/prebid", "hb_bidder="
        ).map {
            FilterRuleEntity(
                pattern = it,
                ruleType = FilterRuleType.BLOCK_SUBSTRING,
                category = "Patterns",
                isEnabled = true,
                isBuiltIn = true
            )
        }

        val cosmeticSelectors = listOf(
            ".adsbygoogle", "[id^=\"google_ads_\"]", "[class*=\"ad-banner\"]",
            "[class*=\"sponsored-content\"]", ".taboola-container", ".outbrain-widget",
            "#onetrust-banner-sdk", ".cookie-consent-banner"
        ).map {
            FilterRuleEntity(
                pattern = it,
                ruleType = FilterRuleType.COSMETIC_CSS,
                category = "Cosmetic",
                isEnabled = true,
                isBuiltIn = true
            )
        }

        return adDomains + trackerDomains + substrings + cosmeticSelectors
    }
}
