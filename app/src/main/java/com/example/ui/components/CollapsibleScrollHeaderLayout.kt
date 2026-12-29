package com.example.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * Normal-flow non-sticky header container driven by Compose nested scroll.
 * As the user scrolls down inside any child LazyColumn / LazyVerticalGrid / verticalScroll,
 * the header smoothly scrolls upward off-screen and frees the full height for content.
 * Scrolling back down at the top pulls the header smoothly back into view.
 */
@Composable
fun CollapsibleScrollHeaderLayout(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    content: @Composable () -> Unit
) {
    var headerHeightPx by remember { mutableFloatStateOf(0f) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(resetKey) {
        headerOffsetPx = 0f
    }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val deltaY = available.y
                if (deltaY < 0f && headerHeightPx > 0f && headerOffsetPx > -headerHeightPx) {
                    val prev = headerOffsetPx
                    val next = (prev + deltaY).coerceIn(-headerHeightPx, 0f)
                    headerOffsetPx = next
                    return Offset(0f, next - prev)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val deltaY = available.y
                if (deltaY > 0f && headerHeightPx > 0f && headerOffsetPx < 0f) {
                    val prev = headerOffsetPx
                    val next = (prev + deltaY).coerceIn(-headerHeightPx, 0f)
                    headerOffsetPx = next
                    return Offset(0f, next - prev)
                }
                return Offset.Zero
            }
        }
    }

    Layout(
        modifier = modifier
            .clipToBounds()
            .nestedScroll(nestedScrollConnection),
        content = {
            header()
            content()
        }
    ) { measurables, constraints ->
        val headerMeasurable = measurables[0]
        val contentMeasurable = measurables[1]

        val headerPlaceable = headerMeasurable.measure(
            constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        )
        val fullHeaderHeight = headerPlaceable.height
        if (headerHeightPx != fullHeaderHeight.toFloat()) {
            headerHeightPx = fullHeaderHeight.toFloat()
            if (headerOffsetPx < -headerHeightPx) {
                headerOffsetPx = -headerHeightPx
            }
        }

        val offsetInt = headerOffsetPx.roundToInt().coerceIn(-fullHeaderHeight, 0)
        val visibleHeaderHeight = (fullHeaderHeight + offsetInt).coerceIn(0, fullHeaderHeight)
        val contentMaxHeight = if (constraints.hasBoundedHeight) {
            (constraints.maxHeight - visibleHeaderHeight).coerceAtLeast(0)
        } else {
            Constraints.Infinity
        }
        val contentMinHeight = if (constraints.hasBoundedHeight) {
            contentMaxHeight
        } else {
            0
        }

        val contentPlaceable = contentMeasurable.measure(
            constraints.copy(minHeight = contentMinHeight, maxHeight = contentMaxHeight)
        )

        val totalWidth = constraints.maxWidth
        val totalHeight = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            visibleHeaderHeight + contentPlaceable.height
        }

        layout(totalWidth, totalHeight) {
            contentPlaceable.placeRelative(0, visibleHeaderHeight)
            if (visibleHeaderHeight > 0) {
                headerPlaceable.placeRelative(0, offsetInt)
            }
        }
    }
}
