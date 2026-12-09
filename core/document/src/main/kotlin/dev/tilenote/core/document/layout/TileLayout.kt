package dev.tilenote.core.document.layout

/**
 * TileNote's internal workspace tiling. This is deliberately not Linux window management:
 * it only decides where the app's page panels sit inside the workspace rectangle.
 *
 * Rectangles are normalised (0..1) so the same plan works on any screen size and can be
 * unit-tested without Android.
 */
enum class TileMode { AUTO, MAIN, GRID }

data class TileRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val area: Float get() = width * height
}

object TileLayout {
    const val MAX_PANELS = 4
    const val MIN_SPLIT_A = 0.32f
    const val MAX_SPLIT_A = 0.76f
    const val MIN_SPLIT_B = 0.28f
    const val MAX_SPLIT_B = 0.72f

    /** AUTO: two panels split, three use a main panel, four become a grid. */
    fun resolve(count: Int, mode: TileMode): TileMode = when {
        count <= 2 -> TileMode.MAIN
        mode == TileMode.AUTO && count == 3 -> TileMode.MAIN
        mode == TileMode.AUTO -> TileMode.GRID
        else -> mode
    }

    fun solve(
        count: Int,
        mode: TileMode,
        splitA: Float = 0.58f,
        splitB: Float = 0.5f,
    ): List<TileRect> {
        val panels = count.coerceIn(0, MAX_PANELS)
        if (panels == 0) return emptyList()
        if (panels == 1) return listOf(TileRect(0f, 0f, 1f, 1f))

        val a = splitA.coerceIn(MIN_SPLIT_A, MAX_SPLIT_A)
        val b = splitB.coerceIn(MIN_SPLIT_B, MAX_SPLIT_B)

        return when (resolve(panels, mode)) {
            TileMode.MAIN -> mainStack(panels, a, b)
            TileMode.GRID -> grid(panels, a, b)
            TileMode.AUTO -> error("resolve never returns AUTO")
        }
    }

    private fun mainStack(count: Int, a: Float, b: Float): List<TileRect> {
        val main = TileRect(0f, 0f, a, 1f)
        val rest = (1 until count).map { index ->
            val slot = index - 1
            if (count == 2) {
                TileRect(a, 0f, 1f, 1f)
            } else if (count == 3) {
                if (slot == 0) TileRect(a, 0f, 1f, b) else TileRect(a, b, 1f, 1f)
            } else {
                val step = 1f / 3f
                TileRect(a, step * slot, 1f, step * (slot + 1))
            }
        }
        return listOf(main) + rest
    }

    private fun grid(count: Int, a: Float, b: Float): List<TileRect> = when (count) {
        2 -> listOf(
            TileRect(0f, 0f, a, 1f),
            TileRect(a, 0f, 1f, 1f),
        )
        3 -> listOf(
            TileRect(0f, 0f, a, b),
            TileRect(a, 0f, 1f, b),
            TileRect(0f, b, 1f, 1f),
        )
        else -> listOf(
            TileRect(0f, 0f, a, b),
            TileRect(a, 0f, 1f, b),
            TileRect(0f, b, a, 1f),
            TileRect(a, b, 1f, 1f),
        )
    }
}
