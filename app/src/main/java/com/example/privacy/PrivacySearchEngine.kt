package com.example.privacy

import android.net.Uri
import com.example.data.local.PrivacyPreferences
import com.example.data.local.SearchEngineOption

sealed class OmniboxResolution {
    data class Navigate(val url: String) : OmniboxResolution()
    data class BlockedDirectOnly(val message: String) : OmniboxResolution()
}

object PrivacySearchEngine {

    private val DOMAIN_OR_IP_REGEX = Regex(
        "^(localhost|(\\d{1,3}\\.){3}\\d{1,3}|([a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,})(:\\d+)?(/.*)?$"
    )

    fun resolveInput(rawInput: String, prefs: PrivacyPreferences): OmniboxResolution {
        val input = rawInput.trim()
        if (input.isEmpty()) return OmniboxResolution.BlockedDirectOnly("Enter a URL or search query.")

        val isExplicitScheme = input.startsWith("https://", ignoreCase = true) ||
            input.startsWith("http://", ignoreCase = true) ||
            input.startsWith("about:", ignoreCase = true)

        val looksLikeHost = !input.contains(' ') && DOMAIN_OR_IP_REGEX.matches(input)

        if (isExplicitScheme || looksLikeHost) {
            var candidate = if (isExplicitScheme) input else "https://$input"
            if (prefs.httpsOnlyEnabled && candidate.startsWith("http://", ignoreCase = true)) {
                val host = runCatching { Uri.parse(candidate).host?.lowercase() }.getOrNull() ?: ""
                if (!isLocalOrPrivateHost(host)) {
                    candidate = "https://" + candidate.substringAfter("://")
                }
            }
            if (prefs.stripTrackingParams) {
                candidate = AdBlockEngine.stripTrackingQueryParams(candidate)
            }
            return OmniboxResolution.Navigate(candidate)
        }

        // Otherwise treat as search query
        val encodedQuery = Uri.encode(input)
        return when (prefs.searchEngine) {
            SearchEngineOption.DIRECT_ONLY -> {
                OmniboxResolution.BlockedDirectOnly(
                    "Search is disabled (Direct URLs Only mode). Enter a full URL or select a privacy search engine in Settings."
                )
            }
            SearchEngineOption.CUSTOM_SEARXNG -> {
                val template = prefs.customSearchUrlTemplate.trim()
                if (template.isEmpty() || (!template.startsWith("https://") && !template.startsWith("http://"))) {
                    OmniboxResolution.BlockedDirectOnly(
                        "Custom SearXNG URL is not configured. Set your search endpoint in Settings."
                    )
                } else {
                    val finalUrl = if (template.contains("{query}")) {
                        template.replace("{query}", encodedQuery)
                    } else if (template.contains("?")) {
                        "$template&q=$encodedQuery"
                    } else {
                        "$template?q=$encodedQuery"
                    }
                    OmniboxResolution.Navigate(finalUrl)
                }
            }
            else -> {
                val template = prefs.searchEngine.searchUrlTemplate
                    ?: return OmniboxResolution.BlockedDirectOnly("No search template available.")
                OmniboxResolution.Navigate(template.replace("{query}", encodedQuery))
            }
        }
    }

    fun isLocalOrPrivateHost(host: String): Boolean {
        return host == "localhost" ||
            host == "127.0.0.1" ||
            host == "10.0.2.2" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            host.endsWith(".local")
    }

    fun extractHost(url: String): String {
        return runCatching { Uri.parse(url).host?.lowercase()?.trimEnd('.') }.getOrNull().orEmpty()
    }
}
