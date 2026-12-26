package com.example.ui.safety

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Official GHS Red (used for signal word badges & accents in detail sheet)
val GhsRed = Color(0xFFD32F2F)

/**
 * Diamond polygon shape for click bounds and touch targeting so overlapping
 * transparent square corners never trigger neighboring symbols.
 */
val GhsDiamondShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(w / 2f, 0f)
    lineTo(w, h / 2f)
    lineTo(w / 2f, h)
    lineTo(0f, h / 2f)
    close()
}

/**
 * A GHS Diamond Pictogram tile displaying the official uploaded drawable upright (0f rotation)
 * clipped to [GhsDiamondShape] for exact diamond hit-testing.
 */
@Composable
fun GhsDiamondTile(
    item: GhsHazardItem,
    size: Dp = 72.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1.0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 450f),
        label = "diamond_scale"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .testTag("ghs_tile_${item.code.lowercase()}")
            .clip(GhsDiamondShape)
            .background(Color.White)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, radius = size / 1.5f),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = item.drawableRes),
            contentDescription = item.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}
