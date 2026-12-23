package com.example.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.app_blocking.UsageStatsHelper
import com.example.core.StatusPill
import com.example.core.TaskLockCard
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun PermissionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var cameraOk by remember { mutableStateOf(UsageStatsHelper.hasCameraPermission(context)) }
    var notifOk by remember { mutableStateOf(UsageStatsHelper.hasNotificationPermission(context)) }
    val usageOk = remember { UsageStatsHelper.hasUsageStatsPermission(context) }
    val overlayOk = remember { UsageStatsHelper.hasOverlayPermission(context) }
    val adminOk = remember { UsageStatsHelper.isDeviceAdminActive(context) }
    val ownerOk = remember { UsageStatsHelper.isDeviceOwner(context) }
    var copied by remember { mutableStateOf(false) }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { cameraOk = it }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { notifOk = it }

    val dpmCmd = "adb shell dpm set-device-owner ${context.packageName}/com.example.app_blocking.TaskLockDeviceAdminReceiver"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "إدارة الصلاحيات",
            subtitle = "الشفافية الكاملة في أذونات Android",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PermissionCard(
                    title = "الكاميرا",
                    description = "مطلوبة لتصوير صفحات الحل وإثبات الإنجاز مباشرة عبر CameraX.",
                    granted = cameraOk,
                    actionLabel = "منح إذن الكاميرا",
                    onAction = { cameraLauncher.launch(Manifest.permission.CAMERA) }
                )
            }
            item {
                PermissionCard(
                    title = "الإشعارات",
                    description = "لإبقاء تنبيه جلسة التركيز الإلزامي ظاهرًا وتنبيهك عند فتح تطبيق محظور.",
                    granted = notifOk,
                    actionLabel = "تفعيل الإشعارات",
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            UsageStatsHelper.openAppSettings(context)
                        }
                    }
                )
            }
            item {
                PermissionCard(
                    title = "إحصائيات الاستخدام (Usage Access)",
                    description = "ضرورية لرصد التطبيقات المشتتة أثناء جلسة التركيز وحساب وقت التطبيقات اليومي.",
                    granted = usageOk,
                    actionLabel = "فتح إعدادات الاستخدام",
                    onAction = { UsageStatsHelper.openUsageAccessSettings(context) }
                )
            }
            item {
                PermissionCard(
                    title = "الظهور فوق التطبيقات",
                    description = "اختيارية لتحسين سرعة إظهار شاشة التنبيه عند محاولة فتح تطبيق محظور.",
                    granted = overlayOk,
                    actionLabel = "فتح إعدادات الظهور",
                    onAction = { UsageStatsHelper.openOverlaySettings(context) }
                )
            }
            item {
                PermissionCard(
                    title = "مدير الجهاز (Device Admin)",
                    description = "يدعم تهيئة Lock Task Mode الرسمي في وضع Device Owner.",
                    granted = adminOk,
                    actionLabel = "تفعيل مدير الجهاز",
                    onAction = { UsageStatsHelper.openDeviceAdminActivation(context) }
                )
            }
            item {
                TaskLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "وضع Kiosk الكامل (Device Owner)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        StatusPill(label = if (ownerOk) "مفعّل" else "غير مهيأ", highlighted = ownerOk)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "وفق سياسات أمان Android الرسمية، لا يمكن لأي APK عادي منع الخروج من النظام بالكامل إلا بعد تهيئة الجهاز كـ Device Owner عبر ADB (بعد إزالة الحسابات مؤقتًا أو على جهاز مخصص للدراسة).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dpmCmd,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    TaskLockOutlinedButton(
                        text = if (copied) "تم نسخ الأمر" else "نسخ أمر ADB",
                        icon = Icons.Filled.ContentCopy,
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("TaskLock Device Owner", dpmCmd))
                            copied = true
                        }
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    TaskLockCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(label = if (granted) "مفعّل" else "مطلوب", highlighted = granted)
        }
        if (!granted) {
            Spacer(Modifier.height(12.dp))
            TaskLockOutlinedButton(text = actionLabel, onClick = onAction)
        }
    }
}
