package com.linegram.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linegram.android.core.config.PerfSettings
import com.linegram.android.data.model.PerformanceStats

@Composable
fun PerformanceScreen(
    stats: PerformanceStats,
    settings: PerfSettings,
    userLabel: String?,
    onBack: () -> Unit,
    onToggleLowRam: (Boolean) -> Unit,
    onTogglePauseOffscreen: (Boolean) -> Unit,
    onToggleAutoThumbs: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onEditApiCredentials: () -> Unit,
    onLogOut: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("عملکرد و بهینه‌سازی") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "بازگشت"
                        )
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
            if (!userLabel.isNullOrBlank()) {
                InfoCard(title = "حساب کاربری") {
                    Text(
                        text = userLabel,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            InfoCard(title = "موتور بومی ARM32 / ARM64") {
                Text(
                    text = stats.abiInfo,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (stats.is32BitOnly) {
                        "دستگاه ۳۲ بیتی تشخیص داده شد (پیشنهاد RGB_565 فعال)"
                    } else {
                        "دستگاه ۶۴ بیتی ARM64 با پشتیبانی ASIMD/NEON"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            InfoCard(title = "کش حافظه L1 و ماژول‌های تنبل (Lazy)") {
                StatRow("مصرف کش RAM", "${stats.cacheUsageKb / 1024} / ${stats.cacheMaxKb / 1024} MB")
                StatRow("نرخ Hit کش", "${stats.cacheHitRate}%")
                StatRow("دانلودهای فعال", stats.activeDownloads.toString())
                StatRow(
                    "ماژول‌های سنگین لودشده",
                    stats.loadedLazyModules.ifEmpty { listOf("هیچکدام (۰ MB)") }.joinToString(", ")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("خالی کردن کش RAM")
                }
            }

            InfoCard(title = "تنظیمات روانی ۱۲۰ هرتز") {
                ToggleRow(
                    title = "حالت کم‌مصرف RGB_565",
                    subtitle = "نصف کردن مصرف رم تصاویر (بسیار مفید برای ARM32)",
                    checked = settings.lowRamRgb565Mode,
                    onCheckedChange = onToggleLowRam
                )
                ToggleRow(
                    title = "توقف انیمیشن‌های خارج از کادر",
                    subtitle = "کاهش مصرف GPU و جلوگیری از لگ در اسکرول سریع",
                    checked = settings.pauseOffscreenAnimations,
                    onCheckedChange = onTogglePauseOffscreen
                )
                ToggleRow(
                    title = "پیش‌دانلود هوشمند تامبنیل‌ها",
                    subtitle = "بارگذاری آنی عکس‌های چت با لغو خودکار خارج از صفحه",
                    checked = settings.autoDownloadThumbnails,
                    onCheckedChange = onToggleAutoThumbs
                )
            }

            OutlinedButton(
                onClick = onEditApiCredentials,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("ویرایش API ID / API Hash")
            }

            Button(
                onClick = onLogOut,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("خروج از حساب")
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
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
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
