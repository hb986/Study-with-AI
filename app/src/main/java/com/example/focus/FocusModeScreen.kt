package com.example.focus

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.TutorUiState
import com.example.ai_verification.AiTutorBottomSheet
import com.example.app_blocking.AppCatalogHelper
import com.example.app_blocking.UsageStatsHelper
import com.example.core.TaskLockCard
import com.example.core.TaskLockDateUtils
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockPrimaryButton
import com.example.core.TaskLockTopBar
import com.example.data.local.ActiveFocusEntity
import com.example.firebase.TaskRecord
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun FocusModeScreen(
    task: TaskRecord?,
    activeFocus: ActiveFocusEntity?,
    hasEmergencyPin: Boolean,
    tutorState: TutorUiState,
    onAskTutor: (String) -> Unit,
    onOpenEvidenceCamera: (String) -> Unit,
    onBackToTask: (String) -> Unit,
    onEmergencyExit: (reason: String, pin: String) -> Unit
) {
    val context = LocalContext.current
    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    var showEmergencyDialog by remember { mutableStateOf(false) }
    var showTutorSheet by remember { mutableStateOf(false) }
    var emergencyReason by remember { mutableStateOf("") }
    var emergencyPin by remember { mutableStateOf("") }

    val isDeviceOwner = remember { UsageStatsHelper.isDeviceOwner(context) }

    LaunchedEffect(activeFocus?.startedAtMillis, activeFocus?.elapsedOffsetSeconds) {
        while (true) {
            elapsedSeconds = if (activeFocus != null) {
                activeFocus.elapsedOffsetSeconds +
                    ((System.currentTimeMillis() - activeFocus.startedAtMillis) / 1000L).coerceAtLeast(0L)
            } else {
                task?.elapsedSeconds ?: 0L
            }
            delay(1000L)
        }
    }

    val expectedSec = ((task?.expectedMinutes ?: activeFocus?.expectedMinutes?.toLong() ?: 45L) * 60L)
        .coerceAtLeast(60L)
    val timerProgress = (elapsedSeconds.toFloat() / expectedSec.toFloat()).coerceIn(0f, 1f)
    val acceptedCount = task?.pageStatuses?.count { it == "ACCEPTED" } ?: 0
    val totalCount = task?.requiredCount?.toInt()?.coerceAtLeast(1) ?: 1
    val remainingCount = (totalCount - acceptedCount).coerceAtLeast(0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TaskLockTopBar(
                title = "وضع التركيز الإلزامي",
                subtitle = if (isDeviceOwner) "Lock Task مفعّل" else "مراقبة التطبيقات مفعّلة",
                onBack = { task?.let { onBackToTask(it.id) } }
            )

            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "لن يُفك القفل بانتهاء المؤقت • يتطلب إثباتًا مقبولاً",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Precision Dial Timer Hero
            Box(
                modifier = Modifier.size(230.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_focus_emblem),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.28f)
                        .clip(RoundedCornerShape(999.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = TaskLockDateUtils.formatClock(elapsedSeconds),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "المتوقع: ${task?.expectedMinutes ?: 45} دقيقة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = task?.title ?: activeFocus?.taskTitle ?: "مهمة قيد التنفيذ",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            if (!task?.description.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(18.dp))

            TaskLockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "الصفحات المقبولة: $acceptedCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "المتبقية: $remainingCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { timerProgress },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Spacer(Modifier.height(14.dp))

            // Whitelist Quick Access Strip (Gemini, Calls, Camera, In-App Tutor)
            Text(
                text = "التطبيقات المسموح بها أثناء التركيز",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WhitelistQuickTile(
                    icon = Icons.Filled.AutoAwesome,
                    label = "Gemini",
                    onClick = { AppCatalogHelper.launchGemini(context) },
                    modifier = Modifier.weight(1f),
                    testTag = "focus_open_gemini"
                )
                WhitelistQuickTile(
                    icon = Icons.Filled.Call,
                    label = "المكالمات",
                    onClick = { AppCatalogHelper.launchDialer(context) },
                    modifier = Modifier.weight(1f),
                    testTag = "focus_open_dialer"
                )
                WhitelistQuickTile(
                    icon = Icons.Filled.CameraAlt,
                    label = "الكاميرا",
                    onClick = { AppCatalogHelper.launchCameraApp(context) },
                    modifier = Modifier.weight(1f),
                    testTag = "focus_open_camera_app"
                )
                WhitelistQuickTile(
                    icon = Icons.Filled.OpenInNew,
                    label = "مساعد AI",
                    onClick = { showTutorSheet = true },
                    modifier = Modifier.weight(1f),
                    testTag = "focus_open_tutor_sheet"
                )
            }

            Spacer(Modifier.height(20.dp))

            TaskLockPrimaryButton(
                text = "تصوير الدليل وإنهاء المهمة",
                icon = Icons.Filled.CameraAlt,
                onClick = { task?.let { onOpenEvidenceCamera(it.id) } },
                testTag = "focus_capture_evidence_button"
            )

            Spacer(Modifier.height(10.dp))

            if (isDeviceOwner) {
                TaskLockOutlinedButton(
                    text = "تثبيت الشاشة (Lock Task Mode)",
                    icon = Icons.Filled.Lock,
                    onClick = {
                        try {
                            (context as? Activity)?.startLockTask()
                        } catch (_: Exception) {
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
            }

            TaskLockOutlinedButton(
                text = "خروج طارئ آمن",
                icon = Icons.Filled.Emergency,
                onClick = { showEmergencyDialog = true },
                testTag = "focus_emergency_exit_button"
            )
            Spacer(Modifier.height(20.dp))
        }
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("خروج طارئ من القفل", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "لن يتم احتساب المهمة مكتملة وسيُسجل الخروج الطارئ في سجل الجلسات.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = emergencyReason,
                        onValueChange = { emergencyReason = it },
                        label = { Text("سبب الطوارئ") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (hasEmergencyPin) {
                        OutlinedTextField(
                            value = emergencyPin,
                            onValueChange = { emergencyPin = it },
                            label = { Text("رمز الطوارئ PIN") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmergencyDialog = false
                        onEmergencyExit(emergencyReason, emergencyPin)
                    }
                ) {
                    Text("تأكيد الخروج", color = MaterialTheme.colorScheme.onBackground)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text("إلغاء", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showTutorSheet) {
        AiTutorBottomSheet(
            taskTitle = task?.title ?: "المهمة الحالية",
            subject = task?.subject ?: "عام",
            tutorState = tutorState,
            onAsk = onAskTutor,
            onDismiss = { showTutorSheet = false }
        )
    }
}

@Composable
private fun WhitelistQuickTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
        }
    }
}
