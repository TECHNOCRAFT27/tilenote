package dev.tilenote.core.document.edit

import dev.tilenote.core.document.model.Stroke

/** Eraser hit-testing in page coordinates, independent of Android. */
fun Stroke.hits(x: Float, y: Float, radius: Float): Boolean {
    val reach = radius + width / 2f
    val reach2 = reach * reach
    val pts = points
    if (pts.isEmpty()) return false
    if (pts.size == 1) return dist2(pts[0].x, pts[0].y, x, y) <= reach2
    for (i in 0 until pts.size - 1) {
        val a = pts[i]
        val b = pts[i + 1]
        if (segmentDist2(a.x, a.y, b.x, b.y, x, y) <= reach2) return true
    }
    return false
}

fun eraseHits(strokes: List<Stroke>, x: Float, y: Float, radius: Float): Set<String> =
    strokes.asSequence()
        .filter { it.hits(x, y, radius) }
        .map { it.id }
        .toSet()

private fun dist2(ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = ax - bx
    val dy = ay - by
    return dx * dx + dy * dy
}

private fun segmentDist2(
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
    px: Float,
    py: Float,
): Float {
    val dx = bx - ax
    val dy = by - ay
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return dist2(ax, ay, px, py)
    val t = (((px - ax) * dx + (py - ay) * dy) / len2).coerceIn(0f, 1f)
    return dist2(ax + t * dx, ay + t * dy, px, py)
}
