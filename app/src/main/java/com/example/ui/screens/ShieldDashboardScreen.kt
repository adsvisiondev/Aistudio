package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.TunnelState
import com.example.ui.MainUiState
import com.example.ui.components.RegionCodeBadge
import com.example.ui.components.SecurityRequirementRow
import com.example.ui.components.TelemetryStatCard
import com.example.ui.components.WarpShieldOrb
import com.example.ui.components.formatBytes
import com.example.ui.theme.GuardAmber
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.ShieldEmerald

@Composable
fun ShieldDashboardScreen(
    uiState: MainUiState,
    onToggleVpn: () -> Unit,
    onNavigateToRegions: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onRefreshTrace: () -> Unit,
    onOpenSystemVpnSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = uiState.isPersian
    val region = uiState.activeRegion
    val protocol = uiState.activeProtocol
    val telemetry = uiState.telemetry

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Brand Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isFa) "آژیس وارپ • مولتی وی‌پی‌ان" else "Aegis Warp • Multi-VPN",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isFa) {
                                "اتصال امن جهانی • عبور هوشمند از محدودیت‌ها"
                            } else {
                                "Global Encrypted Tunnel & Anti-DPI Mesh"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = protocol.badge,
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Hero Power Shield Orb
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WarpShieldOrb(
                        state = telemetry.state,
                        connectedSinceMs = telemetry.connectedSinceMs,
                        isPersian = isFa,
                        onToggleClick = onToggleVpn
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (telemetry.state) {
                            TunnelState.CONNECTED -> when {
                                telemetry.isFailoverRunning -> if (isFa) {
                                    "در حال یافتن گره سریع‌تر جایگزین..."
                                } else {
                                    "Auto-failover probing faster endpoint..."
                                }
                                telemetry.isFullTunnel -> if (isFa) {
                                    "تونل کامل AmneziaWG/WARP (تمام ترافیک + DoH) فعال است"
                                } else {
                                    "Full-Device AmneziaWG/WARP Tunnel (0.0.0.0/0) active"
                                }
                                else -> if (isFa) {
                                    "تونل رمزنگاری‌شده DoH و حفاظت ضدنشت فعال است"
                                } else {
                                    "Encrypted DoH tunnel & anti-leak guard active"
                                }
                            }
                            TunnelState.CONNECTING -> if (isFa) {
                                "در حال پیکربندی تونل کامل، کلید WARP و گره امن..."
                            } else {
                                "Configuring full-device WARP tunnel & endpoint..."
                            }
                            TunnelState.ERROR -> telemetry.errorMessage ?: if (isFa) {
                                "خطا در برقراری تونل"
                            } else {
                                "Tunnel error"
                            }
                            TunnelState.DISCONNECTED -> if (isFa) {
                                "برای برقراری تونل کامل امن ضربه بزنید"
                            } else {
                                "Tap the shield to start full encrypted tunnel"
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (telemetry.state == TunnelState.ERROR) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (!uiState.statusBannerMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, ShieldEmerald.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = uiState.statusBannerMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            // Active Region & Anti-DPI Strategy Selector Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .minimumInteractiveComponentSize()
                        .testTag("dashboard_region_card")
                        .clickable(onClick = onNavigateToRegions),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RegionCodeBadge(
                            code = region.code,
                            isActive = telemetry.state == TunnelState.CONNECTED
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isFa) region.nameFa else region.nameEn,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isFa) region.strategyFa else region.strategyEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "MTU ${uiState.effectiveMtu} • ${uiState.activeDohProvider.bootstrapIp}",
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = if (isFa) "انتخاب منطقه" else "Select Region",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live Telemetry Strip (2x2 Grid)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryStatCard(
                            label = if (isFa) "دریافت امن" else "TUN RX",
                            value = formatBytes(telemetry.bytesIn),
                            icon = Icons.Filled.ArrowDownward,
                            accent = ShieldEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatCard(
                            label = if (isFa) "ارسال امن" else "TUN TX",
                            value = formatBytes(telemetry.bytesOut),
                            icon = Icons.Filled.ArrowUpward,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryStatCard(
                            label = if (telemetry.isFullTunnel) {
                                if (isFa) "گره فعال تونل" else "Active Endpoint"
                            } else {
                                if (isFa) "درخواست‌های DNS رمزنگاری‌شده" else "Encrypted DNS"
                            },
                            value = if (telemetry.isFullTunnel) {
                                telemetry.activeEndpoint
                            } else {
                                telemetry.dnsQueriesResolved.toString()
                            },
                            icon = Icons.Filled.Dns,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryStatCard(
                            label = if (isFa) "پروتکل و MTU" else "MTU / Engine",
                            value = "${uiState.effectiveMtu} B",
                            icon = Icons.Filled.Speed,
                            accent = GuardAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Real Network Trace Verification Card (1.1.1.1/cdn-cgi/trace)
            item {
                val trace = uiState.traceInfo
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = if (isFa) "وضعیت شبکه زنده" else "Live Network Trace",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = if (isFa) "تشخیص زنده شبکه (Trace)" else "Live Network Diagnostics",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            IconButton(
                                onClick = onRefreshTrace,
                                modifier = Modifier.testTag("refresh_trace_button")
                            ) {
                                if (uiState.isFetchingTrace) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = if (isFa) "به‌روزرسانی وضعیت شبکه" else "Refresh Trace"
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = trace.error != null && trace.ip.isBlank()) {
                            Text(
                                text = trace.error.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (trace.ip.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = if (isFa) "آی‌پی عمومی" else "Public IP",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = trace.ip,
                                        style = MonoLabelStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (isFa) "مرکز داده / کشور" else "Colo / Country",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${trace.colo.ifBlank { "-" }} • ${trace.countryCode.ifBlank { "-" }}",
                                        style = MonoLabelStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "TLS: ${trace.tlsVersion.ifBlank { "-" }} | ${trace.httpVersion.ifBlank { "-" }}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "WARP: ${trace.warpStatus.ifBlank { "off" }.uppercase()}",
                                    style = MonoLabelStyle,
                                    color = if (trace.warpStatus == "on" || trace.warpStatus == "plus") {
                                        ShieldEmerald
                                    } else {
                                        GuardAmber
                                    }
                                )
                            }
                        } else if (!uiState.isFetchingTrace && trace.error == null) {
                            Text(
                                text = if (isFa) {
                                    "برای بررسی وضعیت واقعی اتصال، دکمه بروزرسانی را بزنید."
                                } else {
                                    "Tap refresh to probe live network trace."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Security Requirements Checklist
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Security,
                                contentDescription = null,
                                tint = ShieldEmerald
                            )
                            Text(
                                text = if (isFa) "الزامات اتصال امن و ضد فیلترینگ" else "Security & Anti-Censorship Checklist",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        SecurityRequirementRow(
                            title = if (isFa) "رمزنگاری کامل DNS (DoH RFC 8484)" else "Encrypted DNS-over-HTTPS",
                            subtitle = if (isFa) uiState.activeDohProvider.titleFa else uiState.activeDohProvider.titleEn,
                            enabled = true,
                            onClick = onNavigateToSettings
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SecurityRequirementRow(
                            title = if (isFa) "محافظت در برابر نشت IPv6" else "IPv6 Leak Protection",
                            subtitle = if (isFa) "مسدودسازی و مسیریابی امن DNS نسخه ۶" else "Routes & secures IPv6 DNS inside TUN",
                            enabled = uiState.settings.ipv6GuardEnabled,
                            onClick = onNavigateToSettings
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SecurityRequirementRow(
                            title = if (isFa) "تنظیم ضد-DPI و MTU بهینه" else "Anti-DPI MTU & Obfuscation",
                            subtitle = if (isFa) {
                                "MTU ${uiState.effectiveMtu} • بسته‌های جعلی ${region.junkPacketCount}x"
                            } else {
                                "MTU ${uiState.effectiveMtu} • ${region.junkPacketCount}x Junk Padding"
                            },
                            enabled = true,
                            onClick = onNavigateToRegions
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SecurityRequirementRow(
                            title = if (isFa) "کلید قطع اضطراری (OS Kill Switch)" else "OS Always-On & Kill Switch",
                            subtitle = if (isFa) {
                                "باز کردن تنظیمات سیستمی VPN برای فعال‌سازی Always-On"
                            } else {
                                "Open Android VPN settings to lock Always-On Kill Switch"
                            },
                            enabled = telemetry.state == TunnelState.CONNECTED,
                            onClick = onOpenSystemVpnSettings,
                            testTagName = "kill_switch_shortcut"
                        )
                    }
                }
            }
        }
    }
}
