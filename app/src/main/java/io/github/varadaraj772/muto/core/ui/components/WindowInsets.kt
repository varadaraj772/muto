package io.github.varadaraj772.muto.core.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * True while the root scaffold owns the bottom inset (compact layout with a
 * navigation bar). Screens then exclude the bottom inset so content is not
 * padded twice.
 */
val LocalRootBottomBar = staticCompositionLocalOf { false }

@Composable
fun screenWindowInsets(): WindowInsets =
    if (LocalRootBottomBar.current) {
        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    } else {
        WindowInsets.safeDrawing
    }
