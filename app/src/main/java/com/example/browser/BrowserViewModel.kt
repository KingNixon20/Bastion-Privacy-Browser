package com.example.browser

import android.app.Application
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BastionDatabase
import com.example.data.local.BastionRepository
import com.example.data.local.BookmarkEntity
import com.example.data.local.FilterRuleEntity
import com.example.data.local.FilterRuleType
import com.example.data.local.HistoryEntity
import com.example.data.local.OmniboxSuggestion
import com.example.data.local.PrivacyPreferences
import com.example.data.local.PrivacyPreferencesRepository
import com.example.data.local.RoutingMode
import com.example.data.local.SearchEngineOption
import com.example.data.local.SiteShieldEntity
import com.example.privacy.AdBlockEngine
import com.example.privacy.BlockMatch
import com.example.privacy.HybridRouter
import com.example.privacy.OmniboxResolution
import com.example.privacy.PrivacySearchEngine
import com.example.privacy.ServerCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class ServerTestUiState {
    data object Idle : ServerTestUiState()
    data object Testing : ServerTestUiState()
    data class Success(val statusCode: Int, val latencyMs: Long) : ServerTestUiState()
    data class Error(val message: String) : ServerTestUiState()
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val database = BastionDatabase.getInstance(application)
    private val prefsRepo = PrivacyPreferencesRepository(application)
    private val repository = BastionRepository(database.bastionDao(), prefsRepo)
    private val adBlockEngine = AdBlockEngine()
    private val hybridRouter = HybridRouter()

    private val initialTab = TabSession()
    private val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<TabSession>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val preferences: StateFlow<PrivacyPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = PrivacyPreferences()
    )

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val pinnedBookmarks: StateFlow<List<BookmarkEntity>> = repository.pinnedBookmarks.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val history: StateFlow<List<HistoryEntity>> = repository.history.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val filterRules: StateFlow<List<FilterRuleEntity>> = repository.filterRules.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val siteShields: StateFlow<List<SiteShieldEntity>> = repository.siteShields.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val activeTab: StateFlow<TabSession> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.first()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = initialTab
    )

    private val _omniboxSuggestions = MutableStateFlow<List<OmniboxSuggestion>>(emptyList())
    val omniboxSuggestions: StateFlow<List<OmniboxSuggestion>> = _omniboxSuggestions.asStateFlow()

    private val _omniboxNotice = MutableStateFlow<String?>(null)
    val omniboxNotice: StateFlow<String?> = _omniboxNotice.asStateFlow()

    private val _burnNotice = MutableStateFlow<String?>(null)
    val burnNotice: StateFlow<String?> = _burnNotice.asStateFlow()

    private val _serverTestState = MutableStateFlow<ServerTestUiState>(ServerTestUiState.Idle)
    val serverTestState: StateFlow<ServerTestUiState> = _serverTestState.asStateFlow()

    private var autocompleteJob: Job? = null

    private val webViewManager: BrowserWebViewManager = BrowserWebViewManager(
        appContext = application,
        adBlockEngine = adBlockEngine,
        hybridRouter = hybridRouter,
        callbacks = object : WebViewCallbacks {
            override fun getPreferences(): PrivacyPreferences = preferences.value

            override fun getSiteShield(host: String): SiteShieldEntity? =
                siteShields.value.firstOrNull { it.host.equals(host, ignoreCase = true) }

            override fun getTabRoutingOverride(tabId: String): RoutingMode? =
                _tabs.value.firstOrNull { it.id == tabId }?.routingOverride

            override fun onPageStarted(tabId: String, url: String) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab ->
                        tab.copy(
                            url = url,
                            isLoading = true,
                            progress = 12,
                            isSecureHttps = url.startsWith("https://", ignoreCase = true),
                            blockedHits = emptyList(),
                            errorMessage = null
                        )
                    }
                }
            }

            override fun onPageFinished(
                tabId: String,
                url: String,
                title: String,
                canGoBack: Boolean,
                canGoForward: Boolean
            ) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab ->
                        tab.copy(
                            url = url,
                            title = title,
                            isLoading = false,
                            progress = 100,
                            canGoBack = canGoBack,
                            canGoForward = canGoForward,
                            isSecureHttps = url.startsWith("https://", ignoreCase = true)
                        )
                    }
                    repository.recordVisit(title, url)
                }
            }

            override fun onProgressChanged(tabId: String, progress: Int) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab ->
                        tab.copy(progress = progress, isLoading = progress < 100)
                    }
                }
            }

            override fun onTitleChanged(tabId: String, title: String) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab -> tab.copy(title = title) }
                }
            }

            override fun onNavigationStateChanged(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab ->
                        tab.copy(canGoBack = canGoBack, canGoForward = canGoForward)
                    }
                }
            }

            override fun onResourceBlocked(tabId: String, match: BlockMatch) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab ->
                        val updated = (listOf(
                            BlockedHit(
                                host = match.requestHost,
                                matchedRule = match.matchedRule,
                                category = match.category
                            )
                        ) + tab.blockedHits).take(80)
                        tab.copy(blockedHits = updated)
                    }
                    prefsRepo.recordBlockedHit(isTracker = match.isTracker)
                }
            }

            override fun onPageError(tabId: String, description: String) {
                viewModelScope.launch(Dispatchers.Main) {
                    updateTab(tabId) { tab ->
                        tab.copy(isLoading = false, errorMessage = description)
                    }
                }
            }
        }
    )

    init {
        viewModelScope.launch {
            repository.seedBuiltInRulesIfNeeded()
        }
        viewModelScope.launch {
            repository.filterRules.collect { rules ->
                adBlockEngine.updateRules(rules)
            }
        }
    }

    fun obtainWebView(tabId: String): WebView = webViewManager.getOrCreateWebView(tabId)

    fun updateOmniboxQuery(query: String) {
        autocompleteJob?.cancel()
        if (query.trim().isEmpty()) {
            _omniboxSuggestions.value = emptyList()
            return
        }
        autocompleteJob = viewModelScope.launch {
            _omniboxSuggestions.value = repository.localAutocomplete(query)
        }
    }

    fun clearOmniboxSuggestions() {
        _omniboxSuggestions.value = emptyList()
    }

    fun clearOmniboxNotice() {
        _omniboxNotice.value = null
    }

    fun clearBurnNotice() {
        _burnNotice.value = null
    }

    fun submitOmnibox(rawInput: String) {
        _omniboxSuggestions.value = emptyList()
        when (val resolution = PrivacySearchEngine.resolveInput(rawInput, preferences.value)) {
            is OmniboxResolution.Navigate -> {
                _omniboxNotice.value = null
                navigateToUrl(resolution.url)
            }
            is OmniboxResolution.BlockedDirectOnly -> {
                _omniboxNotice.value = resolution.message
            }
        }
    }

    fun navigateToUrl(url: String, inNewTab: Boolean = false) {
        val targetTabId = if (inNewTab) {
            val newTab = TabSession(url = url, title = url, isLoading = true)
            _tabs.update { it + newTab }
            _activeTabId.value = newTab.id
            newTab.id
        } else {
            _activeTabId.value
        }

        updateTab(targetTabId) {
            it.copy(
                url = url,
                title = PrivacySearchEngine.extractHost(url).ifBlank { url },
                isLoading = true,
                progress = 10,
                isSecureHttps = url.startsWith("https://", ignoreCase = true),
                errorMessage = null
            )
        }
        webViewManager.loadUrl(targetTabId, url)
    }

    fun goHome() {
        val id = _activeTabId.value
        webViewManager.stopLoading(id)
        updateTab(id) {
            it.copy(
                url = "",
                title = "Bastion Vault",
                isLoading = false,
                progress = 0,
                blockedHits = emptyList(),
                errorMessage = null
            )
        }
    }

    fun goBack(): Boolean {
        val tab = activeTab.value
        if (tab.isHome) return false
        return if (webViewManager.goBack(tab.id)) {
            true
        } else {
            goHome()
            true
        }
    }

    fun goForward() {
        webViewManager.goForward(_activeTabId.value)
    }

    fun reloadOrStop() {
        val tab = activeTab.value
        if (tab.isHome) return
        if (tab.isLoading) {
            webViewManager.stopLoading(tab.id)
            updateTab(tab.id) { it.copy(isLoading = false) }
        } else {
            webViewManager.reload(tab.id)
        }
    }

    fun createNewTab(openUrl: String = "") {
        val newTab = TabSession(url = openUrl, title = if (openUrl.isBlank()) "Bastion Vault" else openUrl)
        _tabs.update { it + newTab }
        _activeTabId.value = newTab.id
        if (openUrl.isNotBlank()) {
            webViewManager.loadUrl(newTab.id, openUrl)
        }
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        val current = _tabs.value
        webViewManager.destroyTab(tabId)
        if (current.size <= 1) {
            val fresh = TabSession()
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
            return
        }
        val remaining = current.filterNot { it.id == tabId }
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            _activeTabId.value = remaining.last().id
        }
    }

    fun closeAllTabs() {
        _tabs.value.forEach { webViewManager.destroyTab(it.id) }
        val fresh = TabSession()
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
    }

    fun toggleBookmarkActiveTab() {
        val tab = activeTab.value
        if (tab.isHome) return
        viewModelScope.launch {
            repository.toggleBookmark(tab.title, tab.url)
        }
    }

    fun addBookmark(title: String, url: String) {
        viewModelScope.launch {
            repository.addBookmark(title, url)
        }
    }

    fun toggleBookmarkPinned(bookmark: BookmarkEntity) {
        viewModelScope.launch { repository.toggleBookmarkPinned(bookmark) }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { repository.deleteHistoryEntry(id) }
    }

    fun addCustomFilterRule(pattern: String, type: FilterRuleType) {
        viewModelScope.launch { repository.addCustomFilterRule(pattern, type) }
    }

    fun setFilterRuleEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setFilterRuleEnabled(id, enabled) }
    }

    fun setFilterRulesEnabledByCategory(category: String, enabled: Boolean) {
        viewModelScope.launch { repository.setFilterRulesEnabledByCategory(category, enabled) }
    }

    fun deleteFilterRule(id: Long) {
        viewModelScope.launch { repository.deleteFilterRule(id) }
    }

    fun updateSiteShield(host: String, updater: (SiteShieldEntity) -> SiteShieldEntity) {
        if (host.isBlank()) return
        viewModelScope.launch {
            val prefs = preferences.value
            val current = siteShields.value.firstOrNull { it.host.equals(host, ignoreCase = true) }
                ?: SiteShieldEntity(
                    host = host,
                    shieldsEnabled = true,
                    blockAdsTrackers = prefs.globalBlockAdsTrackers,
                    blockScripts = prefs.globalBlockJavaScript,
                    blockThirdPartyCookies = prefs.globalBlockThirdPartyCookies,
                    antiFingerprinting = prefs.globalAntiFingerprinting
                )
            repository.upsertSiteShield(updater(current))
            val tab = activeTab.value
            if (!tab.isHome && PrivacySearchEngine.extractHost(tab.url).equals(host, ignoreCase = true)) {
                webViewManager.reload(tab.id)
            }
        }
    }

    fun setActiveTabRoutingOverride(mode: RoutingMode?) {
        val id = _activeTabId.value
        updateTab(id) { it.copy(routingOverride = mode) }
        if (!activeTab.value.isHome) {
            webViewManager.reload(id)
        }
    }

    fun setGlobalRoutingMode(mode: RoutingMode) {
        viewModelScope.launch { prefsRepo.setRoutingMode(mode) }
    }

    fun saveCustomServerConfig(baseUrl: String, headerName: String, headerValue: String) {
        viewModelScope.launch {
            prefsRepo.updateCustomServerConfig(baseUrl, headerName, headerValue)
        }
    }

    fun testCustomServer(baseUrl: String, headerName: String, headerValue: String) {
        _serverTestState.value = ServerTestUiState.Testing
        viewModelScope.launch {
            when (val result = hybridRouter.testCustomServerConnection(baseUrl, headerName, headerValue)) {
                is ServerCheckResult.Success -> {
                    _serverTestState.value = ServerTestUiState.Success(result.statusCode, result.latencyMs)
                }
                is ServerCheckResult.Failure -> {
                    _serverTestState.value = ServerTestUiState.Error(result.message)
                }
            }
        }
    }

    fun resetServerTestState() {
        _serverTestState.value = ServerTestUiState.Idle
    }

    fun setSearchEngine(option: SearchEngineOption) {
        viewModelScope.launch { prefsRepo.setSearchEngine(option) }
    }

    fun setCustomSearchTemplate(template: String) {
        viewModelScope.launch { prefsRepo.setCustomSearchTemplate(template) }
    }

    fun setHttpsOnly(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHttpsOnly(enabled) }
    }

    fun setGlobalBlockAdsTrackers(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlobalBlockAdsTrackers(enabled) }
    }

    fun setGlobalBlockThirdPartyCookies(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlobalBlockThirdPartyCookies(enabled) }
    }

    fun setGlobalAntiFingerprinting(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlobalAntiFingerprinting(enabled) }
    }

    fun setGlobalBlockJavaScript(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setGlobalBlockJavaScript(enabled) }
    }

    fun setStripTrackingParams(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setStripTrackingParams(enabled) }
    }

    fun setInstantBurnNoPrompt(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setInstantBurnNoPrompt(enabled) }
    }

    fun setBurnClearsBookmarks(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBurnClearsBookmarks(enabled) }
    }

    fun burnAllSessionData() {
        webViewManager.burnAllWebViews()
        val fresh = TabSession()
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
        _omniboxSuggestions.value = emptyList()
        _omniboxNotice.value = null

        viewModelScope.launch {
            repository.burnLocalDatabase(clearBookmarksToo = preferences.value.burnClearsBookmarks)
            _burnNotice.value = "Session burned. Zero traces left."
        }
    }

    private fun updateTab(tabId: String, transform: (TabSession) -> TabSession) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) transform(it) else it }
        }
    }

    override fun onCleared() {
        super.onCleared()
        _tabs.value.forEach { webViewManager.destroyTab(it.id) }
    }
}
