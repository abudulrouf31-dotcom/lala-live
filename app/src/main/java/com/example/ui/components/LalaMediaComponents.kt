package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.media.MediaUploadState

/**
 * Resolves either a standard HTTPS/content URL or an inline `data:image/...;base64,...` URI
 * into a Coil-compatible data object (`ByteArray` for data URIs, `String` for network/content URLs).
 */
fun resolveLalaImageModel(model: String?): Any? {
    val trimmed = model?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (trimmed.startsWith("data:image/", ignoreCase = true)) {
        val commaIdx = trimmed.indexOf(',')
        if (commaIdx > 0 && commaIdx < trimmed.lastIndex) {
            return runCatching {
                android.util.Base64.decode(trimmed.substring(commaIdx + 1), android.util.Base64.DEFAULT)
            }.getOrNull()
        }
    }
    return trimmed
}

/**
 * High-performance Cloud Storage & inline-safe image component with:
 * - Automatic Coil memory + disk caching
 * - Native Base64 data:image URI decoding
 * - Smooth loading indicator
 * - Graceful error state with tap-to-retry
 */
@Composable
fun LalaAsyncImage(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    allowRetryOnError: Boolean = true,
    fallbackContent: (@Composable () -> Unit)? = null
) {
    var retryNonce by remember(model) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val resolvedModel = remember(model) { resolveLalaImageModel(model) }

    val cacheKey = remember(model, retryNonce) {
        model?.takeIf { it.isNotBlank() }?.let { "lala_img_${it.length}_${it.hashCode()}_$retryNonce" }
    }

    val request = remember(resolvedModel, retryNonce, cacheKey) {
        ImageRequest.Builder(context)
            .data(resolvedModel)
            .apply {
                if (resolvedModel is ByteArray && cacheKey != null) {
                    memoryCacheKey(cacheKey)
                }
            }
            .setParameter("retry_nonce", retryNonce, memoryCacheKey = null)
            .crossfade(true)
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        error = {
            if (fallbackContent != null) {
                fallbackContent()
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .then(
                            if (allowRetryOnError) Modifier.clickable { retryNonce++ } else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (allowRetryOnError) Icons.Default.Refresh else Icons.Default.BrokenImage,
                            contentDescription = "Retry loading image",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        if (allowRetryOnError) {
                            Text(
                                text = "Tap to retry",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    )
}

/**
 * Non-intrusive Material 3 upload progress / status banner for Cloud Storage uploads.
 */
@Composable
fun MediaUploadStatusBanner(
    state: MediaUploadState,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    if (state is MediaUploadState.Idle) return

    val containerColor = when (state) {
        is MediaUploadState.Error -> MaterialTheme.colorScheme.errorContainer
        is MediaUploadState.Success -> Color(0xFFE8F5E9)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
    }
    val contentColor = when (state) {
        is MediaUploadState.Error -> MaterialTheme.colorScheme.onErrorContainer
        is MediaUploadState.Success -> Color(0xFF1B5E20)
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("media_upload_status_banner"),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when (state) {
                        is MediaUploadState.Error -> Icons.Default.ErrorOutline
                        is MediaUploadState.Success -> Icons.Default.CheckCircle
                        else -> Icons.Default.CloudUpload
                    },
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    val titleText = when (state) {
                        is MediaUploadState.Preparing -> "Preparing ${state.label}..."
                        is MediaUploadState.Uploading -> "Uploading ${state.label} (${(state.progress * 100).toInt()}%)"
                        is MediaUploadState.Success -> if (state.deduplicated) {
                            "${state.label} linked from Cloud Storage"
                        } else {
                            "${state.label} uploaded to Cloud Storage"
                        }
                        is MediaUploadState.Error -> "${state.label}: ${state.message}"
                        MediaUploadState.Idle -> ""
                    }
                    Text(
                        text = titleText,
                        color = contentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                }
                if (state is MediaUploadState.Error && state.retryable && onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("media_upload_retry_button")
                    ) {
                        Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else if ((state is MediaUploadState.Success || state is MediaUploadState.Error) && onDismiss != null) {
                    TextButton(onClick = onDismiss) {
                        Text("OK", fontSize = 12.sp)
                    }
                }
            }
            if (state is MediaUploadState.Preparing) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (state is MediaUploadState.Uploading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
