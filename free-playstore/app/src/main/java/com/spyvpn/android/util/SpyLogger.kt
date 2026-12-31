package com.spyvpn.android.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel { INFO, WARN, ERROR }

data class LogEntry(
    val timestampMs: Long,
    val tag: String,
    val level: LogLevel,
    val message: String
) {
    fun formattedTime(): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        return sdf.format(Date(timestampMs))
    }
}

object SpyLogger {
    private const val MAX_LOGS = 250
    private val buffer = ArrayDeque<LogEntry>(MAX_LOGS)
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    @Synchronized
    fun log(tag: String, message: String, level: LogLevel = LogLevel.INFO) {
        if (buffer.size >= MAX_LOGS) {
            buffer.removeFirst()
        }
        buffer.addLast(LogEntry(System.currentTimeMillis(), tag, level, message))
        _logs.value = buffer.toList()
    }

    fun i(tag: String, message: String) = log(tag, message, LogLevel.INFO)
    fun w(tag: String, message: String) = log(tag, message, LogLevel.WARN)
    fun e(tag: String, message: String) = log(tag, message, LogLevel.ERROR)

    @Synchronized
    fun clear() {
        buffer.clear()
        _logs.value = emptyList()
    }
}
