package com.example.ai_verification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.TaskLockCard
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockPrimaryButton
import com.example.core.TaskLockTopBar
import com.example.core.VerdictBadge
import com.example.firebase.TaskRecord
import com.example.firebase.VerificationRecord
import com.example.firebase.VerificationVerdict

@Composable
fun VerificationResultScreen(
    task: TaskRecord?,
    latestVerification: VerificationRecord?,
    xpAwarded: Long,
    onDoneToDashboard: () -> Unit,
    onRetakeEvidence: (String) -> Unit,
    onBack: () -> Unit
) {
    val verdict = latestVerification?.safeVerdict()
        ?: task?.safeVerdict()
        ?: VerificationVerdict.NEEDS_REVIEW
    val summary = latestVerification?.summary ?: task?.lastAiSummary ?: "لا يوجد تقرير متاح بعد."
    val accepted = verdict == VerificationVerdict.ACCEPTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "نتيجة التحقق",
            subtitle = task?.title,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TaskLockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VerdictBadge(verdict)
                    Icon(
                        imageVector = if (accepted) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (accepted) "أحسنت! تم إثبات إنجازك وفك القفل." else "تظل قيود التطبيقات سارية حتى استيفاء الأدلة.",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (accepted && xpAwarded > 0) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "حصلت على +$xpAwarded نقطة XP",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            if (latestVerification != null) {
                if (latestVerification.acceptedPages.isNotEmpty()) {
                    ReportListCard("الصفحات المقبولة", latestVerification.acceptedPages)
                }
                if (latestVerification.missingPages.isNotEmpty()) {
                    ReportListCard("الصفحات الناقصة", latestVerification.missingPages)
                }
                if (latestVerification.retakePages.isNotEmpty()) {
                    ReportListCard("صفحات تحتاج إعادة تصوير", latestVerification.retakePages)
                }
                if (latestVerification.duplicateNotes.isNotEmpty()) {
                    ReportListCard("ملاحظات التكرار", latestVerification.duplicateNotes)
                }
                if (latestVerification.rejectionReasons.isNotEmpty()) {
                    ReportListCard("أسباب الرفض / الملاحظات", latestVerification.rejectionReasons)
                }
            }

            if (accepted) {
                TaskLockPrimaryButton(
                    text = "العودة للوحة التحكم",
                    icon = Icons.Filled.CheckCircle,
                    onClick = onDoneToDashboard,
                    testTag = "result_done_button"
                )
            } else {
                TaskLockPrimaryButton(
                    text = "إعادة تصوير / استكمال الأدلة",
                    icon = Icons.Filled.CameraAlt,
                    onClick = { task?.let { onRetakeEvidence(it.id) } },
                    testTag = "result_retake_button"
                )
                TaskLockOutlinedButton(
                    text = "العودة للوحة التحكم",
                    onClick = onDoneToDashboard
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReportListCard(title: String, items: List<String>) {
    TaskLockCard {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        items.forEach { item ->
            Text(
                text = "• $item",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
    }
}
