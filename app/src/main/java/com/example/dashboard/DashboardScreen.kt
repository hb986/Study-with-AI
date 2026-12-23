package com.example.dashboard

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.EmptyStatePanel
import com.example.core.ErrorBanner
import com.example.core.MetricTile
import com.example.core.StatusPill
import com.example.core.TaskLockCard
import com.example.core.TaskLockDateUtils
import com.example.core.TaskLockPrimaryButton
import com.example.core.UiState
import com.example.data.local.ActiveFocusEntity
import com.example.firebase.TaskRecord
import com.example.firebase.TaskStatus
import com.example.firebase.UserProfile

@Composable
fun DashboardScreen(
    profileState: UiState<UserProfile?>,
    tasksState: UiState<List<TaskRecord>>,
    activeFocus: ActiveFocusEntity?,
    onAddTask: () -> Unit,
    onOpenTask: (String) -> Unit,
    onStartTask: (TaskRecord) -> Unit,
    onResumeFocus: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenScreenTime: () -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val displayName = profile?.displayName?.ifBlank { "طالب" } ?: "طالب"

    val completedCount = tasks.count { it.safeStatus() == TaskStatus.COMPLETED }
    val remainingTasks = tasks.filter { it.safeStatus() != TaskStatus.COMPLETED }
        .sortedWith(
            compareByDescending<TaskRecord> { it.safeStatus() == TaskStatus.IN_FOCUS }
                .thenByDescending { it.safePriority().ordinal }
        )
    val totalCount = tasks.size
    val progressRatio = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()
    val completionPercent = (progressRatio * 100).toInt()
    val nextTask = remainingTasks.firstOrNull()

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Greeting Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "مرحبًا، $displayName",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = TaskLockDateUtils.todayArabic(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        IconButton(
                            onClick = onOpenScreenTime,
                            modifier = Modifier.testTag("dashboard_screentime_button")
                        ) {
                            Icon(
                                Icons.Filled.Timer,
                                contentDescription = "إدارة وقت التطبيقات",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(
                            onClick = onOpenHistory,
                            modifier = Modifier.testTag("dashboard_history_button")
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = "سجل المهام",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            if (tasksState is UiState.Error) {
                item { ErrorBanner(message = tasksState.message) }
            }

            // Active Focus Banner (survives restart!)
            if (activeFocus != null && activeFocus.strictLockActive) {
                item {
                    TaskLockCard(
                        containerColor = MaterialTheme.colorScheme.primary,
                        borderColor = MaterialTheme.colorScheme.primary,
                        onClick = { onResumeFocus(activeFocus.taskId) },
                        modifier = Modifier.testTag("active_focus_resume_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "جلسة تركيز نشطة الآن",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Text(
                                    text = activeFocus.taskTitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            StatusPill(label = "متابعة", highlighted = false)
                        }
                    }
                }
            }

            // Daily Commitment Hero Card
            item {
                TaskLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "نسبة الإنجاز اليومية",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "$completionPercent%",
                                style = MaterialTheme.typography.displayLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${profile?.streakDays ?: 0} يوم التزام",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { progressRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "إجمالي المهام: $totalCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "المكتملة: $completedCount  •  المتبقية: ${remainingTasks.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Metrics Grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MetricTile(
                        label = "وقت التركيز",
                        value = TaskLockDateUtils.formatMinutesArabic((profile?.totalFocusMinutes ?: 0L).toInt()),
                        icon = Icons.Filled.Schedule,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = "نقاط XP",
                        value = "${profile?.xp ?: 0}",
                        sublabel = "مستوى ${profile?.level ?: 1}",
                        icon = Icons.Filled.TaskAlt,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Next Task Card
            if (nextTask != null) {
                item {
                    TaskLockCard(onClick = { onOpenTask(nextTask.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "المهمة التالية",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusPill(label = nextTask.safePriority().arabicLabel)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = nextTask.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${nextTask.subject} • ${nextTask.safeProofType().arabicLabel} • ${nextTask.expectedMinutes} دقيقة",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        TaskLockPrimaryButton(
                            text = "ابدأ المهمة الآن",
                            icon = Icons.Filled.PlayArrow,
                            onClick = { onStartTask(nextTask) },
                            testTag = "dashboard_start_next_task_button"
                        )
                    }
                }
            }

            // Section Title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "مهام اليوم",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "+ إضافة مهمة",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onAddTask)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            if (tasks.isEmpty() && tasksState is UiState.Success) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.AssignmentTurnedIn,
                        title = "لا توجد مهام بعد",
                        subtitle = "أضف أول مهمة دراسية أو شخصية وحدد دليل الإنجاز المطلوب لبدء جلسة التركيز الإلزامي.",
                        actionLabel = "إضافة مهمة جديدة",
                        onAction = onAddTask
                    )
                }
            } else {
                items(remainingTasks.ifEmpty { tasks }, key = { it.id }) { task ->
                    DashboardTaskRow(
                        task = task,
                        onOpen = { onOpenTask(task.id) },
                        onStart = { onStartTask(task) }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = onAddTask,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 20.dp)
                .size(58.dp)
                .testTag("dashboard_add_task_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "إضافة مهمة جديدة")
        }
    }
}

@Composable
private fun DashboardTaskRow(
    task: TaskRecord,
    onOpen: () -> Unit,
    onStart: () -> Unit
) {
    val accepted = task.pageStatuses.count { it == "ACCEPTED" }
    val total = task.requiredCount.toInt().coerceAtLeast(1)
    TaskLockCard(onClick = onOpen, modifier = Modifier.testTag("task_item_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(label = task.subject)
                    StatusPill(
                        label = task.safeStatus().arabicLabel,
                        highlighted = task.safeStatus() == TaskStatus.IN_FOCUS
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${accepted}/$total خانة • ${task.expectedMinutes} د • +${task.xpReward} XP",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (task.safeStatus() != TaskStatus.COMPLETED) {
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onStart,
                    modifier = Modifier.testTag("task_quick_start_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "ابدأ المهمة",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
