package com.vknxworks.fluxctrl.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Loads older messages, one page at a time. However a load ends, also called off, the next one can start. */
class OlderLoad(private val scope: CoroutineScope) {
    var running by mutableStateOf(false)
        private set

    fun start(load: suspend () -> Unit) {
        if (running) return
        running = true
        scope.launch {
            try {
                load()
            } finally {
                running = false
            }
        }
    }
}
