package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.WarpProfileEntity
import com.example.ui.MainUiState
import com.example.ui.components.formatBytes
import com.example.ui.components.formatDuration
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.ShieldEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfilesVaultScreen(
    uiState: MainUiState,
    onRegisterWarp: () -> Unit,
    onImportConf: (String, String?) -> Unit,
    onActivateProfile: (WarpProfileEntity) -> Unit,
    onDeleteProfile: (Long) -> Unit,
    onExportConf: (WarpProfileEntity) -> String,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFa = uiState.isPersian
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteName by remember { mutableStateOf("") }
    var pasteContent by remember { mutableStateOf("") }

    // Zero-permission Storage Access Framework picker for .conf files
    val openConfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                onImportConf(text, null)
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
            // WARP Key Generator Hero Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (isFa) {
                                    "ساخت و ثبت واقعی کلید WARP"
                                } else {
                                    "Real WARP Device Key Provisioning"
                                },
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        Text(
                            text = if (isFa) {
                                "تولید جفت‌کلید Curve25519 روی دستگاه و ثبت مستقیم حساب کلادفلر WARP به همراه پارامترهای ضد-DPI."
                            } else {
                                "Generates an on-device Curve25519 keypair and registers directly with Cloudflare WARP API with Anti-DPI parameters."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onRegisterWarp,
                                enabled = !uiState.isRegisteringWarp,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("register_warp_button")
                            ) {
                                if (uiState.isRegisteringWarp) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isFa) "ثبت کلید جدید WARP" else "Generate WARP Key"
                                )
                            }
                            OutlinedButton(
                                onClick = { showPasteDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("import_config_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FileOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = if (isFa) "ورود .conf" else "Import")
                            }
                        }
                    }
                }
            }

            if (!uiState.statusBannerMessage.isNullOrBlank()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = uiState.statusBannerMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Saved Profiles Section
            item {
                Text(
                    text = if (isFa) "پروفایل‌های ذخیره‌شده (${uiState.profiles.size})" else "Saved Profiles (${uiState.profiles.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (uiState.profiles.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = if (isFa) {
                                    "هنوز پروفایل WARP یا WireGuard ثبت نشده است. با دکمه بالا کلید بسازید یا فایل .conf وارد کنید."
                                } else {
                                    "No WARP or WireGuard profiles yet. Generate one above or import a .conf file."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(uiState.profiles, key = { it.id }) { profile ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_card_${profile.id}"),
                        shape = MaterialTheme.shapes.large,
                        color = if (profile.isActive) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (profile.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${profile.endpointHost}:${profile.endpointPort} • MTU ${profile.mtu}",
                                        style = MonoLabelStyle,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (profile.isActive) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ShieldEmerald.copy(alpha = 0.16f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = ShieldEmerald,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (isFa) "فعال" else "ACTIVE",
                                                style = MonoLabelStyle,
                                                color = ShieldEmerald
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "IPv4: ${profile.addressV4} • Jc=${profile.jc} S1=${profile.s1}",
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!profile.isActive) {
                                    TextButton(onClick = { onActivateProfile(profile) }) {
                                        Text(text = if (isFa) "فعال‌سازی" else "Activate")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val conf = onExportConf(profile)
                                        clipboard.setText(AnnotatedString(conf))
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = if (isFa) "کپی کانفیگ" else "Copy Config"
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val conf = onExportConf(profile)
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "${profile.name}.conf")
                                            putExtra(Intent.EXTRA_TEXT, conf)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(
                                                shareIntent,
                                                if (isFa) "اشتراک‌گذاری کانفیگ AmneziaWG/WARP" else "Share WireGuard/AmneziaWG Config"
                                            )
                                        )
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = if (isFa) "اشتراک‌گذاری" else "Share Config"
                                    )
                                }
                                IconButton(onClick = { onDeleteProfile(profile.id) }) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = if (isFa) "حذف پروفایل" else "Delete Profile",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent Session Logs
            item {
                Spacer(modifier = Modifier.height(4.dp))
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
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isFa) "گزارش نشست‌های اخیر" else "Recent Tunnel Sessions",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (uiState.recentLogs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) {
                            Text(text = if (isFa) "پاک‌کردن" else "Clear")
                        }
                    }
                }
            }

            if (uiState.recentLogs.isEmpty()) {
                item {
                    Text(
                        text = if (isFa) {
                            "گزارش اتصال پس از هر نشست در اینجا ثبت می‌شود."
                        } else {
                            "Completed tunnel sessions will appear here."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(uiState.recentLogs, key = { it.id }) { log ->
                    val timeFmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.US) }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${log.endpoint} • ${log.regionId}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${timeFmt.format(Date(log.startedAtMs))} • ${formatDuration(log.durationSec)}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatBytes(log.bytesTotal),
                                    style = MonoLabelStyle,
                                    color = ShieldEmerald
                                )
                                Text(
                                    text = "${log.dnsQueriesResolved} DNS",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = {
                Text(text = if (isFa) "ورود پروفایل WireGuard / WARP" else "Import WireGuard / WARP Config")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showPasteDialog = false
                            openConfLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = if (isFa) "انتخاب فایل .conf از حافظه" else "Pick .conf File")
                    }
                    OutlinedTextField(
                        value = pasteName,
                        onValueChange = { pasteName = it },
                        label = { Text(if (isFa) "نام پروفایل (اختیاری)" else "Profile Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pasteContent,
                        onValueChange = { pasteContent = it },
                        label = { Text(if (isFa) "متن [Interface] / [Peer]" else "Paste [Interface] / [Peer] config") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportConf(pasteContent, pasteName.ifBlank { null })
                        showPasteDialog = false
                        pasteName = ""
                        pasteContent = ""
                    },
                    enabled = pasteContent.isNotBlank()
                ) {
                    Text(if (isFa) "ذخیره" else "Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text(if (isFa) "انصراف" else "Cancel")
                }
            }
        )
    }
}
