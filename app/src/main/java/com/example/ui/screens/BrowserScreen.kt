package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserViewModel
import com.example.data.local.RoutingMode
import com.example.privacy.PrivacySearchEngine
import com.example.ui.components.BottomNavBar
import com.example.ui.components.BurnSessionDialog
import com.example.ui.components.PrivacyShieldSheet
import com.example.ui.components.TopAddressBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onOpenTabs: () -> Unit,
    onOpenVault: (Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val pinnedBookmarks by viewModel.pinnedBookmarks.collectAsStateWithLifecycle()
    val allBookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val siteShields by viewModel.siteShields.collectAsStateWithLifecycle()
    val suggestions by viewModel.omniboxSuggestions.collectAsStateWithLifecycle()
    val omniboxNotice by viewModel.omniboxNotice.collectAsStateWithLifecycle()
    val burnNotice by viewModel.burnNotice.collectAsStateWithLifecycle()

    var showShieldSheet by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showBurnDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(burnNotice) {
        val msg = burnNotice
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBurnNotice()
        }
    }

    val activeHost = PrivacySearchEngine.extractHost(activeTab.url)
    val currentSiteShield = siteShields.firstOrNull { it.host.equals(activeHost, ignoreCase = true) }
    val effectiveRoutingMode = activeTab.routingOverride
        ?: currentSiteShield?.useCustomServer?.let { if (it) RoutingMode.CUSTOM_SERVER else RoutingMode.ON_DEVICE }
        ?: prefs.routingMode

    val isBookmarked = !activeTab.isHome && allBookmarks.any { it.url == activeTab.url }

    BackHandler(enabled = !activeTab.isHome) {
        viewModel.goBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAddressBar(
                tab = activeTab,
                effectiveRoutingMode = effectiveRoutingMode,
                suggestions = suggestions,
                onQueryChange = viewModel::updateOmniboxQuery,
                onSubmitInput = viewModel::submitOmnibox,
                onSuggestionClick = { url -> viewModel.navigateToUrl(url) },
                onClearSuggestions = viewModel::clearOmniboxSuggestions,
                onShieldClick = { showShieldSheet = true },
                onReloadOrStopClick = viewModel::reloadOrStop,
                onBurnClick = {
                    if (prefs.instantBurnNoPrompt) {
                        viewModel.burnAllSessionData()
                    } else {
                        showBurnDialog = true
                    }
                }
            )
        },
        bottomBar = {
            BottomNavBar(
                canGoBack = activeTab.canGoBack,
                canGoForward = activeTab.canGoForward,
                isHome = activeTab.isHome,
                tabCount = tabs.size,
                onBackClick = { viewModel.goBack() },
                onForwardClick = { viewModel.goForward() },
                onHomeClick = { viewModel.goHome() },
                onTabsClick = onOpenTabs,
                onMenuClick = { showMenuSheet = true }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(visible = omniboxNotice != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = omniboxNotice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = viewModel::clearOmniboxNotice,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (activeTab.isHome) {
                    VaultHomeContent(
                        prefs = prefs,
                        effectiveRoutingMode = effectiveRoutingMode,
                        pinnedBookmarks = pinnedBookmarks,
                        onOpenUrl = { url -> viewModel.navigateToUrl(url) },
                        onOpenVault = onOpenVault,
                        onOpenSettings = onOpenSettings
                    )
                } else {
                    key(activeTab.id) {
                        AndroidView(
                            factory = { viewModel.obtainWebView(activeTab.id) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    if (showShieldSheet) {
        PrivacyShieldSheet(
            tab = activeTab,
            prefs = prefs,
            siteShield = currentSiteShield,
            onDismiss = { showShieldSheet = false },
            onUpdateSiteShield = viewModel::updateSiteShield,
            onTabRoutingOverride = viewModel::setActiveTabRoutingOverride,
            onOpenSettings = onOpenSettings
        )
    }

    if (showBurnDialog) {
        BurnSessionDialog(
            burnClearsBookmarks = prefs.burnClearsBookmarks,
            onConfirm = {
                showBurnDialog = false
                viewModel.burnAllSessionData()
            },
            onDismiss = { showBurnDialog = false }
        )
    }

    if (showMenuSheet) {
        val menuSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = menuSheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Bastion Controls",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                if (!activeTab.isHome) {
                    MenuActionRow(
                        icon = if (isBookmarked) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                        title = if (isBookmarked) "Remove Local Bookmark" else "Bookmark Page Locally",
                        accent = MaterialTheme.colorScheme.primary,
                        onClick = {
                            viewModel.toggleBookmarkActiveTab()
                            showMenuSheet = false
                        },
                        modifier = Modifier.testTag("menu_bookmark_action")
                    )
                }

                MenuActionRow(
                    icon = if (effectiveRoutingMode == RoutingMode.CUSTOM_SERVER) Icons.Rounded.Shield else Icons.Rounded.Dns,
                    title = if (effectiveRoutingMode == RoutingMode.CUSTOM_SERVER) {
                        "Switch Tab to On-Device Shield"
                    } else {
                        "Route Tab via Custom Server"
                    },
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = {
                        val next = if (effectiveRoutingMode == RoutingMode.CUSTOM_SERVER) {
                            RoutingMode.ON_DEVICE
                        } else {
                            RoutingMode.CUSTOM_SERVER
                        }
                        viewModel.setActiveTabRoutingOverride(next)
                        showMenuSheet = false
                    },
                    modifier = Modifier.testTag("menu_routing_switch")
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )

                MenuActionRow(
                    icon = Icons.Rounded.BookmarkAdded,
                    title = "Bookmarks",
                    onClick = {
                        showMenuSheet = false
                        onOpenVault(0)
                    },
                    modifier = Modifier.testTag("menu_bookmarks")
                )
                MenuActionRow(
                    icon = Icons.Rounded.History,
                    title = "Local History",
                    onClick = {
                        showMenuSheet = false
                        onOpenVault(1)
                    },
                    modifier = Modifier.testTag("menu_history")
                )
                MenuActionRow(
                    icon = Icons.Rounded.FilterList,
                    title = "Ad & Tracker Filter Engine",
                    onClick = {
                        showMenuSheet = false
                        onOpenVault(2)
                    },
                    modifier = Modifier.testTag("menu_filters")
                )
                MenuActionRow(
                    icon = Icons.Rounded.Settings,
                    title = "Privacy, Server & Search Settings",
                    onClick = {
                        showMenuSheet = false
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("menu_settings")
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    modifier = Modifier.padding(vertical = 6.dp)
                )

                MenuActionRow(
                    icon = Icons.Rounded.LocalFireDepartment,
                    title = "Burn Session Data",
                    accent = MaterialTheme.colorScheme.error,
                    onClick = {
                        showMenuSheet = false
                        if (prefs.instantBurnNoPrompt) {
                            viewModel.burnAllSessionData()
                        } else {
                            showBurnDialog = true
                        }
                    },
                    modifier = Modifier.testTag("menu_burn")
                )
            }
        }
    }
}

@Composable
private fun MenuActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (accent == MaterialTheme.colorScheme.error) accent else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
