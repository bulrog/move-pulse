package com.movepulse.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** A full-screen dialog when [onDismiss] is given, otherwise the content is shown in place (as a tab of the bottom bar). */
@Composable
fun DialogOrInline(onDismiss: (() -> Unit)?, content: @Composable () -> Unit) {
    if (onDismiss != null) {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) { content() }
    } else content()
}
