package dev.tilenote.app.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.core.document.layout.TileLayout
import dev.tilenote.core.document.layout.TileMode
import androidx.compose.foundation.Canvas

/**
 * Places the open page panels according to the pure Auto-Tile solver. The layout maths
 * lives in core (and is unit-tested there); this composable only converts normalised
 * rectangles into pixels and adds drag handles for the split ratios.
 */
@Composable
fun WorkspaceGrid(
    state: UiState,
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val panels = state.panels
    if (panels.isEmpty()) {
        EmptyWorkspace(vm, modifier)
        return
    }

    val maximized = panels.firstOrNull { it.id == state.maximizedPanelId }
    if (maximized != null) {
        PagePanel(state = state, panel = maximized, vm = vm, modifier = modifier.fillMaxSize())
        return
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .padding(6.dp),
    ) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val mode = state.effectiveTileMode

        Layout(
            content = {
                panels.forEach { panel ->
                    key(panel.id) {
                        PagePanel(state = state, panel = panel, vm = vm)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val gap = 6.dp.roundToPx()
            val rects = TileLayout.solve(panels.size, state.tileMode, state.splitA, state.splitB)
            val placeables = measurables.mapIndexed { index, measurable ->
                val rect = rects[index]
                val panelWidth = (rect.width * width).toInt().minus(gap).coerceAtLeast(60)
                val panelHeight = (rect.height * height).toInt().minus(gap).coerceAtLeast(60)
                measurable.measure(Constraints.fixed(panelWidth, panelHeight))
            }
            layout(width, height) {
                placeables.forEachIndexed { index, placeable ->
                    val rect = rects[index]
                    placeable.place(
                        x = (rect.left * width).toInt() + gap / 2,
                        y = (rect.top * height).toInt() + gap / 2,
                    )
                }
            }
        }

        if (panels.size >= 2) {
            VerticalHandle(
                centerX = maxWidth * state.splitA,
                onDrag = { delta -> vm.setSplitA(vm.state.value.splitA + delta / widthPx) },
                fullHeight = mode == TileMode.MAIN || panels.size >= 4 || !(mode == TileMode.GRID && panels.size == 3),
                topFraction = 0f,
                bottomFraction = if (mode == TileMode.GRID && panels.size == 3) state.splitB else 1f,
                maxHeight = maxHeight,
            )
        }
        if (panels.size >= 3) {
            HorizontalHandle(
                centerY = maxHeight * state.splitB,
                onDrag = { delta -> vm.setSplitB(vm.state.value.splitB + delta / heightPx) },
                leftFraction = if (mode == TileMode.MAIN) state.splitA else 0f,
                maxWidth = maxWidth,
            )
        }
    }
}

@Composable
private fun VerticalHandle(
    centerX: androidx.compose.ui.unit.Dp,
    onDrag: (Float) -> Unit,
    fullHeight: Boolean,
    topFraction: Float,
    bottomFraction: Float,
    maxHeight: androidx.compose.ui.unit.Dp,
) {
    val top = maxHeight * topFraction
    val bottom = maxHeight * bottomFraction
    Box(
        Modifier
            .offset(x = centerX - 7.dp, y = top)
            .width(14.dp)
            .height((bottom - top).coerceAtLeast(0.dp))
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, amount ->
                    change.consume()
                    onDrag(amount)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (fullHeight) {
            Box(
                Modifier
                    .width(2.dp)
                    .height((bottom - top).coerceAtLeast(0.dp))
                    .clip(RoundedCornerShape(1.dp))
                    .background(Ink.Hairline),
            )
        } else {
            Box(
                Modifier
                    .width(2.dp)
                    .height((bottom - top).coerceAtLeast(0.dp))
                    .clip(RoundedCornerShape(1.dp))
                    .background(Ink.Hairline),
            )
        }
    }
}

@Composable
private fun HorizontalHandle(
    centerY: androidx.compose.ui.unit.Dp,
    onDrag: (Float) -> Unit,
    leftFraction: Float,
    maxWidth: androidx.compose.ui.unit.Dp,
) {
    Box(
        Modifier
            .offset(x = maxWidth * leftFraction, y = centerY - 7.dp)
            .width((maxWidth * (1f - leftFraction)).coerceAtLeast(0.dp))
            .height(14.dp)
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, amount ->
                    change.consume()
                    onDrag(amount)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Ink.Hairline),
        )
    }
}

@Composable
private fun EmptyWorkspace(vm: WorkspaceViewModel, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(Ink.Base), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(Modifier.width(120.dp).height(150.dp)) {
                drawRoundRect(
                    color = Ink.Paper,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                )
                val dot = Ink.PaperEdge
                var y = size.height * 0.16f
                while (y < size.height * 0.9f) {
                    var x = size.width * 0.16f
                    while (x < size.width * 0.86f) {
                        drawCircle(dot, radius = 2.2f, center = androidx.compose.ui.geometry.Offset(x, y))
                        x += size.width * 0.14f
                    }
                    y += size.height * 0.09f
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Nothing open yet",
                style = MaterialTheme.typography.headlineSmall,
                color = Ink.Text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Pick a page from the library, or start a fresh notebook. " +
                    "Open up to four pages side by side and write on each one.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(340.dp),
            )
            Spacer(Modifier.height(22.dp))
            OutlinedButton(
                onClick = vm::addNotebook,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    Ink.Violet.copy(alpha = 0.55f),
                ),
            ) {
                Text("New notebook", color = Ink.Violet)
            }
        }
    }
}
