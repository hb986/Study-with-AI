package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai_verification.AiProofResult
import com.example.ai_verification.GeminiVerificationService
import com.example.app_blocking.AppCatalogHelper
import com.example.app_blocking.FocusGuardService
import com.example.core.HashUtils
import com.example.core.TaskLockDateUtils
import com.example.core.UiState
import com.example.data.local.ActiveFocusEntity
import com.example.data.local.EvidencePhotoEntity
import com.example.data.local.TaskLockLocalDb
import com.example.data.local.UserPreferences
import com.example.evidence_camera.ImageProcessor
import com.example.firebase.AppPolicy
import com.example.firebase.AppRule
import com.example.firebase.FocusSessionRecord
import com.example.firebase.TaskLockRepository
import com.example.firebase.TaskRecord
import com.example.firebase.TaskStatus
import com.example.firebase.UserProfile
import com.example.firebase.VerificationRecord
import com.example.firebase.VerificationVerdict
import com.example.rewards.RewardsCalculator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "MainVM"
private const val STOP_TIMEOUT_MILLIS = 5000L

sealed interface AiVerificationUiState {
    data object Idle : AiVerificationUiState
    data class Analyzing(val progressMessage: String) : AiVerificationUiState
    data class Completed(val taskId: String, val record: VerificationRecord, val xpAwarded: Long) : AiVerificationUiState
    data class Error(val message: String) : AiVerificationUiState
}

sealed interface TutorUiState {
    data object Idle : TutorUiState
    data object Loading : TutorUiState
    data class Streaming(val text: String) : TutorUiState
    data class Success(val text: String) : TutorUiState
    data class Error(val message: String) : TutorUiState
}

