package com.th3web.lean.ui.components

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class LeanClipboard(
    private val clipboard: Clipboard,
    private val scope: CoroutineScope,
) {
    fun copy(text: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(LABEL, text)))
        }
    }

    fun paste(onText: (String) -> Unit) {
        scope.launch {
            val data = clipboard.getClipEntry()?.clipData ?: return@launch
            val text = (0 until data.itemCount)
                .asSequence()
                .mapNotNull { data.getItemAt(it)?.text?.toString() }
                .firstOrNull { it.isNotBlank() }
                ?: return@launch
            onText(text)
        }
    }

    private companion object {
        const val LABEL = "Lean"
    }
}

@Composable
internal fun rememberLeanClipboard(): LeanClipboard {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope) { LeanClipboard(clipboard, scope) }
}
