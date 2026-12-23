package com.example.tasks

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.EmptyStatePanel
import com.example.core.StatusPill
import com.example.core.TaskLockCard
import com.example.core.TaskLockDateUtils
import com.example.core.TaskLockTopBar
import com.example.core.VerdictBadge
import com.example.firebase.TaskRecord
import com.example.firebase.TaskStatus

@Composable
fun TaskHistoryScreen(
    tasks: List<TaskRecord>,
    onBack: () -> Unit,
    onOpenTask: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(tasks, query) {
        tasks.filter {
            query.isBlank() ||
                it.title.contains(query, ignoreCase = true) ||
                it.subject.contains(query, ignoreCase = true)
        }.sortedByDescending { it.completedAtMillis.takeIf { ts -> ts > 0L } ?: (it.updatedAt?.toDate()?.time ?: 0L) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "سجل المهام",
            subtitle = "${tasks.count { it.safeStatus() == TaskStatus.COMPLETED }} مكتملة من أصل ${tasks.size}",
            onBack = onBack
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("ابحث بالعنوان أو المادة...") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Filled.History,
                        title = "لا توجد سجلات مطابقة",
                        subtitle = "ستظهر هنا جميع مهامك المكتملة وتقارير التحقق الذكية."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { task ->
                    TaskLockCard(onClick = { onOpenTask(task.id) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(label = task.subject)
                            val verdict = task.safeVerdict()
                            if (verdict != null) VerdictBadge(verdict)
                            else StatusPill(label = task.safeStatus().arabicLabel)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "المدة: ${TaskLockDateUtils.formatClock(task.elapsedSeconds)} • +${task.xpReward} XP",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
