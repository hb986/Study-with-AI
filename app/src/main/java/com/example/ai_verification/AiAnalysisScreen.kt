package com.example.ai_verification

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.AiVerificationUiState
import com.example.R
import com.example.core.ErrorBanner
import com.example.core.TaskLockOutlinedButton
import com.example.core.TaskLockPrimaryButton
import com.example.core.TaskLockTopBar

@Composable
fun AiAnalysisScreen(
    taskTitle: String,
    evidenceCount: Int,
    state: AiVerificationUiState,
    onStartAnalysis: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        if (state is AiVerificationUiState.Idle) {
            onStartAnalysis()
        }
    }

    val pulse = rememberInfiniteTransition(label = "ai_scan")
    val scanAlpha by pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "scan_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        TaskLockTopBar(
            title = "تحليل الأدلة",
            subtitle = taskTitle,
            onBack = if (state is AiVerificationUiState.Analyzing) null else onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_ai_verify),
                contentDescription = "فحص المستندات بالذكاء الاصطناعي",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .alpha(if (state is AiVerificationUiState.Analyzing) scanAlpha else 1f)
                    .clip(RoundedCornerShape(26.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(26.dp))

            when (state) {
                is AiVerificationUiState.Idle, is AiVerificationUiState.Analyzing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = if (state is AiVerificationUiState.Analyzing) state.progressMessage
                        else "جاري بدء التحقق الذكي...",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "يتم فحص $evidenceCount صورة للتأكد من أرقام الصفحات وجودة الحلول واكتشاف التكرار.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                is AiVerificationUiState.Error -> {
                    ErrorBanner(message = state.message)
                    Spacer(Modifier.height(20.dp))
                    TaskLockPrimaryButton(text = "إعادة المحاولة", onClick = onRetry)
                    Spacer(Modifier.height(10.dp))
                    TaskLockOutlinedButton(text = "الرجوع للكاميرا", onClick = onBack)
                }
                is AiVerificationUiState.Completed -> {
                    Text(
                        text = "اكتمل التحليل بنجاح",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }
}
