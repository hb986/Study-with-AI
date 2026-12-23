package com.example.ai_verification

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.EvidencePhotoEntity
import com.example.evidence_camera.ImageProcessor
import com.example.firebase.TaskRecord
import com.example.firebase.VerificationVerdict
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiVerify"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AiProofResult(
    val verdict: VerificationVerdict,
    val summary: String,
    val acceptedPages: List<String>,
    val missingPages: List<String>,
    val retakePages: List<String>,
    val duplicateNotes: List<String>,
    val rejectionReasons: List<String>,
    val pageStatuses: List<String>
)

class GeminiVerificationService {

    private val verificationSchema = Schema.obj(
        properties = mapOf(
            "verdict" to Schema.enumeration(
                values = listOf("ACCEPTED", "REJECTED", "NEEDS_REVIEW", "NEEDS_RETAKE"),
                description = "Overall strict verification verdict"
            ),
            "summary" to Schema.string(
                description = "Detailed honest Arabic summary of what is actually visible in the submitted images"
            ),
            "acceptedPages" to Schema.array(
                items = Schema.string(),
                description = "List of verified page numbers or labels accepted"
            ),
            "missingPages" to Schema.array(
                items = Schema.string(),
                description = "List of required page numbers or items not yet uploaded"
            ),
            "retakePages" to Schema.array(
                items = Schema.string(),
                description = "List of blurry, unreadable, or incomplete page labels requiring retake"
            ),
            "duplicateNotes" to Schema.array(
                items = Schema.string(),
                description = "Any visually duplicate pages detected"
            ),
            "rejectionReasons" to Schema.array(
                items = Schema.string(),
                description = "Clear Arabic reasons why evidence was rejected or incomplete"
            ),
            "pageEvaluations" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "index" to Schema.integer(description = "0-based index of the required slot"),
                        "status" to Schema.enumeration(
                            values = listOf("ACCEPTED", "RETAKE", "DUPLICATE", "REJECTED", "REVIEW", "MISSING")
                        ),
                        "note" to Schema.string(description = "Short Arabic note for this page")
                    )
                ),
                description = "Per-slot evaluation matching requiredCount slots"
            )
        )
    )

    private val tutorSystemInstruction = content {
        text(
            "أنت مساعد تعليمي ذكي داخل تطبيق TaskLock. ساعد الطالب في فهم الدروس وحل الأسئلة خطوة بخطوة باللغة العربية الواضحة والمنظمة. " +
                "لا تعطِ إجابات كاذبة ولا تتجاهل أسئلة الطالب."
        )
    }

    private fun verifyConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = verificationSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun tutorConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryVerifyModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = verifyConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackVerifyModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = verifyConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryTutorModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = tutorConfig(ThinkingLevel.LOW),
            systemInstruction = tutorSystemInstruction
        )
    }

    private val fallbackTutorModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = tutorConfig(ThinkingLevel.MINIMAL),
            systemInstruction = tutorSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun verifyEvidence(
        task: TaskRecord,
        photos: List<EvidencePhotoEntity>,
        onStreamProgress: (String) -> Unit = {}
    ): AiProofResult {
        require(photos.isNotEmpty()) { "يرجى تصوير دليل واحد على الأقل قبل التحليل." }

        // Local exact duplicate hash check
        val seenHashes = mutableMapOf<String, Int>()
        val exactDuplicateNotes = mutableListOf<String>()
        photos.forEachIndexed { idx, photo ->
            val prev = seenHashes[photo.sha256Hash]
            if (prev != null) {
                exactDuplicateNotes.add("الصورة رقم ${idx + 1} مطابقة تمامًا للصورة رقم ${prev + 1} (تكرار ملف).")
            } else {
                seenHashes[photo.sha256Hash] = idx
            }
        }

        // Load compressed bitmaps safely (max 10 images per request to stay well below 20MB)
        val loaded = mutableListOf<Pair<EvidencePhotoEntity, Bitmap>>()
        try {
            photos.take(10).forEach { photo ->
                val bmp = ImageProcessor.loadForAi(photo.filePath, 0, photo.enhancedContrast)
                if (bmp != null) loaded.add(photo to bmp)
            }
            require(loaded.isNotEmpty()) { "تعذر قراءة صور الأدلة المحفوظة. يرجى إعادة التصوير." }

            val requiredCount = task.requiredCount.toInt().coerceIn(1, 200)
            val promptText = buildString {
                appendLine("أنت مدقق صارم لإثبات إنجاز المهام الدراسية في تطبيق TASKLOCK.")
                appendLine("لا تدّعِ أبدًا أنك تحققت من نص أو رقم صفحة لا تستطيع رؤيته أو قراءته بوضوح.")
                appendLine("إذا لم تكن متأكدًا من وضوح الإجابة أو صلتها بالمهمة، اختر NEEDS_REVIEW أو NEEDS_RETAKE أو REJECTED ولا تقبل المهمة تلقائيًا.")
                appendLine()
                appendLine("تفاصيل المهمة المطلوبة:")
                appendLine("- العنوان: ${task.title}")
                appendLine("- المادة: ${task.subject}")
                appendLine("- النوع: ${task.safeCategory().arabicLabel}")
                appendLine("- نوع الإثبات المطلوب: ${task.safeProofType().arabicLabel}")
                appendLine("- الوصف: ${task.description.ifBlank { "غير محدد" }}")
                appendLine("- المحتوى المطلوب: ${task.requiredContent.ifBlank { "حسب العنوان والوصف" }}")
                if (task.pageStart > 0 && task.pageEnd >= task.pageStart) {
                    appendLine("- نطاق الصفحات المطلوبة: من صفحة ${task.pageStart} إلى صفحة ${task.pageEnd}")
                }
                appendLine("- العدد المطلوب (خانات): $requiredCount")
                appendLine("- عدد الصور المرفوعة للتحليل: ${loaded.size}")
                if (exactDuplicateNotes.isNotEmpty()) {
                    appendLine("- ملاحظة فحص مسبق للبصمة الرقمية: ${exactDuplicateNotes.joinToString(" | ")}")
                }
                appendLine()
                appendLine("افحص كل صورة مرفقة بدقة: 1) رقم الصفحة أو العنوان، 2) وجود إجابات أو خطوات حل فعلية، 3) الارتباط بالمادة والدرس، 4) الوضوح وعدم الضبابية، 5) اكتشاف التكرار.")
                appendLine("اعتمد verdict = ACCEPTED فقط إذا استُوفيت جميع المتطلبات بوضوح بدون صفحات ناقصة أو غير واضحة.")
                appendLine("الرد يجب أن يكون JSON مطابقًا للمخطط المحدد وباللغة العربية الواضحة.")
            }

            val inputContent = content {
                text(promptText)
                loaded.forEachIndexed { idx, (entity, bmp) ->
                    text("الصورة #${idx + 1} (مخصصة مبدئيًا للصفحة ${entity.assignedPage}):")
                    image(bmp)
                }
            }

            val jsonString = runWithFallback(primaryVerifyModel, fallbackVerifyModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onStreamProgress("جاري فحص الصفحات ومقارنة المحتوى…")
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                error("عاد نموذج الذكاء الاصطناعي باستجابة فارغة.")
            }

            val json = JSONObject(jsonString)
            val verdictRaw = json.optString("verdict", "NEEDS_REVIEW")
            val verdict = VerificationVerdict.entries.firstOrNull { it.name == verdictRaw }
                ?: VerificationVerdict.NEEDS_REVIEW
            val summary = json.optString("summary", "تم تحليل الصور.").trim().ifBlank { "تم تحليل الصور." }

            fun jsonArrayToStrings(key: String): List<String> {
                val arr = json.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length()).mapNotNull { i -> arr.optString(i)?.takeIf { it.isNotBlank() } }
            }

            val accepted = jsonArrayToStrings("acceptedPages")
            val missing = jsonArrayToStrings("missingPages")
            val retake = jsonArrayToStrings("retakePages")
            val duplicates = (exactDuplicateNotes + jsonArrayToStrings("duplicateNotes")).distinct()
            val reasons = jsonArrayToStrings("rejectionReasons")

            val slotStatuses = MutableList(requiredCount) { i ->
                task.pageStatuses.getOrNull(i) ?: "MISSING"
            }
            val evalArr = json.optJSONArray("pageEvaluations")
            if (evalArr != null) {
                for (i in 0 until evalArr.length()) {
                    val obj = evalArr.optJSONObject(i) ?: continue
                    val idx = obj.optInt("index", -1)
                    val st = obj.optString("status", "REVIEW")
                    if (idx in slotStatuses.indices && st in listOf("ACCEPTED", "RETAKE", "DUPLICATE", "REJECTED", "REVIEW", "MISSING")) {
                        slotStatuses[idx] = st
                    }
                }
            }

            // Enforce strict acceptance guard: never accept if exact duplicates or missing slots exist
            val finalVerdict = if (
                verdict == VerificationVerdict.ACCEPTED &&
                (missing.isNotEmpty() || retake.isNotEmpty() || exactDuplicateNotes.isNotEmpty())
            ) {
                VerificationVerdict.NEEDS_RETAKE
            } else {
                verdict
            }

            return AiProofResult(
                verdict = finalVerdict,
                summary = summary,
                acceptedPages = accepted,
                missingPages = missing,
                retakePages = retake,
                duplicateNotes = duplicates,
                rejectionReasons = reasons,
                pageStatuses = slotStatuses
            )
        } finally {
            loaded.forEach { (_, bmp) ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    suspend fun askTutor(
        taskContext: String,
        question: String,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            السياق الدراسي للطالب (مهمته الحالية): $taskContext
            سؤال الطالب: $question
        """.trimIndent()
        return runWithFallback(primaryTutorModel, fallbackTutorModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }
}
