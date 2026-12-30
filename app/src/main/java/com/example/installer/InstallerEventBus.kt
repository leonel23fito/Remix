package com.example.installer

import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

object InstallerEventBus {
    private val logIdCounter = AtomicLong(1L)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())

    private val _results = MutableSharedFlow<ReceiverResultEvent>(extraBufferCapacity = 16)
    val results: SharedFlow<ReceiverResultEvent> = _results.asSharedFlow()

    private val _pendingConfirmIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val pendingConfirmIntent: SharedFlow<Intent> = _pendingConfirmIntent.asSharedFlow()

    private val _logs = MutableStateFlow<List<InstallLogEntry>>(emptyList())
    val logs: StateFlow<List<InstallLogEntry>> = _logs.asStateFlow()

    fun emitLog(level: LogLevel, message: String) {
        val entry = InstallLogEntry(
            id = logIdCounter.getAndIncrement(),
            timestamp = synchronized(timeFormatter) { timeFormatter.format(Date()) },
            level = level,
            message = message,
        )
        val current = _logs.value
        val updated = if (current.size >= 300) current.drop(1) + entry else current + entry
        _logs.value = updated
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun emitResult(event: ReceiverResultEvent) {
        _results.tryEmit(event)
    }

    fun emitConfirmIntent(intent: Intent) {
        _pendingConfirmIntent.tryEmit(intent)
    }
}
