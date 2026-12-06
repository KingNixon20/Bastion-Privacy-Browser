package com.example.browser

import com.example.data.local.RoutingMode
import java.util.UUID

data class BlockedHit(
    val host: String,
    val matchedRule: String,
    val category: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class TabSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Bastion Vault",
    val url: String = "",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecureHttps: Boolean = true,
    val routingOverride: RoutingMode? = null,
    val blockedHits: List<BlockedHit> = emptyList(),
    val errorMessage: String? = null
) {
    val isHome: Boolean get() = url.isBlank()
}
