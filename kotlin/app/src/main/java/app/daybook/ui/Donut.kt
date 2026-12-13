package app.daybook.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.daybook.lib.DonutHit
import app.daybook.ui.theme.LocalTheme

data class DonutSlice(val key: Long?, val value: Long, val color: Color)

/**
 * Ring chart drawn by hand on Canvas: no chart library. Sweeps clockwise
 * from 12 o'clock when its numbers change (unless system animations are off).
 * Port of src/components/Donut.tsx.
 */
@Composable
fun Donut(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    size: Dp = 232.dp,
    thickness: Dp = 34.dp,
    accessibilityLabel: String? = null,
    onPressSlice: ((Long?) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalTheme.current
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val thicknessPx = with(density) { thickness.toPx() }
    val radiusPx = (sizePx - thicknessPx) / 2f
    val center = sizePx / 2f
    val total = remember(slices) { slices.sumOf { it.value } }
    val signature = remember(slices) { slices.joinToString("|") { "${it.key}:${it.value}" } }

    val progress = remember { Animatable(0f) }
    LaunchedEffect(signature) {
        if (!ValueAnimator.areAnimatorsEnabled()) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 750, easing = FastOutSlowInEasing))
        }
    }

    val tapModifier = if (onPressSlice != null) {
        Modifier.pointerInput(slices, radiusPx, thicknessPx) {
            detectTapGestures { offset ->
                val i = DonutHit.sliceIndexAt(
                    values = slices.map { it.value },
                    dx = offset.x - center,
                    dy = offset.y - center,
                    radius = radiusPx,
                    thickness = thicknessPx,
                )
                if (i >= 0) onPressSlice(slices[i].key)
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier
            .size(size)
            .then(if (accessibilityLabel != null) Modifier.semantics { contentDescription = accessibilityLabel } else Modifier)
            .then(tapModifier),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val topLeft = Offset(thicknessPx / 2f, thicknessPx / 2f)
            val arcSize = Size(sizePx - thicknessPx, sizePx - thicknessPx)
            val stroke = Stroke(width = thicknessPx, cap = StrokeCap.Butt)

            if (total <= 0L) {
                drawArc(
                    color = t.c.surfaceSunken,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
                return@Canvas
            }

            val p = progress.value
            val gapDeg = if (slices.size > 1) 1.6f else 0f
            var offsetDeg = 0f
            for (s in slices) {
                val fullSweep = (s.value.toFloat() / total.toFloat()) * 360f
                val drawnSweep = (fullSweep - gapDeg).coerceAtLeast(0.5f) * p
                val startAngle = -90f + offsetDeg * p
                drawArc(
                    color = s.color,
                    startAngle = startAngle,
                    sweepAngle = drawnSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
                offsetDeg += fullSweep
            }
        }
        Column(
            Modifier.padding(thickness + 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content,
        )
    }
}
