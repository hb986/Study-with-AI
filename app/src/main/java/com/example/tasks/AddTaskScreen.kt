package com.example.tasks

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.ErrorBanner
import com.example.core.TaskLockCard
import com.example.core.TaskLockPrimaryButton
import com.example.core.TaskLockTopBar
import com.example.firebase.ProofType
import com.example.firebase.TaskCategory
import com.example.firebase.TaskPriority
import com.example.firebase.TaskRecord

@Composable
fun AddTaskScreen(
    userId: String,
    onBack: () -> Unit,
    onSaveTask: (TaskRecord) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("الرياضيات") }
    var category by remember { mutableStateOf(TaskCategory.STUDY) }
    var pageStartText by remember { mutableStateOf("1") }
    var pageEndText by remember { mutableStateOf("20") }
    var requiredCountText by remember { mutableStateOf("20") }
    var requiredContent by remember { mutableStateOf("") }
    var expectedMinutesText by remember { mutableStateOf("45") }
    var dueDaysOffset by remember { mutableStateOf(0) }
    var proofType by remember { mutableStateOf(ProofType.PAGES_SOLVED) }
    var priority by remember { mutableStateOf(TaskPriority.HIGH) }
    var newSubtask by remember { mutableStateOf("") }
    val subtasks = remember { mutableStateListOf<String>() }
    var validationError by remember { mutableStateOf<String?>(null) }

    val subjectPresets = listOf("الرياضيات", "الفيزياء", "الكيمياء", "الأحياء", "الإنجليزية", "العربية", "قراءة", "مهارة")

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "إضافة مهمة جديدة",
            subtitle = "حدد المطلوب ونوع إثبات الإنجاز",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (validationError != null) {
                ErrorBanner(message = validationError!!)
            }

            TaskLockCard {
                Text("البيانات الأساسية", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text("عنوان المهمة *") },
                    placeholder = { Text("مثال: حل الأسئلة من صفحة 1 إلى 20") },
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("وصف المهمة") },
                    placeholder = { Text("تفاصيل إضافية لتوضيح المطلوب...") },
                    minLines = 2,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("task_desc_input")
                )
                Spacer(Modifier.height(12.dp))
                Text("التصنيف", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TaskCategory.entries.forEach { cat ->
                        SelectableChip(
                            label = cat.arabicLabel,
                            selected = category == cat,
                            onClick = { category = cat }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("المادة / المجال", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subjectPresets.forEach { preset ->
                        SelectableChip(
                            label = preset,
                            selected = subject == preset,
                            onClick = { subject = preset }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("اسم المادة المخصص") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            TaskLockCard {
                Text("الصفحات والمحتوى المطلوب", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pageStartText,
                        onValueChange = {
                            pageStartText = it.filter(Char::isDigit)
                            val s = pageStartText.toIntOrNull() ?: 0
                            val e = pageEndText.toIntOrNull() ?: 0
                            if (s > 0 && e >= s) requiredCountText = ((e - s) + 1).toString()
                        },
                        label = { Text("من صفحة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pageEndText,
                        onValueChange = {
                            pageEndText = it.filter(Char::isDigit)
                            val s = pageStartText.toIntOrNull() ?: 0
                            val e = pageEndText.toIntOrNull() ?: 0
                            if (s > 0 && e >= s) requiredCountText = ((e - s) + 1).toString()
                        },
                        label = { Text("إلى صفحة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = requiredCountText,
                        onValueChange = { requiredCountText = it.filter(Char::isDigit) },
                        label = { Text("عدد الصفحات / الأسئلة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = expectedMinutesText,
                        onValueChange = { expectedMinutesText = it.filter(Char::isDigit) },
                        label = { Text("المدة (دقيقة)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = requiredContent,
                    onValueChange = { requiredContent = it },
                    label = { Text("المحتوى المطلوب التحقق منه") },
                    placeholder = { Text("مثال: حل تمارين الوحدة الأولى بخط واضح") },
                    minLines = 2,
                    shape = RoundedCornerShape(18.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            TaskLockCard {
                Text("نوع الإثبات والأهمية وموعد التسليم", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(10.dp))
                ProofType.entries.forEach { pt ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (proofType == pt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (proofType == pt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { proofType = pt }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = pt.arabicLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (proofType == pt) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = pt.hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (proofType == pt) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("الأولوية", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaskPriority.entries.forEach { p ->
                        SelectableChip(label = p.arabicLabel, selected = priority == p, onClick = { priority = p })
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("موعد التسليم", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "اليوم", 1 to "غدًا", 3 to "بعد 3 أيام", 7 to "أسبوع").forEach { (days, label) ->
                        SelectableChip(label = label, selected = dueDaysOffset == days, onClick = { dueDaysOffset = days })
                    }
                }
            }

            TaskLockCard {
                Text("المهام الفرعية (اختياري)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newSubtask,
                        onValueChange = { newSubtask = it },
                        label = { Text("أضف جزءًا أو مهمة فرعية") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val clean = newSubtask.trim()
                            if (clean.isNotEmpty() && subtasks.size < 30) {
                                subtasks.add("0|$clean")
                                newSubtask = ""
                            }
                        }
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "إضافة مهمة فرعية")
                    }
                }
                subtasks.forEachIndexed { idx, raw ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "• ${raw.removePrefix("0|").removePrefix("1|")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { subtasks.removeAt(idx) }) {
                            Icon(Icons.Filled.Close, contentDescription = "حذف المهمة الفرعية")
                        }
                    }
                }
            }

            TaskLockPrimaryButton(
                text = "حفظ المهمة",
                icon = Icons.Filled.Save,
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isEmpty()) {
                        validationError = "يرجى كتابة عنوان المهمة أولاً."
                        return@TaskLockPrimaryButton
                    }
                    val reqCount = (requiredCountText.toLongOrNull() ?: 1L).coerceIn(1L, 200L)
                    val pStart = (pageStartText.toLongOrNull() ?: 0L).coerceIn(0L, 5000L)
                    val pEnd = (pageEndText.toLongOrNull() ?: 0L).coerceIn(0L, 5000L)
                    val expected = (expectedMinutesText.toLongOrNull() ?: 45L).coerceIn(1L, 720L)
                    val dueMillis = System.currentTimeMillis() + (dueDaysOffset * 86_400_000L)
                    onSaveTask(
                        TaskRecord(
                            userId = userId,
                            title = cleanTitle,
                            description = description.trim(),
                            subject = subject.trim().ifBlank { "عام" },
                            category = category.name,
                            requiredCount = reqCount,
                            pageStart = pStart,
                            pageEnd = pEnd,
                            requiredContent = requiredContent.trim(),
                            dueDateMillis = dueMillis,
                            expectedMinutes = expected,
                            proofType = proofType.name,
                            priority = priority.name,
                            subtasks = subtasks.toList()
                        )
                    )
                },
                testTag = "save_task_button"
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}
