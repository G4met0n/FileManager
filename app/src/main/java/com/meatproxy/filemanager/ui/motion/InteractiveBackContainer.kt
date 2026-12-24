package com.meatproxy.filemanager.ui.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Pass-through container that delegates predictive back gestures directly to Navigation Compose's
 * native `NavHost` (`SeekableTransitionState`) so the real previous destination (`Browse`, `Recent`,
 * etc.) is rendered live underneath during the back gesture instead of an empty background.
 */
@Composable
fun InteractiveBackContainer(
    enabled: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.fillMaxSize()) {
        content()
    }
}
