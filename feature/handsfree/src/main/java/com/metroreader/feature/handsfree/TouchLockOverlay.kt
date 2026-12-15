package com.metroreader.feature.handsfree

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Full-screen transparent overlay that consumes all pointer events when touch lock is active.
 * Does NOT use FLAG_NOT_TOUCHABLE so hardware volume keys continue reaching the Activity.
 * Unlocks via both volume keys together OR holding the corner lock badge for 1.5s.
 */
@Composable
fun TouchLockOverlay(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var holdingBadge by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    val animatedProgress by animateFloatAsState(targetValue = progress, label = "unlockProgress")

    LaunchedEffect(holdingBadge) {
        if (holdingBadge) {
            val steps = 30
            for (i in 1..steps) {
                delay(50L) // 30 * 50ms = 1.5s
                if (!holdingBadge) break
                progress = i / steps.toFloat()
            }
            if (holdingBadge && progress >= 0.99f) {
                onUnlock()
            }
        } else {
            progress = 0f
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Consume all touches across the screen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        )

        // Subtle top-edge indicator + unlock badge
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 6.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            holdingBadge = true
                            tryAwaitRelease()
                            holdingBadge = false
                        }
                    )
                },
            shape = RoundedCornerShape(20.dp),
            color = Color.Black.copy(alpha = 0.72f),
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp)) {
                    if (animatedProgress > 0f) {
                        CircularProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Touch locked",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Touch locked • Hold 1.5s or press both Vol keys",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
    }
}
