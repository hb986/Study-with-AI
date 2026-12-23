package com.example.app_blocking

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
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.EmptyStatePanel
import com.example.core.TaskLockCard
import com.example.core.TaskLockDateUtils
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockTopBar
import com.example.firebase.AppPolicy
import com.example.firebase.AppRule

@Composable
fun ScreenTimeScreen(
    rules: List<AppRule>,
    dailyBudgetMinutes: Long,
    onUpdateDailyBudget: (Long) -> Unit,
    onUpdateAppLimit: (AppRule, Long) -> Unit,
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val hasUsagePerm = remember { UsageStatsHelper.hasUsageStatsPermission(context) }
    val labelsMap = remember(rules) { rules.associate { it.packageName to it.appLabel } }
    val usageItems = remember(hasUsagePerm, labelsMap) {
        if (hasUsagePerm) UsageStatsHelper.getTodayUsageStats(context, labelsMap) else emptyList()
    }
    var budgetSlider by remember(dailyBudgetMinutes) { mutableFloatStateOf(dailyBudgetMinutes.toFloat()) }
    val totalUsedToday = usageItems.sumOf { it.foregroundMinutes }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "إدارة وقت التطبيقات",
            subtitle = "مراقبة الاستخدام والحد اليومي",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                TaskLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("الميزانية اليومية للمشتتات", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            text = TaskLockDateUtils.formatMinutesArabic(budgetSlider.toInt()),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Slider(
                        value = budgetSlider,
                        onValueChange = { budgetSlider = it },
                        onValueChangeFinished = { onUpdateDailyBudget(budgetSlider.toLong()) },
                        valueRange = 15f..240f,
                        steps = 14,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    if (hasUsagePerm) {
                        val ratio = if (dailyBudgetMinutes <= 0) 0f else (totalUsedToday.toFloat() / dailyBudgetMinutes.toFloat()).coerceIn(0f, 1f)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "إجمالي الاستخدام المرصود اليوم: ${TaskLockDateUtils.formatMinutesArabic(totalUsedToday)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!hasUsagePerm) {
                item {
                    TaskLockCard {
                        EmptyStatePanel(
                            icon = Icons.Filled.Security,
                            title = "إذن إحصائيات الاستخدام غير مفعّل",
                            subtitle = "لتتبع وقت استخدام التطبيقات الفعلي ورصد فتح التطبيقات المحظورة أثناء التركيز، فعّل إذن Usage Access من إعدادات النظام."
                        )
                        TaskLockOutlinedButton(
                            text = "فتح إدارة الصلاحيات",
                            onClick = onOpenPermissions
                        )
                    }
                }
            } else if (usageItems.isNotEmpty()) {
                item {
                    Text(
                        text = "استخدام اليوم حسب التطبيق",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(usageItems, key = { it.packageName }) { item ->
                    TaskLockCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.appLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                            Text(
                                TaskLockDateUtils.formatMinutesArabic(item.foregroundMinutes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "الحد اليومي لكل تطبيق محظور",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(rules.filter { it.safePolicy() == AppPolicy.BLOCKED }, key = { it.id.ifBlank { it.packageName } }) { rule ->
                var appSlider by remember(rule.dailyLimitMinutes) { mutableFloatStateOf(rule.dailyLimitMinutes.toFloat()) }
                TaskLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(rule.appLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                        Text(
                            "${appSlider.toInt()} دقيقة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = appSlider,
                        onValueChange = { appSlider = it },
                        onValueChangeFinished = { onUpdateAppLimit(rule, appSlider.toLong()) },
                        valueRange = 0f..120f,
                        steps = 11,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }
    }
}