class MainViewModel(
    private val appContext: Context,
    private val repository: TaskLockRepository,
    private val localDb: TaskLockLocalDb,
    private val prefs: UserPreferences,
    private val aiService: GeminiVerificationService,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String
) : ViewModel() {

    private fun <T> Flow<T>.toSafeUiState(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing $label", root)
                emit(UiState.Error(root.message ?: "تعذر تحميل $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeProfile(currentUserId).toSafeUiState("الملف الشخصي")

    val tasksState: StateFlow<UiState<List<TaskRecord>>> =
        repository.observeTasks(currentUserId).toSafeUiState("المهام")

    val appRulesState: StateFlow<UiState<List<AppRule>>> =
        repository.observeAppRules(currentUserId).toSafeUiState("قواعد التطبيقات")

    val verificationsState: StateFlow<UiState<List<VerificationRecord>>> =
        repository.observeVerifications(currentUserId).toSafeUiState("تقارير التحقق")

    val focusSessionsState: StateFlow<UiState<List<FocusSessionRecord>>> =
        repository.observeFocusSessions(currentUserId).toSafeUiState("جلسات التركيز")

    val activeFocus: StateFlow<ActiveFocusEntity?> =
        localDb.activeFocusDao().observeActive()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val consentPhotoAi: StateFlow<Boolean> =
        prefs.consentPhotoAi.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    private val _selectedTaskId = MutableStateFlow<String?>(null)
    val selectedTaskId: StateFlow<String?> = _selectedTaskId.asStateFlow()

    private val _evidencePhotos = MutableStateFlow<List<EvidencePhotoEntity>>(emptyList())
    val evidencePhotos: StateFlow<List<EvidencePhotoEntity>> = _evidencePhotos.asStateFlow()

    private val _verificationState = MutableStateFlow<AiVerificationUiState>(AiVerificationUiState.Idle)
    val verificationState: StateFlow<AiVerificationUiState> = _verificationState.asStateFlow()

    private val _tutorState = MutableStateFlow<TutorUiState>(TutorUiState.Idle)
    val tutorState: StateFlow<TutorUiState> = _tutorState.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, initialDisplayName, initialEmail)
            seedDefaultAppRulesIfEmpty()
        }
    }

    private suspend fun seedDefaultAppRulesIfEmpty() {
        val currentRules = (appRulesState.value as? UiState.Success)?.data
        if (currentRules != null && currentRules.isNotEmpty()) return
        // Seed once when no rules exist yet
        val defaults = AppCatalogHelper.defaultRules(appContext, currentUserId)
        defaults.forEach { rule ->
            repository.upsertAppRule(currentUserId, rule)
        }
    }

    fun selectTask(taskId: String) {
        _selectedTaskId.value = taskId
        viewModelScope.launch {
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(taskId)
        }
    }

    fun clearMessages() {
        _toastMessage.value = null
        _actionError.value = null
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch {
            prefs.setThemeMode(mode)
            repository.updateProfileFields(currentUserId, mapOf("themeMode" to mode))
        }
    }

    fun completeOnboarding(displayName: String) {
        viewModelScope.launch {
            val clean = displayName.trim().ifBlank { "طالب TaskLock" }.take(80)
            repository.updateProfileFields(
                currentUserId,
                mapOf("displayName" to clean, "onboardingComplete" to true)
            )
            seedDefaultAppRulesIfEmpty()
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            val clean = name.trim().take(80)
            if (clean.isEmpty()) return@launch
            val res = repository.updateProfileFields(currentUserId, mapOf("displayName" to clean))
            if (res.isSuccess) _toastMessage.value = "تم تحديث الاسم بنجاح"
            else _actionError.value = "تعذر تحديث الاسم"
        }
    }

    fun updateStrictLock(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProfileFields(currentUserId, mapOf("strictLockEnabled" to enabled))
        }
    }

    fun updateDailyDistractingLimit(minutes: Long) {
        viewModelScope.launch {
            repository.updateProfileFields(
                currentUserId,
                mapOf("dailyDistractingLimitMinutes" to minutes.coerceIn(0L, 720L))
            )
        }
    }

    fun setEmergencyPin(pin: String) {
        viewModelScope.launch {
            val clean = pin.trim()
            if (clean.length < 4) {
                _actionError.value = "الرمز يجب أن يكون 4 أرقام على الأقل"
                return@launch
            }
            val hash = HashUtils.sha256Text(clean)
            val res = repository.updateProfileFields(currentUserId, mapOf("emergencyPinHash" to hash))
            if (res.isSuccess) _toastMessage.value = "تم حفظ رمز الطوارئ بأمان"
            else _actionError.value = "تعذر حفظ رمز الطوارئ"
        }
    }

    fun acceptAiPhotoConsent() {
        viewModelScope.launch { prefs.setConsentPhotoAi(true) }
    }

    fun createTask(
        task: TaskRecord,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val xp = RewardsCalculator.calculateTaskXp(
                task.expectedMinutes,
                task.requiredCount,
                task.priority
            )
            val res = repository.createTask(currentUserId, task.copy(xpReward = xp))
            res.onSuccess { id ->
                _toastMessage.value = "تم إنشاء المهمة بنجاح"
                selectTask(id)
                onCreated(id)
            }.onFailure { err ->
                _actionError.value = err.localizedMessage ?: "تعذر حفظ المهمة"
            }
        }
    }

    fun toggleSubtask(task: TaskRecord, index: Int) {
        viewModelScope.launch {
            val mutable = task.subtasks.toMutableList()
            if (index !in mutable.indices) return@launch
            val current = mutable[index]
            mutable[index] = if (current.startsWith("1|")) "0|" + current.removePrefix("1|")
            else "1|" + current.removePrefix("0|")
            repository.updateTaskFields(currentUserId, task.id, mapOf("subtasks" to mutable))
        }
    }

    fun deleteTask(taskId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val active = localDb.activeFocusDao().getActive()
            if (active?.taskId == taskId) {
                localDb.activeFocusDao().clearActive()
                FocusGuardService.stop(appContext)
            }
            val photos = localDb.evidencePhotoDao().getForTask(taskId)
            photos.forEach { ImageProcessor.deleteFile(it.filePath) }
            localDb.evidencePhotoDao().deleteForTask(taskId)
            val res = repository.deleteTask(currentUserId, taskId)
            if (res.isSuccess) {
                _toastMessage.value = "تم حذف المهمة"
                onDeleted()
            } else {
                _actionError.value = "تعذر حذف المهمة"
            }
        }
    }

    fun startFocusSession(task: TaskRecord, onStarted: () -> Unit) {
        viewModelScope.launch {
            val rules = (appRulesState.value as? UiState.Success)?.data.orEmpty()
            val blocked = rules.filter { it.safePolicy() == AppPolicy.BLOCKED && !it.lockedEssential }
                .map { it.packageName }
                .joinToString(",")
            val allowed = rules.filter { it.safePolicy() == AppPolicy.ALLOWED || it.lockedEssential }
                .map { it.packageName }
                .joinToString(",")
            val now = System.currentTimeMillis()
            val strictOn = (profileState.value as? UiState.Success)?.data?.strictLockEnabled ?: true

            localDb.activeFocusDao().saveActive(
                ActiveFocusEntity(
                    taskId = task.id,
                    taskTitle = task.title,
                    expectedMinutes = task.expectedMinutes.toInt().coerceAtLeast(1),
                    startedAtMillis = now,
                    elapsedOffsetSeconds = task.elapsedSeconds,
                    strictLockActive = strictOn,
                    blockedPackagesCsv = blocked,
                    allowedPackagesCsv = allowed
                )
            )
            repository.updateTaskFields(
                currentUserId,
                task.id,
                mapOf(
                    "status" to TaskStatus.IN_FOCUS.name,
                    "startedAtMillis" to if (task.startedAtMillis > 0L) task.startedAtMillis else now
                )
            )
            if (strictOn) {
                FocusGuardService.start(appContext, task.title)
            }
            selectTask(task.id)
            onStarted()
        }
    }

    fun emergencyExitFocus(reason: String, pinInput: String, onExited: () -> Unit) {
        viewModelScope.launch {
            val profile = (profileState.value as? UiState.Success)?.data
            val storedHash = profile?.emergencyPinHash.orEmpty()
            if (storedHash.isNotEmpty() && HashUtils.sha256Text(pinInput.trim()) != storedHash) {
                _actionError.value = "رمز الطوارئ غير صحيح"
                return@launch
            }
            val active = localDb.activeFocusDao().getActive()
            if (active != null) {
                val elapsed = active.elapsedOffsetSeconds +
                    ((System.currentTimeMillis() - active.startedAtMillis) / 1000L).coerceAtLeast(0L)
                repository.addFocusSession(
                    currentUserId,
                    FocusSessionRecord(
                        userId = currentUserId,
                        taskId = active.taskId,
                        taskTitle = active.taskTitle,
                        durationSeconds = elapsed,
                        focusDate = TaskLockDateUtils.todayIso(),
                        completed = false,
                        emergencyExit = true
                    )
                )
                repository.updateTaskFields(
                    currentUserId,
                    active.taskId,
                    mapOf(
                        "status" to TaskStatus.PENDING.name,
                        "elapsedSeconds" to elapsed,
                        "lastAiSummary" to "خروج طارئ: ${reason.ifBlank { "ظرف طارئ" }}"
                    )
                )
            }
            localDb.activeFocusDao().clearActive()
            FocusGuardService.stop(appContext)
            _toastMessage.value = "تم تفعيل الخروج الطارئ وإلغاء القفل بأمان"
            onExited()
        }
    }

    // --- Evidence Camera Operations ---
    fun addEvidenceFromBitmap(task: TaskRecord, bitmap: Bitmap, enhanceContrast: Boolean = false) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                ImageProcessor.saveFromBitmap(appContext, task.id, bitmap, 0, enhanceContrast)
            }
            val existing = localDb.evidencePhotoDao().getForTask(task.id)
            val nextPageIndex = existing.size
            val assignedPage = task.displayPageNumber(nextPageIndex)
            val isDup = existing.any { it.sha256Hash == saved.sha256Hash }
            val entity = EvidencePhotoEntity(
                id = saved.id,
                taskId = task.id,
                filePath = saved.filePath,
                assignedPage = assignedPage,
                sortOrder = nextPageIndex,
                sha256Hash = saved.sha256Hash,
                rotationDegrees = 0,
                enhancedContrast = enhanceContrast,
                status = if (isDup) "DUPLICATE" else "PENDING",
                aiNote = if (isDup) "صورة مكررة مطابقة لصورة سابقة" else "",
                capturedAtMillis = System.currentTimeMillis()
            )
            localDb.evidencePhotoDao().upsert(entity)
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(task.id)
            if (isDup) {
                _toastMessage.value = "تنبيه: هذه الصورة مطابقة لصورة مرفوعة مسبقًا"
            }
        }
    }

    fun addEvidenceFromUris(task: TaskRecord, uris: List<Uri>) {
        viewModelScope.launch {
            var duplicates = 0
            val current = localDb.evidencePhotoDao().getForTask(task.id).toMutableList()
            uris.forEach { uri ->
                val saved = withContext(Dispatchers.IO) {
                    ImageProcessor.saveFromUri(appContext, task.id, uri, false)
                } ?: return@forEach
                val isDup = current.any { it.sha256Hash == saved.sha256Hash }
                if (isDup) duplicates++
                val idx = current.size
                val entity = EvidencePhotoEntity(
                    id = saved.id,
                    taskId = task.id,
                    filePath = saved.filePath,
                    assignedPage = task.displayPageNumber(idx),
                    sortOrder = idx,
                    sha256Hash = saved.sha256Hash,
                    rotationDegrees = 0,
                    enhancedContrast = false,
                    status = if (isDup) "DUPLICATE" else "PENDING",
                    aiNote = if (isDup) "تكرار ملف مطابق" else "",
                    capturedAtMillis = System.currentTimeMillis()
                )
                localDb.evidencePhotoDao().upsert(entity)
                current.add(entity)
            }
            _evidencePhotos.value = current
            if (duplicates > 0) _toastMessage.value = "تم اكتشاف $duplicates صورة مكررة"
        }
    }

    fun rotateEvidence(photo: EvidencePhotoEntity) {
        viewModelScope.launch {
            val newHash = withContext(Dispatchers.IO) {
                ImageProcessor.rotateAndSave(photo.filePath, 90, photo.enhancedContrast)
            } ?: return@launch
            localDb.evidencePhotoDao().upsert(
                photo.copy(
                    rotationDegrees = (photo.rotationDegrees + 90) % 360,
                    sha256Hash = newHash
                )
            )
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(photo.taskId)
        }
    }

    fun toggleEnhanceEvidence(photo: EvidencePhotoEntity) {
        viewModelScope.launch {
            val next = !photo.enhancedContrast
            val newHash = withContext(Dispatchers.IO) {
                ImageProcessor.rotateAndSave(photo.filePath, 0, next)
            } ?: return@launch
            localDb.evidencePhotoDao().upsert(photo.copy(enhancedContrast = next, sha256Hash = newHash))
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(photo.taskId)
        }
    }

    fun updateEvidencePageNumber(photo: EvidencePhotoEntity, pageNumber: Int) {
        viewModelScope.launch {
            localDb.evidencePhotoDao().upsert(photo.copy(assignedPage = pageNumber.coerceAtLeast(1)))
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(photo.taskId)
        }
    }

    fun moveEvidenceOrder(photo: EvidencePhotoEntity, moveUp: Boolean) {
        viewModelScope.launch {
            val list = localDb.evidencePhotoDao().getForTask(photo.taskId).toMutableList()
            val idx = list.indexOfFirst { it.id == photo.id }
            if (idx == -1) return@launch
            val target = if (moveUp) idx - 1 else idx + 1
            if (target !in list.indices) return@launch
            val swapped = list[target]
            list[target] = list[idx].copy(sortOrder = target)
            list[idx] = swapped.copy(sortOrder = idx)
            localDb.evidencePhotoDao().upsertAll(list)
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(photo.taskId)
        }
    }

    fun deleteEvidence(photo: EvidencePhotoEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { ImageProcessor.deleteFile(photo.filePath) }
            localDb.evidencePhotoDao().deleteById(photo.id)
            _evidencePhotos.value = localDb.evidencePhotoDao().getForTask(photo.taskId)
        }
    }

    // --- AI Verification ---
    fun runAiVerification(task: TaskRecord, onFinished: () -> Unit) {
        viewModelScope.launch {
            val photos = localDb.evidencePhotoDao().getForTask(task.id)
            if (photos.isEmpty()) {
                _verificationState.value = AiVerificationUiState.Error("لم يتم تصوير أي دليل بعد. أضف صورة واحدة على الأقل.")
                return@launch
            }
            _verificationState.value = AiVerificationUiState.Analyzing("جاري تجهيز الصور والتحقق من البصمة الرقمية…")
            repository.updateTaskFields(currentUserId, task.id, mapOf("status" to TaskStatus.VERIFYING.name))
            try {
                val result: AiProofResult = aiService.verifyEvidence(
                    task = task,
                    photos = photos,
                    onStreamProgress = { msg ->
                        _verificationState.value = AiVerificationUiState.Analyzing(msg)
                    }
                )

                val acceptedCount = result.pageStatuses.count { it == "ACCEPTED" }.toLong()
                val active = localDb.activeFocusDao().getActive()
                val elapsed = if (active?.taskId == task.id) {
                    active.elapsedOffsetSeconds +
                        ((System.currentTimeMillis() - active.startedAtMillis) / 1000L).coerceAtLeast(0L)
                } else {
                    task.elapsedSeconds
                }

                val isAccepted = result.verdict == VerificationVerdict.ACCEPTED
                val xpAwarded = if (isAccepted && task.safeStatus() != TaskStatus.COMPLETED) task.xpReward else 0L

                val record = VerificationRecord(
                    userId = currentUserId,
                    taskId = task.id,
                    taskTitle = task.title,
                    verdict = result.verdict.name,
                    summary = result.summary,
                    rejectionReasons = result.rejectionReasons,
                    acceptedPages = result.acceptedPages,
                    missingPages = result.missingPages,
                    retakePages = result.retakePages,
                    duplicateNotes = result.duplicateNotes,
                    evidenceCount = photos.size.toLong(),
                    xpAwarded = xpAwarded
                )
                repository.addVerification(currentUserId, record)

                val newTaskStatus = if (isAccepted) TaskStatus.COMPLETED.name else TaskStatus.NEEDS_RETAKE.name
                val taskUpdates = mutableMapOf<String, Any>(
                    "status" to newTaskStatus,
                    "completedUnits" to acceptedCount.coerceAtMost(task.requiredCount),
                    "elapsedSeconds" to elapsed,
                    "pageStatuses" to result.pageStatuses,
                    "lastVerdict" to result.verdict.name,
                    "lastAiSummary" to result.summary.take(2000)
                )
                if (isAccepted) {
                    taskUpdates["completedAtMillis"] = System.currentTimeMillis()
                }
                repository.updateTaskFields(currentUserId, task.id, taskUpdates)

                // Update local evidence statuses for clear visual feedback
                val updatedPhotos = photos.mapIndexed { idx, p ->
                    val st = result.pageStatuses.getOrNull(idx) ?: p.status
                    p.copy(status = if (isAccepted) "ACCEPTED" else st)
                }
                localDb.evidencePhotoDao().upsertAll(updatedPhotos)
                _evidencePhotos.value = updatedPhotos

                // Unlock ONLY on accepted verdict!
                if (isAccepted) {
                    if (active?.taskId == task.id) {
                        localDb.activeFocusDao().clearActive()
                        FocusGuardService.stop(appContext)
                    }
                    repository.addFocusSession(
                        currentUserId,
                        FocusSessionRecord(
                            userId = currentUserId,
                            taskId = task.id,
                            taskTitle = task.title,
                            durationSeconds = elapsed,
                            focusDate = TaskLockDateUtils.todayIso(),
                            completed = true,
                            emergencyExit = false
                        )
                    )
                    applyCompletionRewards(xpAwarded, (elapsed / 60L).coerceAtLeast(1L))
                }

                _verificationState.value = AiVerificationUiState.Completed(task.id, record, xpAwarded)
                onFinished()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI verification failed", e)
                repository.updateTaskFields(currentUserId, task.id, mapOf("status" to TaskStatus.NEEDS_RETAKE.name))
                _verificationState.value = AiVerificationUiState.Error(
                    e.localizedMessage ?: "تعذر الاتصال بمحرك الذكاء الاصطناعي. تحقق من الإنترنت وأعد المحاولة."
                )
            }
        }
    }

    private suspend fun applyCompletionRewards(xpEarned: Long, focusMinutes: Long) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        val newXp = profile.xp + xpEarned
        val newLevel = RewardsCalculator.levelFromXp(newXp)
        val today = TaskLockDateUtils.todayIso()
        val yesterday = TaskLockDateUtils.dayIsoOffset(1)
        val newStreak = when (profile.lastCompletedDate) {
            today -> profile.streakDays.coerceAtLeast(1L)
            yesterday -> profile.streakDays + 1L
            else -> 1L
        }
        repository.updateProfileFields(
            currentUserId,
            mapOf(
                "xp" to newXp,
                "level" to newLevel,
                "streakDays" to newStreak,
                "lastCompletedDate" to today,
                "totalFocusMinutes" to (profile.totalFocusMinutes + focusMinutes),
                "tasksCompletedCount" to (profile.tasksCompletedCount + 1L)
            )
        )
    }

    fun resetVerificationState() {
        _verificationState.value = AiVerificationUiState.Idle
    }

    // --- In-App Gemini Study Tutor ---
    fun askAiTutor(taskContext: String, question: String) {
        val q = question.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            _tutorState.value = TutorUiState.Loading
            try {
                val answer = aiService.askTutor(taskContext, q) { streamed ->
                    _tutorState.value = TutorUiState.Streaming(streamed)
                }
                _tutorState.value = if (answer.isNotBlank()) TutorUiState.Success(answer)
                else TutorUiState.Error("لم يتم استلام إجابة. حاول مجددًا.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor call failed", e)
                _tutorState.value = TutorUiState.Error(
                    e.localizedMessage ?: "تعذر الوصول للمساعد التعليمي الآن."
                )
            }
        }
    }

    // --- App Rules ---
    fun upsertAppRule(rule: AppRule) {
        viewModelScope.launch {
            val res = repository.upsertAppRule(currentUserId, rule)
            if (res.isFailure) _actionError.value = "تعذر تحديث قاعدة التطبيق"
        }
    }

    fun deleteAppRule(rule: AppRule) {
        if (rule.lockedEssential) return
        viewModelScope.launch {
            val ruleId = rule.id.ifBlank { HashUtils.safeDocId(rule.packageName) }
            repository.deleteAppRule(currentUserId, ruleId)
        }
    }
}
