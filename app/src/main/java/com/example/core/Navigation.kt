package com.example.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val LOGIN = "login"
    const val CREATE_ACCOUNT = "create_account"
    const val DASHBOARD = "dashboard"
    const val ADD_TASK = "add_task"
    const val TASK_DETAIL = "task_detail/{taskId}"
    const val FOCUS_MODE = "focus_mode/{taskId}"
    const val APP_RULES = "app_rules"
    const val EVIDENCE_CAMERA = "evidence_camera/{taskId}"
    const val AI_ANALYSIS = "ai_analysis/{taskId}"
    const val VERIFICATION_RESULT = "verification_result/{taskId}"
    const val TASK_HISTORY = "task_history"
    const val ACHIEVEMENTS = "achievements"
    const val STATISTICS = "statistics"
    const val SCREEN_TIME = "screen_time"
    const val SETTINGS = "settings"
    const val PERMISSIONS = "permissions"

    fun taskDetail(taskId: String) = "task_detail/$taskId"
    fun focusMode(taskId: String) = "focus_mode/$taskId"
    fun evidenceCamera(taskId: String) = "evidence_camera/$taskId"
    fun aiAnalysis(taskId: String) = "ai_analysis/$taskId"
    fun verificationResult(taskId: String) = "verification_result/$taskId"
}

data class BottomNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val mainBottomNavItems = listOf(
    BottomNavItem(Routes.DASHBOARD, "الرئيسية", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavItem(Routes.APP_RULES, "التطبيقات", Icons.Filled.Block, Icons.Outlined.Block),
    BottomNavItem(Routes.ACHIEVEMENTS, "الإنجازات", Icons.Filled.EmojiEvents, Icons.Outlined.EmojiEvents),
    BottomNavItem(Routes.STATISTICS, "الإحصائيات", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    BottomNavItem(Routes.SETTINGS, "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
)
