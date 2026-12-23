package com.example.rewards

import com.example.firebase.UserProfile

data class AchievementBadge(
    val id: String,
    val title: String,
    val description: String,
    val requirementLabel: String,
    val unlocked: Boolean
)

object RewardsCalculator {
    const val XP_PER_LEVEL = 500L

    fun levelFromXp(xp: Long): Long = (xp / XP_PER_LEVEL) + 1L

    fun xpIntoCurrentLevel(xp: Long): Long = xp % XP_PER_LEVEL

    fun levelTitle(level: Long): String = when {
        level >= 20 -> "أسطورة الانضباط"
        level >= 12 -> "خبير التركيز"
        level >= 7 -> "منجز متقدم"
        level >= 4 -> "طالب مثابر"
        level >= 2 -> "منطلق ثابت"
        else -> "مبتدئ طموح"
    }

    fun calculateTaskXp(expectedMinutes: Long, requiredCount: Long, priority: String): Long {
        val base = 60L + (expectedMinutes.coerceAtMost(180L) / 2L) + (requiredCount.coerceAtMost(40L) * 8L)
        val multiplier = when (priority) {
            "CRITICAL" -> 1.5
            "HIGH" -> 1.25
            "MEDIUM" -> 1.0
            else -> 0.85
        }
        return (base * multiplier).toLong().coerceIn(50L, 1500L)
    }

    fun buildBadges(profile: UserProfile?): List<AchievementBadge> {
        val tasks = profile?.tasksCompletedCount ?: 0L
        val streak = profile?.streakDays ?: 0L
        val focusMins = profile?.totalFocusMinutes ?: 0L
        val xp = profile?.xp ?: 0L

        return listOf(
            AchievementBadge(
                id = "first_proof",
                title = "أول إثبات حقيقي",
                description = "أنجزت أول مهمة واجتزت التحقق بالذكاء الاصطناعي.",
                requirementLabel = "1 مهمة",
                unlocked = tasks >= 1
            ),
            AchievementBadge(
                id = "streak_3",
                title = "شرارة الالتزام",
                description = "حافظت على إنجاز المهام لثلاثة أيام متتالية.",
                requirementLabel = "3 أيام",
                unlocked = streak >= 3
            ),
            AchievementBadge(
                id = "streak_7",
                title = "أسبوع حديدي",
                description = "سلسلة التزام كاملة لمدة 7 أيام متتالية.",
                requirementLabel = "7 أيام",
                unlocked = streak >= 7
            ),
            AchievementBadge(
                id = "focus_120",
                title = "سيد التركيز",
                description = "أتممت ساعتين كاملتين في وضع التركيز الإلزامي.",
                requirementLabel = "120 دقيقة",
                unlocked = focusMins >= 120
            ),
            AchievementBadge(
                id = "tasks_10",
                title = "عشرة بالأدلة",
                description = "حققت 10 مهام مكتملة وموثقة بالكامل.",
                requirementLabel = "10 مهام",
                unlocked = tasks >= 10
            ),
            AchievementBadge(
                id = "xp_1000",
                title = "نادي الألف نقطة",
                description = "تجاوزت حاجز 1000 نقطة خبرة XP.",
                requirementLabel = "1000 XP",
                unlocked = xp >= 1000
            )
        )
    }
}
