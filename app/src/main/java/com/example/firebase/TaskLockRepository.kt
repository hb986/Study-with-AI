package com.example.firebase

import android.content.Context
import com.example.R
import com.example.core.HashUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class TaskLockRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")

    private fun checkUser(userId: String) {
        val current = requireUserId()
        check(current == userId) { "تغير المستخدم المسجل؛ تم إلغاء العملية." }
    }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val ex = firestoreError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, operation, path)
            }
            throw error
        }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        checkUser(userId)
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeTasks(userId: String): Flow<List<TaskRecord>> = flow {
        checkUser(userId)
        val path = "users/$userId/tasks"
        emitAll(
            db.collection("users").document(userId).collection("tasks")
                .snapshots()
                .map { snap ->
                    snap.toObjects(TaskRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeAppRules(userId: String): Flow<List<AppRule>> = flow {
        checkUser(userId)
        val path = "users/$userId/app_rules"
        emitAll(
            db.collection("users").document(userId).collection("app_rules")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeVerifications(userId: String): Flow<List<VerificationRecord>> = flow {
        checkUser(userId)
        val path = "users/$userId/verifications"
        emitAll(
            db.collection("users").document(userId).collection("verifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(VerificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    fun observeFocusSessions(userId: String): Flow<List<FocusSessionRecord>> = flow {
        checkUser(userId)
        val path = "users/$userId/focus_sessions"
        emitAll(
            db.collection("users").document(userId).collection("focus_sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(FocusSessionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(userId, OperationType.LIST, path)
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        defaultName: String,
        email: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            checkUser(userId)
            val docRef = db.collection("users").document(userId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = defaultName.trim().ifBlank { "طالب TaskLock" }.take(80)
                val payload = mutableMapOf<String, Any>(
                    "userId" to userId,
                    "displayName" to safeName,
                    "xp" to 0L,
                    "level" to 1L,
                    "streakDays" to 0L,
                    "totalFocusMinutes" to 0L,
                    "tasksCompletedCount" to 0L,
                    "dailyDistractingLimitMinutes" to 60L,
                    "themeMode" to ThemeMode.DARK.name,
                    "strictLockEnabled" to true,
                    "onboardingComplete" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (email.isNotBlank()) payload["email"] = email.take(120)
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileFields(userId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "users/$userId"
        return try {
            checkUser(userId)
            val payload = updates.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(userId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createTask(userId: String, task: TaskRecord): Result<String> {
        var path = "users/$userId/tasks"
        return try {
            checkUser(userId)
            val cleanTitle = task.title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "عنوان المهمة مطلوب" }
            val cleanSubject = task.subject.trim().ifBlank { "عام" }.take(60)
            val reqCount = task.requiredCount.coerceIn(1L, 500L)
            val safeStatuses = List(reqCount.coerceAtMost(200L).toInt()) { "MISSING" }
            val docRef = db.collection("users").document(userId).collection("tasks").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to userId,
                "title" to cleanTitle,
                "description" to task.description.trim().take(1000),
                "subject" to cleanSubject,
                "category" to task.safeCategory().name,
                "requiredCount" to reqCount,
                "pageStart" to task.pageStart.coerceIn(0L, 5000L),
                "pageEnd" to task.pageEnd.coerceIn(0L, 5000L),
                "requiredContent" to task.requiredContent.trim().take(1000),
                "dueDateMillis" to task.dueDateMillis.coerceAtLeast(0L),
                "expectedMinutes" to task.expectedMinutes.coerceIn(1L, 720L),
                "proofType" to task.safeProofType().name,
                "priority" to task.safePriority().name,
                "status" to TaskStatus.PENDING.name,
                "completedUnits" to 0L,
                "elapsedSeconds" to 0L,
                "xpReward" to task.xpReward.coerceIn(20L, 2000L),
                "subtasks" to task.subtasks.take(30),
                "pageStatuses" to safeStatuses,
                "startedAtMillis" to 0L,
                "completedAtMillis" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskFields(userId: String, taskId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            checkUser(userId)
            require(taskId.isNotBlank()) { "معرف المهمة غير صالح" }
            val payload = updates.toMutableMap()
            payload["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(userId).collection("tasks").document(taskId)
                .update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            checkUser(userId)
            require(taskId.isNotBlank())
            db.collection("users").document(userId).collection("tasks").document(taskId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertAppRule(userId: String, rule: AppRule): Result<Unit> {
        val ruleId = HashUtils.safeDocId(rule.packageName)
        val path = "users/$userId/app_rules/$ruleId"
        return try {
            checkUser(userId)
            val docRef = db.collection("users").document(userId).collection("app_rules").document(ruleId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "appLabel" to rule.appLabel.take(80),
                        "category" to rule.safeCategory().name,
                        "policy" to rule.safePolicy().name,
                        "dailyLimitMinutes" to rule.dailyLimitMinutes.coerceIn(0L, 720L),
                        "lockedEssential" to rule.lockedEssential,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "packageName" to rule.packageName.take(160),
                        "appLabel" to rule.appLabel.take(80),
                        "category" to rule.safeCategory().name,
                        "policy" to rule.safePolicy().name,
                        "dailyLimitMinutes" to rule.dailyLimitMinutes.coerceIn(0L, 720L),
                        "lockedEssential" to rule.lockedEssential,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAppRule(userId: String, ruleId: String): Result<Unit> {
        val path = "users/$userId/app_rules/$ruleId"
        return try {
            checkUser(userId)
            db.collection("users").document(userId).collection("app_rules").document(ruleId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addVerification(userId: String, record: VerificationRecord): Result<String> {
        var path = "users/$userId/verifications"
        return try {
            checkUser(userId)
            val docRef = db.collection("users").document(userId).collection("verifications").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to userId,
                "taskId" to record.taskId.take(128),
                "taskTitle" to record.taskTitle.take(120),
                "verdict" to record.safeVerdict().name,
                "summary" to record.summary.ifBlank { "تم إكمال تحليل الأدلة." }.take(2000),
                "rejectionReasons" to record.rejectionReasons.take(20),
                "acceptedPages" to record.acceptedPages.take(200),
                "missingPages" to record.missingPages.take(200),
                "retakePages" to record.retakePages.take(200),
                "duplicateNotes" to record.duplicateNotes.take(30),
                "evidenceCount" to record.evidenceCount.coerceIn(0L, 100L),
                "xpAwarded" to record.xpAwarded.coerceIn(0L, 2000L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addFocusSession(userId: String, session: FocusSessionRecord): Result<Unit> {
        var path = "users/$userId/focus_sessions"
        return try {
            checkUser(userId)
            val docRef = db.collection("users").document(userId).collection("focus_sessions").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to userId,
                "taskId" to session.taskId.take(128),
                "taskTitle" to session.taskTitle.take(120),
                "durationSeconds" to session.durationSeconds.coerceIn(0L, 86400L),
                "focusDate" to session.focusDate.take(20),
                "completed" to session.completed,
                "emergencyExit" to session.emergencyExit,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
