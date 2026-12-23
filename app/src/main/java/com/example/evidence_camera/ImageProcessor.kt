package com.example.evidence_camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import com.example.core.HashUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

data class ProcessedEvidenceFile(
    val id: String,
    val filePath: String,
    val sha256Hash: String
)

object ImageProcessor {

    private fun evidenceDir(context: Context, taskId: String): File {
        val dir = File(context.filesDir, "evidence/${HashUtils.safeDocId(taskId)}")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun saveFromBitmap(
        context: Context,
        taskId: String,
        source: Bitmap,
        rotationDegrees: Int = 0,
        enhanceContrast: Boolean = false
    ): ProcessedEvidenceFile {
        val transformed = applyTransforms(source, rotationDegrees, enhanceContrast, maxDim = 1400)
        val id = UUID.randomUUID().toString()
        val outFile = File(evidenceDir(context, taskId), "$id.jpg")
        val baos = ByteArrayOutputStream()
        transformed.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        val bytes = baos.toByteArray()
        FileOutputStream(outFile).use { it.write(bytes) }
        if (transformed !== source) transformed.recycle()
        return ProcessedEvidenceFile(
            id = id,
            filePath = outFile.absolutePath,
            sha256Hash = HashUtils.sha256(bytes)
        )
    }

    fun saveFromUri(
        context: Context,
        taskId: String,
        uri: Uri,
        enhanceContrast: Boolean = false
    ): ProcessedEvidenceFile? {
        return try {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null
            val res = saveFromBitmap(context, taskId, bitmap, 0, enhanceContrast)
            bitmap.recycle()
            res
        } catch (_: Exception) {
            null
        }
    }

    fun loadForAi(filePath: String, rotationDegrees: Int = 0, enhanceContrast: Boolean = false): Bitmap? {
        return try {
            val raw = BitmapFactory.decodeFile(filePath) ?: return null
            val processed = applyTransforms(raw, rotationDegrees, enhanceContrast, maxDim = 1024)
            if (processed !== raw) raw.recycle()
            processed
        } catch (_: Exception) {
            null
        }
    }

    fun rotateAndSave(filePath: String, degrees: Int, enhanceContrast: Boolean): String? {
        return try {
            val raw = BitmapFactory.decodeFile(filePath) ?: return null
            val processed = applyTransforms(raw, degrees, enhanceContrast, maxDim = 1400)
            val baos = ByteArrayOutputStream()
            processed.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            val bytes = baos.toByteArray()
            FileOutputStream(filePath).use { it.write(bytes) }
            if (processed !== raw) processed.recycle()
            raw.recycle()
            HashUtils.sha256(bytes)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteFile(filePath: String) {
        try {
            File(filePath).delete()
        } catch (_: Exception) {
        }
    }

    private fun applyTransforms(
        src: Bitmap,
        rotationDegrees: Int,
        enhanceContrast: Boolean,
        maxDim: Int
    ): Bitmap {
        val largest = max(src.width, src.height)
        val scale = if (largest > maxDim) maxDim.toFloat() / largest.toFloat() else 1f
        val matrix = Matrix().apply {
            if (scale < 1f) postScale(scale, scale)
            if (rotationDegrees % 360 != 0) postRotate(rotationDegrees.toFloat())
        }
        val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (!enhanceContrast) return rotated

        val enhanced = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(enhanced)
        val cm = ColorMatrix(
            floatArrayOf(
                1.28f, 0f, 0f, 0f, -24f,
                0f, 1.28f, 0f, 0f, -24f,
                0f, 0f, 1.28f, 0f, -24f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(rotated, 0f, 0f, paint)
        if (rotated !== src) rotated.recycle()
        return enhanced
    }
}
