package app.daybook.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import app.daybook.lib.sliceIndexAt
import app.daybook.ui.theme.LocalTheme

data class DonutSlice(val key: Any, val value: Long, val color: Color)

private val EaseOutCubic = Easing { 1f - (1f - it) * (1f - it) * (1f - it) }

/**
 * Ring chart drawn by hand: no chart library. When its numbers change it
 * sweeps round from 12 o'clock. Tap a slice to get its key.
 */
@Composable
fun Donut(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    size: Dp = 232.dp,
    thickness: Dp = 34.dp,
    description: String? = null,
    onPressSlice: ((Any) -> Unit)? = null,
    center: @Composable ColumnScope.() -> Unit,
) {
    val t = LocalTheme.current
    val density = LocalDensity.current
    val total = slices.sumOf { it.value }
    // Replay the sweep whenever the slices change (another month, a new entry).
    val signature = slices.joinToString("|") { "${it.key}:${it.value}" }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(signature) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(750, easing = EaseOutCubic))
    }
    val thicknessPx = with(density) { thickness.toPx() }
    val gapPx = if (slices.size > 1) with(density) { 3.dp.toPx() } else 0f
    val slopPx = with(density) { 12.dp.toPx() }

    Box(
        modifier
            .size(size)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .then(
                if (onPressSlice != null) {
                    Modifier.pointerInput(slices) {
                        detectTapGestures { pos ->
                            val c = this.size.width / 2f
                            val r = (this.size.width - thicknessPx) / 2.0
                            val i = sliceIndexAt(slices.map { it.value }, (pos.x - c).toDouble(), (pos.y - c).toDouble(), r, thicknessPx.toDouble(), slopPx.toDouble())
                            if (i >= 0) onPressSlice(slices[i].key)
                        }
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = (this.size.width - thicknessPx) / 2f
            val circumference = (2 * Math.PI * r).toFloat()
            val topLeft = Offset(thicknessPx / 2f, thicknessPx / 2f)
            val arcSize = Size(this.size.width - thicknessPx, this.size.height - thicknessPx)
            val stroke = Stroke(thicknessPx, cap = StrokeCap.Butt)
            if (total == 0L) {
                drawArc(t.c.surfaceSunken, 0f, 360f, false, topLeft, arcSize, style = stroke)
                return@Canvas
            }
            var offset = 0f
            val p = progress.value
            for (s in slices) {
                val length = s.value.toFloat() / total * circumference
                val dash = maxOf(length - gapPx, 0.5f)
                val start = -90f + offset * p / circumference * 360f
                val sweep = maxOf(dash * p, 0.01f) / circumference * 360f
                drawArc(s.color, start, sweep, false, topLeft, arcSize, style = stroke)
                offset += length
            }
        }
        Column(
            Modifier.fillMaxSize().padding(thickness + 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            content = center,
        )
    }
}
