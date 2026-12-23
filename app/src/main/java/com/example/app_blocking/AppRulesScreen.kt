package com.example.app_blocking

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.StatusPill
import com.example.core.TaskLockCard
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockTopBar
import com.example.firebase.AppCategory
import com.example.firebase.AppPolicy
import com.example.firebase.AppRule

@Composable
fun AppRulesScreen(
    userId: String,
    rules: List<AppRule>,
    onTogglePolicy: (AppRule, AppPolicy) -> Unit,
    onAddRule: (AppRule) -> Unit,
    onDeleteRule: (AppRule) -> Unit,
    onOpenScreenTime: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Blocklist, 1 = Whitelist
    var showAddDialog by remember { mutableStateOf(false) }

    val blocked = rules.filter { it.safePolicy() == AppPolicy.BLOCKED }
    val allowed = rules.filter { it.safePolicy() == AppPolicy.ALLOWED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "إدارة التطبيقات",
            subtitle = "القائمة المسموح بها والمحظورة أثناء التركيز",
            trailingAction = {
                IconButton(onClick = onOpenScreenTime, modifier = Modifier.testTag("app_rules_screentime_button")) {
                    Icon(Icons.Filled.Timer, contentDescription = "إدارة وقت التطبيقات")
                }
            }
        )

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            indicator = { positions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("المحظورة (${blocked.size})", style = MaterialTheme.typography.labelLarge) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("المسموح بها (${allowed.size})", style = MaterialTheme.typography.labelLarge) }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TaskLockOutlinedButton(
                    text = if (selectedTab == 0) "إضافة تطبيق لقائمة الحظر" else "إضافة تطبيق تعليمي لقائمة السماح",
                    icon = Icons.Filled.Add,
                    onClick = { showAddDialog = true },
                    testTag = "add_app_rule_button"
                )
            }

            if (selectedTab == 1) {
                item {
                    Text(
                        text = "التطبيقات الأساسية (TASKLOCK، Gemini، المكالمات والطوارئ، الكاميرا) مسموح بها دائمًا ولا يمكن حظرها.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            val list = if (selectedTab == 0) blocked else allowed
            items(list, key = { it.id.ifBlank { it.packageName } }) { rule ->
                TaskLockCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = rule.appLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (rule.lockedEssential) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = "أساسي محمي",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(label = rule.safeCategory().arabicLabel)
                                if (rule.dailyLimitMinutes > 0 && rule.safePolicy() == AppPolicy.BLOCKED) {
                                    StatusPill(label = "${rule.dailyLimitMinutes} د/يوم")
                                }
                            }
                        }

                        if (!rule.lockedEssential) {
                            Switch(
                                checked = rule.safePolicy() == AppPolicy.BLOCKED,
                                onCheckedChange = { isBlocked ->
                                    onTogglePolicy(rule, if (isBlocked) AppPolicy.BLOCKED else AppPolicy.ALLOWED)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                            IconButton(onClick = { onDeleteRule(rule) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف القاعدة")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val installed = remember(showAddDialog) {
            AppCatalogHelper.getLaunchableInstalledApps(context)
                .filter { app -> rules.none { it.packageName == app.packageName } }
                .take(40)
        }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(26.dp),
            title = {
                Text(
                    if (selectedTab == 0) "اختر تطبيقًا لحظره" else "اختر تطبيقًا تعليميًا للسماح به",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (installed.isEmpty()) {
                        item {
                            Text(
                                "لم يتم العثور على تطبيقات إضافية غير مضافة على هذا الجهاز.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(installed, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddRule(
                                            AppRule(
                                                userId = userId,
                                                packageName = app.packageName,
                                                appLabel = app.label,
                                                category = if (selectedTab == 0) AppCategory.OTHER.name else AppCategory.EDUCATION.name,
                                                policy = if (selectedTab == 0) AppPolicy.BLOCKED.name else AppPolicy.ALLOWED.name,
                                                dailyLimitMinutes = if (selectedTab == 0) 30L else 0L,
                                                lockedEssential = false
                                            )
                                        )
                                        showAddDialog = false
                                    }
                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("إغلاق", color = MaterialTheme.colorScheme.onBackground)
                }
            }
        )
    }
}
