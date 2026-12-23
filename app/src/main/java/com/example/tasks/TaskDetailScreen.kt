package com.example.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.core.StatusPill
import com.example.core.TaskLockCard
import com.example.core.TaskLockDateUtils
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockPrimaryButton
import com.example.core.TaskLockTopBar
import com.example.core.VerdictBadge
import com.example.firebase.TaskRecord
import com.example.firebase.TaskStatus
import com.example.ui.theme.VerdictAcceptedDarkBg
import com.example.ui.theme.VerdictAcceptedDarkText
import com.example.ui.theme.VerdictRejectedDarkBg
import com.example.ui.theme.VerdictRejectedDarkText
import com.example.ui.theme.VerdictRetakeDarkBg
import com.example.ui.theme.VerdictRetakeDarkText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    task: TaskRecord?,
    evidenceCount: Int,
    onBack: () -> Unit,
    onStartFocus: (TaskRecord) -> Unit,
    onOpenCamera: (String) -> Unit,
    onOpenResult: (String) -> Unit,
    onToggleSubtask: (TaskRecord, Int) -> Unit,
    onDeleteTask: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "تفاصيل المهمة",
            subtitle = task?.subject,
            onBack = onBack,
            trailingAction = {
                if (task != null) {
                    IconButton(
                        onClick = { onDeleteTask(task.id) },
                        modifier = Modifier.testTag("delete_task_button")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "حذف المهمة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        )

        if (task == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("المهمة غير موجودة", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }

        val acceptedCount = task.pageStatuses.count { it == "ACCEPTED" }
        val totalSlots = task.requiredCount.toInt().coerceAtLeast(1)
        val progress = acceptedCount.toFloat() / totalSlots.toFloat()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TaskLockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(label = task.safeStatus().arabicLabel, highlighted = task.safeStatus() == TaskStatus.IN_FOCUS)
                    task.safeVerdict()?.let { VerdictBadge(it) }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (task.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(label = task.safeProofType().arabicLabel)
                    StatusPill(label = "${task.expectedMinutes} د")
                    StatusPill(label = "+${task.xpReward} XP")
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "الموعد: ${TaskLockDateUtils.formatShortDate(task.dueDateMillis)}  •  الأهمية: ${task.safePriority().arabicLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (task.requiredContent.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "المطلوب التحقق منه: ${task.requiredContent}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Dynamic Page Verification Checklist Grid (e.g. 1..20)
            TaskLockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "قائمة التحقق من الصفحات",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "$acceptedCount / $totalSlots",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val displayTotal = totalSlots.coerceAtMost(60)
                    for (idx in 0 until displayTotal) {
                        val st = task.pageStatuses.getOrNull(idx) ?: "MISSING"
                        val pageLabel = task.displayPageNumber(idx)
                        val (bg, fg, icon) = when (st) {
                            "ACCEPTED" -> Triple(VerdictAcceptedDarkBg, VerdictAcceptedDarkText, Icons.Filled.CheckCircle)
                            "RETAKE" -> Triple(VerdictRetakeDarkBg, VerdictRetakeDarkText, Icons.Filled.Refresh)
                            "DUPLICATE", "REJECTED" -> Triple(VerdictRejectedDarkBg, VerdictRejectedDarkText, Icons.Filled.ErrorOutline)
                            else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, null)
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (icon != null) {
                                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    text = "ص $pageLabel",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fg
                                )
                            }
                        }
                    }
                }
                if (totalSlots > 60) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "وعدد ${totalSlots - 60} خانة إضافية ضمن التقرير الكامل.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Subtasks
            val parsedSubs = task.parsedSubtasks()
            if (parsedSubs.isNotEmpty()) {
                TaskLockCard {
                    Text("المهام الفرعية", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.height(6.dp))
                    parsedSubs.forEachIndexed { idx, (done, label) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = done,
                                onCheckedChange = { onToggleSubtask(task, idx) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.primary,
                                    checkmarkColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            // Actions
            if (task.safeStatus() != TaskStatus.COMPLETED) {
                TaskLockPrimaryButton(
                    text = if (task.safeStatus() == TaskStatus.IN_FOCUS) "متابعة جلسة التركيز" else "ابدأ المهمة الآن (تفعيل القفل)",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { onStartFocus(task) },
                    testTag = "detail_start_focus_button"
                )
                TaskLockOutlinedButton(
                    text = "تصوير الأدلة ($evidenceCount مرفوعة)",
                    icon = Icons.Filled.CameraAlt,
                    onClick = { onOpenCamera(task.id) },
                    testTag = "detail_open_camera_button"
                )
            }
            if (!task.lastAiSummary.isNullOrBlank()) {
                TaskLockOutlinedButton(
                    text = "عرض آخر تقرير تحقق AI",
                    icon = Icons.Filled.Verified,
                    onClick = { onOpenResult(task.id) },
                    testTag = "detail_view_result_button"
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
