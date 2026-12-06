package com.example.privacy

import android.net.Uri
import com.example.data.local.FilterRuleEntity
import com.example.data.local.FilterRuleType
import java.util.concurrent.atomic.AtomicReference

data class BlockMatch(
    val requestHost: String,
    val matchedRule: String,
    val category: String,
    val isTracker: Boolean
)

private data class CompiledRules(
    val allowDomains: Set<String> = emptySet(),
    val blockDomains: Map<String, String> = emptyMap(), // domain -> category
    val blockSubstrings: List<Pair<String, String>> = emptyList(), // pattern -> category
    val cosmeticSelectors: List<String> = emptyList()
)

class AdBlockEngine {

    private val compiledRef = AtomicReference(CompiledRules())

    fun updateRules(rules: List<FilterRuleEntity>) {
        val allow = HashSet<String>()
        val blockDom = HashMap<String, String>()
        val blockSub = ArrayList<Pair<String, String>>()
        val cosmetic = ArrayList<String>()

        for (rule in rules) {
            if (!rule.isEnabled) continue
            val pat = rule.pattern.trim()
            if (pat.isEmpty()) continue
            when (rule.ruleType) {
                FilterRuleType.ALLOW_DOMAIN -> allow.add(pat.lowercase())
                FilterRuleType.BLOCK_DOMAIN -> blockDom[pat.lowercase()] = rule.category
                FilterRuleType.BLOCK_SUBSTRING -> blockSub.add(pat.lowercase() to rule.category)
                FilterRuleType.COSMETIC_CSS -> cosmetic.add(pat)
            }
        }
        compiledRef.set(CompiledRules(allow, blockDom, blockSub, cosmetic))
    }

    fun evaluate(requestUrl: String, pageHost: String?): BlockMatch? {
        val rules = compiledRef.get()
        val parsed = runCatching { Uri.parse(requestUrl) }.getOrNull()
        val host = parsed?.host?.lowercase()?.trimEnd('.') ?: ""
        val lowerUrl = requestUrl.lowercase()

        if (host.isNotEmpty()) {
            // Whitelist check
            if (matchesDomainSet(host, rules.allowDomains) != null) {
                return null
            }
            // Don't block main page host itself unless explicitly in domain blocklist?
            // Still allow blocking if explicitly listed in blockDomains (e.g. direct ad domain click),
            // except avoid blocking user's own page host if it matches allowlist.
            val matchedBlockDomain = matchesDomainMap(host, rules.blockDomains)
            if (matchedBlockDomain != null) {
                val (domain, category) = matchedBlockDomain
                return BlockMatch(
                    requestHost = host,
                    matchedRule = domain,
                    category = category,
                    isTracker = category.equals("Trackers", ignoreCase = true)
                )
            }
        }

        // Substring check (only on subresources or explicit query/path trackers when host != pageHost or always)
        for ((pattern, category) in rules.blockSubstrings) {
            if (lowerUrl.contains(pattern)) {
                val displayHost = host.ifEmpty { pageHost ?: "subresource" }
                return BlockMatch(
                    requestHost = displayHost,
                    matchedRule = pattern,
                    category = category,
                    isTracker = pattern.contains("utm_") || pattern.contains("pixel") ||
                        pattern.contains("beacon") || pattern.contains("telemetry") ||
                        pattern.contains("gtag") || pattern.contains("fbevents")
                )
            }
        }

        return null
    }

    fun buildCosmeticCssScript(): String {
        val selectors = compiledRef.get().cosmeticSelectors
        if (selectors.isEmpty()) return ""
        val combined = selectors.joinToString(",") { it.replace("'", "\\'") }
        return """
            (function() {
                try {
                    if (document.getElementById('bastion-cosmetic-style')) return;
                    var style = document.createElement('style');
                    style.id = 'bastion-cosmetic-style';
                    style.textContent = '$combined { display: none !important; visibility: hidden !important; height: 0 !important; }';
                    (document.head || document.documentElement).appendChild(style);
                } catch (e) {}
            })();
        """.trimIndent()
    }

    private fun matchesDomainSet(host: String, set: Set<String>): String? {
        if (set.isEmpty()) return null
        var current = host
        while (current.isNotEmpty()) {
            if (set.contains(current)) return current
            val dot = current.indexOf('.')
            if (dot < 0) break
            current = current.substring(dot + 1)
        }
        return null
    }

    private fun matchesDomainMap(host: String, map: Map<String, String>): Pair<String, String>? {
        if (map.isEmpty()) return null
        var current = host
        while (current.isNotEmpty()) {
            val cat = map[current]
            if (cat != null) return current to cat
            val dot = current.indexOf('.')
            if (dot < 0) break
            current = current.substring(dot + 1)
        }
        return null
    }

    companion object {
        private val TRACKING_QUERY_PARAMS = setOf(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "utm_id", "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid",
            "igshid", "_hsenc", "_hsmi", "yclid", "wickedid", "rb_clickid"
        )

        fun stripTrackingQueryParams(rawUrl: String): String {
            val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
            val queryNames = runCatching { uri.queryParameterNames }.getOrNull() ?: return rawUrl
            if (queryNames.isEmpty() || queryNames.none { it.lowercase() in TRACKING_QUERY_PARAMS }) {
                return rawUrl
            }
            val builder = uri.buildUpon().clearQuery()
            for (name in queryNames) {
                if (name.lowercase() !in TRACKING_QUERY_PARAMS) {
                    for (value in uri.getQueryParameters(name)) {
                        builder.appendQueryParameter(name, value)
                    }
                }
            }
            return builder.build().toString()
        }
    }
}
