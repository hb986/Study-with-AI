package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskCategory(val arabicLabel: String) {
    STUDY("دراسية"),
    PERSONAL("شخصية")
}

enum class ProofType(val arabicLabel: String, val hint: String) {
    PAGES_SOLVED("صفحات حل", "تصوير كل صفحة محلولة والتحقق من أرقامها"),
    STUDY_SUMMARY_QUIZ("أسئلة / ملخص درس", "حل صفحة واحدة على الأقل مرتبطة بالدرس وتصويرها"),
    EXAM_SOLVED("امتحان كامل", "تصوير جميع صفحات الامتحان مع خطوات الحل"),
    VOCAB_SHEET("كلمات / حفظ", "تصوير ورقة تسميع أو كتابة الكلمات ومعانيها"),
    READING_NOTES("ملاحظات قراءة", "تصوير ملخص أو أفكار رئيسية مكتوبة بخط اليد"),
    ACTIVITY_PHOTO("إثبات نشاط", "صورة واضحة تثبت تنفيذ النشاط المطلوب")
}

enum class TaskPriority(val arabicLabel: String) {
    LOW("منخفضة"),
    MEDIUM("متوسطة"),
    HIGH("عالية"),
    CRITICAL("حرجة")
}

enum class TaskStatus(val arabicLabel: String) {
    PENDING("قيد الانتظار"),
    IN_FOCUS("قيد التركيز"),
    VERIFYING("جاري التحقق"),
    NEEDS_RETAKE("تحتاج إعادة تصوير"),
    COMPLETED("مكتملة")
}

enum class VerificationVerdict(val arabicLabel: String) {
    ACCEPTED("مقبول"),
    REJECTED("مرفوض"),
    NEEDS_REVIEW("يحتاج مراجعة"),
    NEEDS_RETAKE("يحتاج إعادة تصوير")
}

enum class AppPolicy(val arabicLabel: String) {
    BLOCKED("محظور"),
    ALLOWED("مسموح")
}

enum class AppCategory(val arabicLabel: String) {
    SOCIAL("تواصل اجتماعي"),
    VIDEO("فيديو وترفيه"),
    GAMES("ألعاب"),
    EDUCATION("تعليمي"),
    ESSENTIAL("أساسي"),
    OTHER("أخرى")
}

enum class ThemeMode(val arabicLabel: String) {
    DARK("داكن نقي"),
    LIGHT("فاتح أبيض"),
    SYSTEM("حسب النظام")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "طالب TaskLock",
    val email: String = "",
    val xp: Long = 0L,
    val level: Long = 1L,
    val streakDays: Long = 0L,
    val lastCompletedDate: String = "",
    val totalFocusMinutes: Long = 0L,
    val tasksCompletedCount: Long = 0L,
    val dailyDistractingLimitMinutes: Long = 60L,
    val themeMode: String = ThemeMode.DARK.name,
    val strictLockEnabled: Boolean = true,
    val emergencyPinHash: String = "",
    val onboardingComplete: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val subject: String = "عام",
    val category: String = TaskCategory.STUDY.name,
    val requiredCount: Long = 1L,
    val pageStart: Long = 0L,
    val pageEnd: Long = 0L,
    val requiredContent: String = "",
    val dueDateMillis: Long = 0L,
    val expectedMinutes: Long = 45L,
    val proofType: String = ProofType.PAGES_SOLVED.name,
    val priority: String = TaskPriority.HIGH.name,
    val status: String = TaskStatus.PENDING.name,
    val completedUnits: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val xpReward: Long = 100L,
    val subtasks: List<String> = emptyList(),
    val pageStatuses: List<String> = emptyList(),
    val lastVerdict: String? = null,
    val lastAiSummary: String? = null,
    val startedAtMillis: Long = 0L,
    val completedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeCategory(): TaskCategory =
        TaskCategory.entries.firstOrNull { it.name == category } ?: TaskCategory.STUDY

    fun safeProofType(): ProofType =
        ProofType.entries.firstOrNull { it.name == proofType } ?: ProofType.PAGES_SOLVED

    fun safePriority(): TaskPriority =
        TaskPriority.entries.firstOrNull { it.name == priority } ?: TaskPriority.MEDIUM

    fun safeStatus(): TaskStatus =
        TaskStatus.entries.firstOrNull { it.name == status } ?: TaskStatus.PENDING

    fun safeVerdict(): VerificationVerdict? =
        lastVerdict?.let { v -> VerificationVerdict.entries.firstOrNull { it.name == v } }

    fun displayPageNumber(index: Int): Int {
        return if (pageStart > 0 && pageEnd >= pageStart) {
            (pageStart.toInt() + index)
        } else {
            index + 1
        }
    }

    fun parsedSubtasks(): List<Pair<Boolean, String>> = subtasks.map { raw ->
        if (raw.startsWith("1|")) true to raw.removePrefix("1|")
        else if (raw.startsWith("0|")) false to raw.removePrefix("0|")
        else false to raw
    }
}

@Keep
@IgnoreExtraProperties
data class AppRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val packageName: String = "",
    val appLabel: String = "",
    val category: String = AppCategory.OTHER.name,
    val policy: String = AppPolicy.BLOCKED.name,
    val dailyLimitMinutes: Long = 30L,
    val lockedEssential: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safePolicy(): AppPolicy =
        AppPolicy.entries.firstOrNull { it.name == policy } ?: AppPolicy.BLOCKED

    fun safeCategory(): AppCategory =
        AppCategory.entries.firstOrNull { it.name == category } ?: AppCategory.OTHER
}

@Keep
@IgnoreExtraProperties
data class VerificationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val verdict: String = VerificationVerdict.NEEDS_REVIEW.name,
    val summary: String = "",
    val rejectionReasons: List<String> = emptyList(),
    val acceptedPages: List<String> = emptyList(),
    val missingPages: List<String> = emptyList(),
    val retakePages: List<String> = emptyList(),
    val duplicateNotes: List<String> = emptyList(),
    val evidenceCount: Long = 0L,
    val xpAwarded: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun safeVerdict(): VerificationVerdict =
        VerificationVerdict.entries.firstOrNull { it.name == verdict } ?: VerificationVerdict.NEEDS_REVIEW
}

@Keep
@IgnoreExtraProperties
data class FocusSessionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val durationSeconds: Long = 0L,
    val focusDate: String = "",
    val completed: Boolean = false,
    val emergencyExit: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)
