package com.example

import com.example.data.local.BuiltInFilterCatalog
import com.example.data.local.FilterRuleEntity
import com.example.data.local.FilterRuleType
import com.example.data.local.PrivacyPreferences
import com.example.data.local.SearchEngineOption
import com.example.privacy.AdBlockEngine
import com.example.privacy.OmniboxResolution
import com.example.privacy.PrivacySearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PrivacyEngineTest {

    @Test
    fun adBlockEngine_blocksSubdomainsAndRespectsAllowlist() {
        val engine = AdBlockEngine()
        val rules = BuiltInFilterCatalog.defaultRules() + FilterRuleEntity(
            pattern = "ads.trusted.example",
            ruleType = FilterRuleType.ALLOW_DOMAIN,
            category = "Allow",
            isEnabled = true
        ) + FilterRuleEntity(
            pattern = "trusted.example",
            ruleType = FilterRuleType.BLOCK_DOMAIN,
            category = "Ads",
            isEnabled = true
        )
        engine.updateRules(rules)

        val blocked = engine.evaluate("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "news.example")
        assertNotNull(blocked)

        val allowed = engine.evaluate("https://ads.trusted.example/banner.js", "news.example")
        assertNull(allowed)
    }

    @Test
    fun adBlockEngine_stripsTrackingParametersLocally() {
        val cleaned = AdBlockEngine.stripTrackingQueryParams(
            "https://example.org/article?id=42&utm_source=newsletter&fbclid=12345&page=2"
        )
        assertEquals("https://example.org/article?id=42&page=2", cleaned)
    }

    @Test
    fun privacySearchEngine_upgradesHttpAndRespectsDirectOnly() {
        val prefs = PrivacyPreferences(
            httpsOnlyEnabled = true,
            searchEngine = SearchEngineOption.DIRECT_ONLY
        )

        val upgraded = PrivacySearchEngine.resolveInput("http://example.org/path", prefs)
        assertTrue(upgraded is OmniboxResolution.Navigate)
        assertEquals("https://example.org/path", (upgraded as OmniboxResolution.Navigate).url)

        val localHost = PrivacySearchEngine.resolveInput("http://192.168.1.50:8080", prefs)
        assertTrue(localHost is OmniboxResolution.Navigate)
        assertEquals("http://192.168.1.50:8080", (localHost as OmniboxResolution.Navigate).url)

        val blockedSearch = PrivacySearchEngine.resolveInput("private browser query", prefs)
        assertTrue(blockedSearch is OmniboxResolution.BlockedDirectOnly)
    }
}
