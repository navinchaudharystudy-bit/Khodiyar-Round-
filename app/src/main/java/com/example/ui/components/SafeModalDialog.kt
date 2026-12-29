package com.example.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.window.DialogProperties

/**
 * Global edge-to-edge safe properties for ALL form modals, dialogs & overlays in the app.
 * Prevents Android 3-button navigation bar (< ○ ▢) from overlapping Cancel/Save/Submit buttons.
 */
val SafeModalDialogProperties = DialogProperties(
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false
)

/**
 * Safe modal backdrop padding:
 * - When keyboard is closed: applies EQUAL balanced top & bottom clearance using the larger of
 *   (statusBar + 16.dp) and (navigationBar + 20.dp), so every modal opens dead-center with zero
 *   wasted top space and zero clipping behind Android's 3-button navigation bar (< ○ ▢).
 * - When soft keyboard (IME) is open: lifts the modal cleanly above the keyboard.
 */
fun Modifier.safeModalBackdropPadding(
    horizontal: Dp = 12.dp,
    minTop: Dp = 16.dp,
    minBottom: Dp = 20.dp
): Modifier = composed {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val safeTop: Dp
    val safeBottom: Dp
    if (imeBottom > navBottom + 8.dp) {
        safeTop = max(statusTop + 12.dp, minTop)
        safeBottom = imeBottom + 12.dp
    } else {
        val balancedVert = max(max(statusTop + 16.dp, navBottom + 20.dp), max(minTop, minBottom))
        safeTop = balancedVert
        safeBottom = balancedVert
    }
    this.padding(
        start = horizontal,
        end = horizontal,
        top = safeTop,
        bottom = safeBottom
    )
}

/**
 * Safe bottom footer padding inside any Modal / Dialog / BottomSheet.
 * Guarantees generous bottom clearance (min 16.dp) and respects Android 3-button nav bar inset.
 */
fun Modifier.safeModalFooterPadding(
    horizontal: Dp = 14.dp,
    top: Dp = 10.dp,
    minBottom: Dp = 16.dp
): Modifier = composed {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = max(navBottom, minBottom)
    this.padding(start = horizontal, end = horizontal, top = top, bottom = bottom)
}

/**
 * Safe footer padding specifically for centered modal cards whose outer backdrop already
 * applies balanced safeModalBackdropPadding (prevents double nav-bar padding inside the card).
 */
fun Modifier.safeCenteredModalFooterPadding(
    horizontal: Dp = 14.dp,
    top: Dp = 10.dp,
    bottom: Dp = 14.dp
): Modifier = this.padding(start = horizontal, end = horizontal, top = top, bottom = bottom)

