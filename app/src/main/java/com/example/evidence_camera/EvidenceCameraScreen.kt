package com.example.evidence_camera

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.app_blocking.UsageStatsHelper
import com.example.core.TaskLockCard
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockPrimaryButton
import com.example.core.TaskLockTopBar
import com.example.data.local.EvidencePhotoEntity
import com.example.firebase.TaskRecord
import java.io.File
import java.nio.ByteBuffer

@Composable
fun EvidenceCameraScreen(
    task: TaskRecord?,
    photos: List<EvidencePhotoEntity>,
    consentAccepted: Boolean,
    onAcceptConsent: () -> Unit,
    onBack: () -> Unit,
    onCapturedBitmap: (Bitmap) -> Unit,
    onImportedUris: (List<android.net.Uri>) -> Unit,
    onRotate: (EvidencePhotoEntity) -> Unit,
    onToggleEnhance: (EvidencePhotoEntity) -> Unit,
    onMoveOrder: (EvidencePhotoEntity, Boolean) -> Unit,
    onDelete: (EvidencePhotoEntity) -> Unit,
    onProceedToVerify: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPerm by remember { mutableStateOf(UsageStatsHelper.hasCameraPermission(context)) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var showConsentDialog by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) onImportedUris(uris)
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val acceptedCount = task?.pageStatuses?.count { it == "ACCEPTED" } ?: 0
    val totalRequired = task?.requiredCount?.toInt()?.coerceAtLeast(1) ?: 1
    val remaining = (totalRequired - acceptedCount).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "تصوير الأدلة",
            subtitle = task?.title ?: "رفع صور الصفحات المحلولة",
            onBack = onBack
        )

        // Counters bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "المرفوعة: ${photos.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "المقبولة: $acceptedCount • المتبقية: $remaining",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                )
            }
        }

        // CameraX Viewfinder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (hasCameraPerm) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        providerFuture.addListener({
                            try {
                                val provider = providerFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = capture
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    capture
                                )
                            } catch (_: Exception) {
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "يتطلب تصوير الأدلة إذن الكاميرا، أو يمكنك اختيار الصور من المعرض عبر منتقي الصور الآمن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    TaskLockOutlinedButton(
                        text = "منح إذن الكاميرا",
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                    )
                }
            }

            // Capture Shutter Row Overlay
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("camera_pick_gallery_button")
                    ) {
                        Icon(
                            Icons.Filled.PhotoLibrary,
                            contentDescription = "اختيار صور من المعرض",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp)
                ) {
                    IconButton(
                        onClick = {
                            val cap = imageCapture ?: return@IconButton
                            cap.takePicture(
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = imageProxyToBitmap(image)
                                        image.close()
                                        if (bmp != null) onCapturedBitmap(bmp)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                    }
                                }
                            )
                        },
                        enabled = hasCameraPerm && imageCapture != null,
                        modifier = Modifier.fillMaxSize().testTag("camera_shutter_button")
                    ) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = "التقاط صفحة",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // Thumbnails strip with Rotate / Enhance / Reorder / Delete
        if (photos.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(photos, key = { _, it -> it.id }) { idx, photo ->
                    TaskLockCard(modifier = Modifier.width(176.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(14.dp))
                        ) {
                            AsyncImage(
                                model = File(photo.filePath),
                                contentDescription = "صفحة ${photo.assignedPage}",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                            ) {
                                Text(
                                    text = "ص ${photo.assignedPage}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (photo.status == "DUPLICATE") {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "مكررة!",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(onClick = { onRotate(photo) }) {
                                Icon(Icons.Filled.RotateRight, contentDescription = "تدوير", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onToggleEnhance(photo) }) {
                                Icon(
                                    Icons.Filled.Contrast,
                                    contentDescription = "تحسين الوضوح",
                                    tint = if (photo.enhancedContrast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { onDelete(photo) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "حذف", modifier = Modifier.size(18.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            IconButton(onClick = { onMoveOrder(photo, true) }, enabled = idx > 0) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "تقديم")
                            }
                            IconButton(onClick = { onMoveOrder(photo, false) }, enabled = idx < photos.lastIndex) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "تأخير")
                            }
                        }
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
            TaskLockPrimaryButton(
                text = "تحليل الأدلة بالذكاء الاصطناعي (${photos.size})",
                icon = Icons.Filled.AutoAwesome,
                enabled = photos.isNotEmpty(),
                onClick = {
                    if (consentAccepted) onProceedToVerify()
                    else showConsentDialog = true
                },
                testTag = "camera_verify_button"
            )
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("خصوصية تحليل الصور", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "بموافقتك، سيتم إرسال صور الأدلة التي التقطتها فقط إلى محرك Google Gemini عبر Firebase AI Logic للتحقق من إنجاز المهمة، ولن تتم مشاركتها مع أي طرف خارجي.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConsentDialog = false
                        onAcceptConsent()
                        onProceedToVerify()
                    }
                ) {
                    Text("موافق، ابدأ التحليل", color = MaterialTheme.colorScheme.onBackground)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) {
                    Text("إلغاء", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    return try {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer: ByteBuffer = plane.buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}
