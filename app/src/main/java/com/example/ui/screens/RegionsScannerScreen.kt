package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.RegionPreset
import com.example.model.RegionPresets
import com.example.ui.MainUiState
import com.example.ui.components.RegionCodeBadge
import com.example.ui.theme.GuardAmber
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.ShieldEmerald

@Composable
fun RegionsScannerScreen(
    uiState: MainUiState,
    onSelectRegion: (RegionPreset) -> Unit,
    onRunScan: () -> Unit,
    onSelectScannedEndpoint: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = uiState.isPersian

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
            // Hero Global Mesh Banner + Endpoint Scanner Trigger
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_network_globe_1796981841211),
                            contentDescription = if (isFa) "شبکه جهانی آژیس وارپ" else "Global Aegis Mesh Network",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(185.dp)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(185.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Black.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isFa) {
                                    "بهینه‌سازی منطقه‌ای و اسکن سرور تمیز"
                                } else {
                                    "Regional Anti-DPI & Clean IP Scanner"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Text(
                                text = if (isFa) {
                                    "تست واقعی پینگ گره‌های کلادفلر و DoH مستقیم از اینترنت شما"
                                } else {
                                    "Real TCP/TLS handshake latency probe from your live network"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Button(
                                onClick = onRunScan,
                                enabled = !uiState.isScanningEndpoints,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("scan_endpoints_button")
                            ) {
                                if (uiState.isScanningEndpoints) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Radar,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (uiState.isScanningEndpoints) {
                                        if (isFa) "در حال اسکن..." else "Scanning..."
                                    } else {
                                        if (isFa) "اسکن واقعی گره‌ها" else "Scan Live Endpoints"
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Banner feedback if user selected a scanned endpoint
            if (!uiState.statusBannerMessage.isNullOrBlank()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, ShieldEmerald.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = uiState.statusBannerMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Live Endpoint Scan Results
            if (uiState.scanResults.isNotEmpty()) {
                item {
                    Text(
                        text = if (isFa) "نتایج واقعی اسکن شبکه شما" else "Live Network Scan Results",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(uiState.scanResults, key = { it.host }) { probe ->
                    val isSelected = uiState.settings.customEndpointHost == probe.host
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .minimumInteractiveComponentSize()
                            .testTag("endpoint_item_${probe.host}")
                            .clickable(enabled = probe.isReachable) {
                                onSelectScannedEndpoint(probe.host)
                            },
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NetworkCheck,
                                    contentDescription = null,
                                    tint = if (probe.isReachable) ShieldEmerald else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "${probe.host}:${probe.port}",
                                        style = MonoLabelStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${probe.label} • ${probe.regionTag}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    !probe.isReachable -> MaterialTheme.colorScheme.errorContainer
                                    (probe.latencyMs ?: 999L) < 120L -> ShieldEmerald.copy(alpha = 0.16f)
                                    else -> GuardAmber.copy(alpha = 0.16f)
                                }
                            ) {
                                Text(
                                    text = if (probe.isReachable) "${probe.latencyMs} ms" else "TIMEOUT",
                                    style = MonoLabelStyle,
                                    color = when {
                                        !probe.isReachable -> MaterialTheme.colorScheme.error
                                        (probe.latencyMs ?: 999L) < 120L -> ShieldEmerald
                                        else -> GuardAmber
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Regional Profiles Header
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isFa) {
                        "پروفایل‌های ضد فیلترینگ کشورها"
                    } else {
                        "Country & Anti-Censorship Presets"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(RegionPresets.all, key = { it.id }) { preset ->
                val isSelected = uiState.settings.selectedRegionId == preset.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .minimumInteractiveComponentSize()
                        .testTag("region_card_${preset.id}")
                        .clickable { onSelectRegion(preset) },
                    shape = MaterialTheme.shapes.large,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RegionCodeBadge(
                            code = preset.code,
                            isActive = isSelected
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isFa) preset.nameFa else preset.nameEn,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isFa) preset.strategyFa else preset.strategyEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = preset.recommendedProtocol.badge,
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "• MTU ${preset.recommendedMtu}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "• Port ${preset.defaultPort}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        AnimatedVisibility(visible = isSelected) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = if (isFa) "انتخاب شده" else "Selected",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
