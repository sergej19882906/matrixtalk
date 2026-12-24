package com.matrix.messenger.ui.widgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.matrix.messenger.platform.openUrl

/**
 * Desktop: Compose Desktop has no bundled embedded browser, so the widget opens
 * in the system browser (where the user is signed into the widget host).
 */
@Composable
actual fun EmbeddedWidget(
    url: String,
    title: String,
    onBack: () -> Unit,
) {
    LaunchedEffect(url) {
        openUrl(url)
        onBack()
    }
}
