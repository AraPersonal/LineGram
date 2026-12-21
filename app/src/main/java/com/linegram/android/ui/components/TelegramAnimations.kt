package com.linegram.android.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * GPU-accelerated 3-dot Telegram typing indicator respecting pauseOffscreenAnimations.
 */
@Composable
fun TypingDotsIndicator(
    color: Color = MaterialTheme.colorScheme.primary,
    animate: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!animate) {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.7f))
                )
            }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "typing_dots")
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { idx ->
            val shift by transition.animateFloat(
                initialValue = 0f,
                targetValue = -3.5f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 420, easing = FastOutSlowInEasing, delayMillis = idx * 120),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot_$idx"
            )
            val alpha by transition.animateFloat(
                initialValue = 0.35f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 420, easing = FastOutSlowInEasing, delayMillis = idx * 120),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "alpha_$idx"
            )
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .graphicsLayer {
                        translationY = shift * density
                        this.alpha = alpha
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Animated Telegram read/sending status ticks (clock / ✓ / ✓✓ / error).
 */
@Composable
fun ReadStatusTicks(
    isSending: Boolean,
    isFailed: Boolean,
    isRead: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val state = when {
        isFailed -> 3
        isSending -> 0
        isRead -> 2
        else -> 1
    }
    AnimatedContent(
        targetState = state,
        transitionSpec = { (scaleIn(tween(140)) + fadeIn(tween(140))) togetherWith (scaleOut(tween(120)) + fadeOut(tween(120))) },
        label = "read_ticks",
        modifier = modifier
    ) { s ->
        when (s) {
            0 -> Icon(Icons.Filled.Schedule, contentDescription = "در حال ارسال", tint = tint.copy(alpha = 0.7f), modifier = Modifier.size(14.dp))
            1 -> Icon(Icons.Filled.Done, contentDescription = "ارسال‌شده", tint = tint.copy(alpha = 0.8f), modifier = Modifier.size(15.dp))
            2 -> Icon(Icons.Filled.DoneAll, contentDescription = "خوانده‌شده", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
            else -> Icon(Icons.Filled.ErrorOutline, contentDescription = "خطا", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Telegram-style Swipe-to-Reply gesture container with damped drag resistance,
 * scaling reply circle icon, spring bounce-back, and haptic feedback at trigger threshold.
 */
@Composable
fun SwipeToReplyContainer(
    enabled: Boolean,
    onReply: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (!enabled) {
        Box(modifier = modifier.fillMaxWidth()) { content() }
        return
    }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val triggerPx = with(density) { 64.dp.toPx() }
    val maxDragPx = with(density) { 88.dp.toPx() }

    val offsetX = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(enabled) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (triggered) {
                            onReply()
                        }
                        triggered = false
                        scope.launch {
                            offsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    },
                    onDragCancel = {
                        triggered = false
                        scope.launch { offsetX.animateTo(0f, spring()) }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        val candidate = (offsetX.value + dragAmount * 0.82f)
                            .coerceIn(-maxDragPx, maxDragPx)
                        scope.launch { offsetX.snapTo(candidate) }
                        if (!triggered && abs(candidate) >= triggerPx) {
                            triggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                )
            }
    ) {
        val progress = (abs(offsetX.value) / triggerPx).coerceIn(0f, 1f)
        if (progress > 0.05f) {
            Box(
                modifier = Modifier
                    .align(if (offsetX.value < 0f) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 12.dp)
                    .size(34.dp)
                    .graphicsLayer {
                        scaleX = 0.45f + progress * 0.6f
                        scaleY = 0.45f + progress * 0.6f
                        alpha = progress
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Reply,
                    contentDescription = "پاسخ",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
        ) {
            content()
        }
    }
}

/**
 * Full-screen zoomable photo viewer with pinch-to-zoom and double-tap zoom toggle.
 */
@Composable
fun FullScreenPhotoViewer(
    bitmap: Bitmap,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            scale = 2.6f
                        }
                    },
                    onTap = { if (scale <= 1.05f) onDismiss() }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                    scale = nextScale
                    if (nextScale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "نمایش کامل تصویر",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 40.dp, end = 16.dp)
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
        ) {
            Icon(Icons.Filled.Close, contentDescription = "بستن", tint = Color.White)
        }
    }
}
