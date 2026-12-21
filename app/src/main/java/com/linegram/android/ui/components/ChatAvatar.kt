package com.linegram.android.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linegram.android.core.media.MediaPipeline
import com.linegram.android.ui.theme.AvatarPalette
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

/**
 * Progressive avatar component:
 * 1. Deterministic NEON-hashed gradient + initials fallback (instant, zero allocation)
 * 2. NEON-blurred TDLib Minithumbnail preview
 * 3. Sharp downsampled avatar photo from L1 RAM LRU cache
 * Automatically cancels pending off-screen downloads when scrolled out of the viewport.
 */
@Composable
fun ChatAvatar(
    chatId: Long,
    initials: String,
    accentIndex: Int,
    photoFile: TdApi.File?,
    minithumbnail: TdApi.Minithumbnail?,
    mediaPipeline: MediaPipeline,
    fileUpdateTick: Long,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val targetPx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(48) }
    val colors = AvatarPalette[accentIndex.coerceIn(0, AvatarPalette.lastIndex)]
    var bitmap by remember(chatId, photoFile?.id) { mutableStateOf<Bitmap?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(chatId, photoFile?.id, photoFile?.local?.isDownloadingCompleted, fileUpdateTick) {
        if (bitmap == null && minithumbnail != null) {
            mediaPipeline.decodeMinithumbnail("chat:$chatId", minithumbnail)?.let {
                bitmap = it
            }
        }
        if (photoFile != null) {
            mediaPipeline.loadFileBitmap(photoFile, targetSizePx = targetPx, priority = 12)?.let {
                bitmap = it
            }
        }
    }

    DisposableEffect(photoFile?.id) {
        val fileId = photoFile?.id
        val isPending = photoFile?.local?.isDownloadingCompleted == false
        onDispose {
            if (fileId != null && isPending) {
                scope.launch {
                    mediaPipeline.cancelDownload(fileId)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(colors.first, colors.second))),
        contentAlignment = Alignment.Center
    ) {
        val current = bitmap
        if (current != null && !current.isRecycled) {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                color = Color.White,
                fontSize = (size.value * 0.36f).sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
