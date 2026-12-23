package com.example.statistics

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.example.core.MetricTile
import com.example.core.TaskLockCard
import com.example.core.TaskLockDateUtils
import com.example.core.TaskLockTopBar
import com.example.core.VerdictBadge
import com.example.firebase.FocusSessionRecord
import com.example.firebase.TaskRecord
import com.example.firebase.TaskStatus
import com.example.firebase.UserProfile
import com.example.firebase.VerificationRecord

@Composable
fun StatisticsScreen(
    profile: UserProfile?,
    tasks: List<TaskRecord>,
    sessions: List<FocusSessionRecord>,
    verifications: List<VerificationRecord>
) {
    val completedCount = tasks.count { it.safeStatus() == TaskStatus.COMPLETED }
    val commitmentRate = if (tasks.isEmpty()) 0 else ((completedCount * 100f) / tasks.size).toInt()
    val totalFocusMins = (profile?.totalFocusMinutes ?: 0L).toInt()

    // Last 7 days focus minutes from real Firestore focus_sessions
    val last7Days = (6 downTo 0).map { back ->
        val iso = TaskLockDateUtils.dayIsoOffset(back)
        val mins = sessions.filter { it.focusDate == iso }.sumOf { it.durationSeconds } / 60L
        TaskLockDateUtils.arabicDayLabel(back) to mins.toInt()
    }
    val maxDayMins = last7Days.maxOfOrNull { it.second }?.coerceAtLeast(10) ?: 10

    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "الإحصائيات",
            subtitle = "تحليل التركيز والالتزام الأسبوعي"
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricTile(
                        label = "معدل الالتزام",
                        value = "$commitmentRate%",
                        icon = Icons.Filled.TrendingUp,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "إجمالي التركيز",
                        value = TaskLockDateUtils.formatMinutesArabic(totalFocusMins),
                        icon = Icons.Filled.Schedule,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                TaskLockCard {
                    Text(
                        text = "دقائق التركيز (آخر 7 أيام)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(16.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                    ) {
                        val count = last7Days.size
                        val slotW = size.width / count
                        val barW = slotW * 0.48f
                        last7Days.forEachIndexed { idx, (_, mins) ->
                            val x = idx * slotW + (slotW - barW) / 2f
                            // Background track
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(x, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(14f, 14f)
                            )
                            val ratio = mins.toFloat() / maxDayMins.toFloat()
                            val h = (size.height * ratio).coerceAtLeast(if (mins > 0) 12f else 0f)
                            if (h > 0f) {
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(14f, 14f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        last7Days.forEach { (day, mins) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${mins}د", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                    }
                }
            }

            item {
                TaskLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("الجلسات المكتملة بنجاح", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${sessions.count { it.completed }}", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("خروج طارئ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${sessions.count { it.emergencyExit }}", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (verifications.isNotEmpty()) {
                item {
                    Text(
                        text = "أحدث تقارير التحقق الذكي",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(verifications.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }.take(8), key = { it.id }) { rec ->
                    TaskLockCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = rec.taskTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            VerdictBadge(rec.safeVerdict())
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = rec.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            } else {
                item {
                    TaskLockCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "ستظهر تقارير التحقق الذكي وإحصائياتك الأسبوعية بمجرد إكمال أول جلسة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
