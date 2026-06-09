package com.mapmate.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.scale

// reusable press-scale modifier — scales down while the element is pressed,
// then springs back on release. gives every tappable a bit of physical weight.
//
// usage: Modifier.pressScale()                          -> default 0.94 scale, internal source
//        Modifier.pressScale(0.90f)                     -> bigger squish for bigger buttons
//        Modifier.pressScale(source = mySource)         -> shares an existing interaction source
//                                                          so ripple + scale react to the same press
fun Modifier.pressScale(
    scaleDown: Float = 0.94f,
    source: MutableInteractionSource? = null,
): Modifier = composed {
    // use the caller-supplied source so ripple indication stays in sync
    val interactionSource = source ?: remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // smooth spring: dampingRatio prevents bounce, stiffness keeps it snappy
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "press_scale",
    )

    this.scale(scale)
}
