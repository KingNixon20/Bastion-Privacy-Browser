package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.browser.BrowserViewModel
import com.example.browser.ServerTestUiState
import com.example.data.local.RoutingMode
import com.example.data.local.SearchEngineOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: BrowserViewModel,
    onBack: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val testState by viewModel.serverTestState.collectAsStateWithLifecycle()

    var serverUrlInput by remember(prefs.customServerBaseUrl) { mutableStateOf(prefs.customServerBaseUrl) }
    var headerNameInput by remember(prefs.customServerHeaderName) { mutableStateOf(prefs.customServerHeaderName) }
    var headerValueInput by remember(prefs.customServerHeaderValue) { mutableStateOf(prefs.customServerHeaderValue) }
    var customSearchInput by remember(prefs.customSearchUrlTemplate) { mutableStateOf(prefs.customSearchUrlTemplate) }

    LaunchedEffect(Unit) {
        viewModel.resetServerTestState()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
            ) {
                // Section 1: Hybrid Routing Engine
                item {
                    SectionCard(title = "Hybrid Routing Engine") {
                        Text(
                            text = "Choose between local on-device Chromium filtering or routing requests strictly through your own private server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = prefs.routingMode == RoutingMode.ON_DEVICE,
                                onClick = { viewModel.setGlobalRoutingMode(RoutingMode.ON_DEVICE) },
                                label = { Text("On-Device Shield") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("settings_routing_on_device")
                            )
                            FilterChip(
                                selected = prefs.routingMode == RoutingMode.CUSTOM_SERVER,
                                onClick = { viewModel.setGlobalRoutingMode(RoutingMode.CUSTOM_SERVER) },
                                label = { Text("Custom Server") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.secondary
                                ),
                                modifier = Modifier.testTag("settings_routing_custom_server")
                            )
                        }

                        OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            label = { Text("Private Server URL") },
                            placeholder = { Text("https://my-server.local/fetch?url={url}") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_server_url_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = headerNameInput,
                                onValueChange = { headerNameInput = it },
                                label = { Text("Auth Header (optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = headerValueInput,
                                onValueChange = { headerValueInput = it },
                                label = { Text("Token / Value") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    viewModel.saveCustomServerConfig(serverUrlInput, headerNameInput, headerValueInput)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_server_config_button")
                            ) {
                                Text("Save Server")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.saveCustomServerConfig(serverUrlInput, headerNameInput, headerValueInput)
                                    viewModel.testCustomServer(serverUrlInput, headerNameInput, headerValueInput)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("test_server_button")
                            ) {
                                Text("Test Connection")
                            }
                        }

                        when (val state = testState) {
                            ServerTestUiState.Idle -> Unit
                            ServerTestUiState.Testing -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("Probing private endpoint…", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            is ServerTestUiState.Success -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Reachable (HTTP ${state.statusCode} · ${state.latencyMs}ms)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            is ServerTestUiState.Error -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // Section 2: Privacy Search Engine
                item {
                    SectionCard(title = "Zero-Telemetry Search") {
                        Text(
                            text = "Omnibox autocomplete stays 100% offline. Queries only go to your selected search engine when submitted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SearchEngineOption.entries.forEach { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { viewModel.setSearchEngine(option) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(
                                    selected = prefs.searchEngine == option,
                                    onClick = { viewModel.setSearchEngine(option) },
                                    colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(option.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(option.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        if (prefs.searchEngine == SearchEngineOption.CUSTOM_SEARXNG) {
                            OutlinedTextField(
                                value = customSearchInput,
                                onValueChange = {
                                    customSearchInput = it
                                    viewModel.setCustomSearchTemplate(it)
                                },
                                label = { Text("Custom SearXNG URL Template") },
                                placeholder = { Text("https://searx.local/search?q={query}") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Section 3: Hardening & Burn Policy
                item {
                    SectionCard(title = "Hardening & Burn Policy") {
                        SettingsSwitchRow(
                            title = "HTTPS-Only Mode",
                            subtitle = "Automatically upgrade public HTTP requests to HTTPS",
                            checked = prefs.httpsOnlyEnabled,
                            onCheckedChange = viewModel::setHttpsOnly
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Block Ads & Trackers",
                            subtitle = "Intercept known ad/tracker domains & apply cosmetic hiding",
                            checked = prefs.globalBlockAdsTrackers,
                            onCheckedChange = viewModel::setGlobalBlockAdsTrackers
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Block Third-Party Cookies",
                            subtitle = "Deny cross-site cookie storage across all tabs",
                            checked = prefs.globalBlockThirdPartyCookies,
                            onCheckedChange = viewModel::setGlobalBlockThirdPartyCookies
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Anti-Fingerprinting Shims",
                            subtitle = "Signal DNT/GPC and mask hardware & WebGL identifiers",
                            checked = prefs.globalAntiFingerprinting,
                            onCheckedChange = viewModel::setGlobalAntiFingerprinting
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Strip Tracking URL Parameters",
                            subtitle = "Remove utm_*, fbclid, gclid & click IDs locally",
                            checked = prefs.stripTrackingParams,
                            onCheckedChange = viewModel::setStripTrackingParams
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Block JavaScript Globally",
                            subtitle = "Maximum hardening (can be overridden per site)",
                            checked = prefs.globalBlockJavaScript,
                            onCheckedChange = viewModel::setGlobalBlockJavaScript
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Instant Burn (Skip Confirmation)",
                            subtitle = "Immediately wipe all session data on Burn tap",
                            checked = prefs.instantBurnNoPrompt,
                            onCheckedChange = viewModel::setInstantBurnNoPrompt
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        SettingsSwitchRow(
                            title = "Burn Also Wipes Bookmarks",
                            subtitle = "Include local bookmarks when burning session data",
                            checked = prefs.burnClearsBookmarks,
                            onCheckedChange = viewModel::setBurnClearsBookmarks
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)
        )
    }
}
