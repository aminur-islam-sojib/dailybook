package app.daybook.lib

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Which slice of a ring chart is at a point. `dx`/`dy` are measured from the
 * centre; slices run clockwise from 12 o'clock. Points off the ring (the hole,
 * the corners) give -1. `slop` widens the ring a little for fingers.
 * Port of src/lib/donutHit.ts.
 */
object DonutHit {
    fun sliceIndexAt(
        values: List<Long>,
        dx: Float,
        dy: Float,
        radius: Float,
        thickness: Float,
        slop: Float = 12f,
    ): Int {
        val total = values.sumOf { it.toDouble() }
        if (total <= 0.0 || abs(hypot(dx.toDouble(), dy.toDouble()) - radius) > thickness / 2f + slop) return -1
        val twoPi = 2.0 * PI
        val turn = (atan2(dx.toDouble(), -dy.toDouble()) + twoPi) % twoPi
        var at = (turn / twoPi) * total
        for (i in values.indices) {
            at -= values[i].toDouble()
            if (at < 0.0) return i
        }
        return values.lastIndex
    }
}
