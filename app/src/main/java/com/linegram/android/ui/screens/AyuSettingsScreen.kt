package com.linegram.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linegram.android.core.ayu.AyuSettings
import com.linegram.android.core.ayu.DoubleTapAction
import com.linegram.android.core.ayu.ThemeMode
import com.linegram.android.ui.theme.GhostAccent

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AyuSettingsScreen(
    settings: AyuSettings,
    historyStats: Pair<Int, Int>,
    onBack: () -> Unit,
    onUpdate: ((AyuSettings) -> AyuSettings) -> Unit,
    onClearHistory: () -> Unit
) {
    var deletedMarkDraft by remember(settings.deletedMarkText) { mutableStateOf(settings.deletedMarkText) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("تنظیمات AyuGram") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "حالت روح (Ghost Mode)") {
                AyuToggleRow(
                    title = "فعال‌سازی حالت روح",
                    subtitle = "کنترل یکپارچه خواندن، آنلاین شدن و تایپ",
                    checked = settings.ghostModeEnabled,
                    onCheckedChange = { enabled -> onUpdate { it.copy(ghostModeEnabled = enabled) } }
                )
                AyuToggleRow(
                    title = "مخفی کردن تیک خواندن پیام",
                    subtitle = "Don't Read Messages (امکان خواندن دستی از منوی چت)",
                    checked = settings.dontReadMessages,
                    enabled = settings.ghostModeEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(dontReadMessages = v) } }
                )
                AyuToggleRow(
                    title = "مخفی کردن وضعیت آنلاین",
                    subtitle = "Don't Send Online via TDLib SetOption",
                    checked = settings.dontSendOnline,
                    enabled = settings.ghostModeEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(dontSendOnline = v) } }
                )
                AyuToggleRow(
                    title = "مخفی کردن در حال نوشتن",
                    subtitle = "Don't Send Typing / Upload Action",
                    checked = settings.dontSendTyping,
                    enabled = settings.ghostModeEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(dontSendTyping = v) } }
                )
                AyuToggleRow(
                    title = "خواندن خودکار پس از ارسال پیام",
                    subtitle = "Mark Read After Send",
                    checked = settings.markReadAfterSend,
                    onCheckedChange = { v -> onUpdate { it.copy(markReadAfterSend = v) } }
                )
            }

            SectionCard(title = "ضدحذف و تاریخچه ویرایش (SQLite محلی)") {
                AyuToggleRow(
                    title = "ذخیره پیام‌های حذف‌شده",
                    subtitle = "نگهداری محلی پیام‌های پاک‌شده توسط دیگران",
                    checked = settings.saveDeletedMessages,
                    onCheckedChange = { v -> onUpdate { it.copy(saveDeletedMessages = v) } }
                )
                AyuToggleRow(
                    title = "ذخیره تاریخچه ویرایش‌ها",
                    subtitle = "نمایش نسخه‌های قبلی با لمس برچسب ویرایش‌شده",
                    checked = settings.saveEditHistory,
                    onCheckedChange = { v -> onUpdate { it.copy(saveEditHistory = v) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = deletedMarkDraft,
                    onValueChange = {
                        deletedMarkDraft = it
                        onUpdate { s -> s.copy(deletedMarkText = it.ifBlank { "حذف‌شده" }) }
                    },
                    label = { Text("برچسب پیام حذف‌شده") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "ذخیره‌شده: ${historyStats.first} پیام حذف‌شده · ${historyStats.second} نسخه ویرایش",
                    style = MaterialTheme.typography.labelMedium,
                    color = GhostAccent
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearHistory,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("پاک‌سازی کامل تاریخچه ضدحذف")
                }
            }

            SectionCard(title = "ظاهر و میانبرها") {
                AyuToggleRow(
                    title = "نمایش ثانیه در ساعت پیام",
                    subtitle = "فرمت HH:mm:ss",
                    checked = settings.showSecondsInTime,
                    onCheckedChange = { v -> onUpdate { it.copy(showSecondsInTime = v) } }
                )
                AyuToggleRow(
                    title = "نمایش آیدی عددی چت (Peer ID)",
                    subtitle = "در هدر گفتگوها",
                    checked = settings.showPeerIds,
                    onCheckedChange = { v -> onUpdate { it.copy(showPeerIds = v) } }
                )
                AyuToggleRow(
                    title = "سوایپ افقی برای پاسخ",
                    subtitle = "Swipe-to-Reply همراه با لرزش لمسی",
                    checked = settings.swipeToReplyEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(swipeToReplyEnabled = v) } }
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text("عملکرد دبل‌تپ روی پیام", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoubleTapAction.entries.forEach { action ->
                        FilterChip(
                            selected = settings.doubleTapAction == action,
                            onClick = { onUpdate { it.copy(doubleTapAction = action) } },
                            label = { Text(action.label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("پوسته ظاهری", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdate { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun AyuToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
