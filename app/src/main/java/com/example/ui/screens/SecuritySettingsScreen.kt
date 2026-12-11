package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ThemeMode
import com.example.model.DohProvider
import com.example.model.TunnelProtocol
import com.example.ui.MainUiState
import com.example.ui.theme.MonoLabelStyle
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(
    uiState: MainUiState,
    onSelectProtocol: (TunnelProtocol) -> Unit,
    onSelectDohProvider: (DohProvider) -> Unit,
    onUpdateCustomDohUrl: (String) -> Unit,
    onToggleIpv6Guard: (Boolean) -> Unit,
    onToggleAutoMtu: (Boolean) -> Unit,
    onChangeCustomMtu: (Int) -> Unit,
    onToggleAppBypass: (String) -> Unit,
    onOpenSystemVpnSettings: () -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = uiState.isPersian
    var appSearchQuery by remember { mutableStateOf("") }
    var customDohDraft by remember(uiState.settings.customDohUrl) {
        mutableStateOf(uiState.settings.customDohUrl)
    }

    val filteredApps = remember(uiState.installedApps, appSearchQuery) {
        if (appSearchQuery.isBlank()) {
            uiState.installedApps.take(40)
        } else {
            uiState.installedApps.filter {
                it.appName.contains(appSearchQuery, ignoreCase = true) ||
                    it.packageName.contains(appSearchQuery, ignoreCase = true)
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Language & Theme Bar
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (isFa) "زبان و ظاهر برنامه" else "Language & Appearance",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = isFa,
                                onClick = { onSetLanguage("fa") },
                                label = { Text("فارسی (RTL)") },
                                modifier = Modifier.testTag("lang_fa_chip")
                            )
                            FilterChip(
                                selected = !isFa,
                                onClick = { onSetLanguage("en") },
                                label = { Text("English (LTR)") },
                                modifier = Modifier.testTag("lang_en_chip")
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = uiState.settings.themeMode == mode,
                                        onClick = { onSetThemeMode(mode) },
                                        label = {
                                            Text(
                                                when (mode) {
                                                    ThemeMode.DARK -> if (isFa) "تاریک" else "Dark"
                                                    ThemeMode.LIGHT -> if (isFa) "روشن" else "Light"
                                                    ThemeMode.SYSTEM -> if (isFa) "سیستم" else "System"
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tunnel Protocol Selector
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.VpnLock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (isFa) "موتور و پروتکل تونل" else "Tunnel Protocol Engine",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        TunnelProtocol.entries.forEach { proto ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectProtocol(proto) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = uiState.activeProtocol == proto,
                                    onClick = { onSelectProtocol(proto) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = if (isFa) proto.displayFa else proto.displayEn,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = proto.badge,
                                        style = MonoLabelStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Encrypted DNS (DoH) Upstream
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (isFa) "سرویس DNS رمزنگاری‌شده (DoH)" else "Encrypted DNS (DoH) Upstream",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        DohProvider.entries.forEach { provider ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectDohProvider(provider) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = uiState.activeDohProvider == provider,
                                    onClick = { onSelectDohProvider(provider) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = if (isFa) provider.titleFa else provider.titleEn,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = provider.url,
                                        style = MonoLabelStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (uiState.activeDohProvider == DohProvider.CUSTOM) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customDohDraft,
                                    onValueChange = { customDohDraft = it },
                                    label = { Text("https://.../dns-query") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    onClick = { onUpdateCustomDohUrl(customDohDraft) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(if (isFa) "ثبت" else "Save")
                                }
                            }
                        }
                    }
                }
            }

            // Anti-DPI MTU, IPv6 Leak Guard & OS Kill Switch
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (isFa) "ضد-DPI و کنترل نشت" else "Anti-DPI MTU & Leak Guard",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isFa) "محافظت در برابر نشت IPv6" else "IPv6 DNS Leak Protection",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = if (isFa) "ایجاد مسیر ایزوله IPv6 درون تونل" else "Routes IPv6 DNS inside encrypted TUN",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = uiState.settings.ipv6GuardEnabled,
                                onCheckedChange = onToggleIpv6Guard,
                                modifier = Modifier.testTag("ipv6_guard_switch")
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isFa) "تنظیم خودکار MTU بر اساس کشور" else "Auto Region-Tuned MTU",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = "MTU = ${uiState.effectiveMtu}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Switch(
                                checked = uiState.settings.autoAntiDpiMtu,
                                onCheckedChange = onToggleAutoMtu
                            )
                        }

                        if (!uiState.settings.autoAntiDpiMtu) {
                            Slider(
                                value = uiState.settings.customMtu.toFloat(),
                                onValueChange = { onChangeCustomMtu(it.roundToInt()) },
                                valueRange = 1200f..1500f
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Button(
                            onClick = onOpenSystemVpnSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_os_vpn_settings")
                        ) {
                            Icon(Icons.Filled.Security, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isFa) {
                                    "تنظیمات سیستمی Kill Switch و Always-On VPN"
                                } else {
                                    "Open Android Kill Switch & Always-On VPN"
                                }
                            )
                        }
                    }
                }
            }

            // Split Tunneling (Per-App Bypass)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = if (isFa) {
                                    "تونل‌زنی انتخابی اپ‌ها (Split Tunnel)"
                                } else {
                                    "Per-App Split Tunneling"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = if (isFa) {
                                "اپلیکیشن‌های انتخاب‌شده مستقیماً و بدون عبور از تونل متصل می‌شوند (مناسب بانک‌ها و اپ‌های داخلی)."
                            } else {
                                "Selected apps bypass the VPN tunnel directly (ideal for local banking or domestic services)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = appSearchQuery,
                            onValueChange = { appSearchQuery = it },
                            label = { Text(if (isFa) "جستجوی اپلیکیشن..." else "Search installed apps...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            items(filteredApps, key = { it.packageName }) { app ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_app_${app.packageName}"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.appName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = app.packageName,
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = app.isBypassed,
                            onCheckedChange = { onToggleAppBypass(app.packageName) }
                        )
                    }
                }
            }
        }
    }
}
