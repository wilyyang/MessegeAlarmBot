package com.message.alarmbot.diagnostics.logging

import android.util.Log
import androidx.annotation.WorkerThread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class LogEntry(
    val id: Long,
    val timestamp: Long,
    val priority: Int,
    val tag: String,
    val message: String,
) {
    val level: String
        get() = when (priority) {
            Log.VERBOSE -> "V"
            Log.DEBUG -> "D"
            Log.INFO -> "I"
            Log.WARN -> "W"
            Log.ERROR -> "E"
            else -> "?"
        }

    fun formattedTime(): String = TIME_FORMAT.format(
        Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()),
    )

    private companion object {
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
    }
}

object Logger {
    const val BASIC_TAG_NAME = "MessageAlarmBot"
    private const val MAX_VISIBLE_LOGS = 500

    private val lock = Any()
    private var nextId = 0L
    private var saveLogHandler: SaveLogHandler? = null
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun setSaveLogHandler(handler: SaveLogHandler?) {
        saveLogHandler = handler
    }

    fun clear() {
        synchronized(lock) { _entries.value = emptyList() }
    }

    fun v(message: String, tag: String = BASIC_TAG_NAME) = write(Log.VERBOSE, tag, message)
    fun d(message: String, tag: String = BASIC_TAG_NAME) = write(Log.DEBUG, tag, message)
    fun i(message: String, tag: String = BASIC_TAG_NAME) = write(Log.INFO, tag, message)
    fun w(message: String, tag: String = BASIC_TAG_NAME) = write(Log.WARN, tag, message)
    fun e(message: String, tag: String = BASIC_TAG_NAME) = write(Log.ERROR, tag, message)
    fun print(message: String, tag: String, type: Int = Log.INFO) = write(type, tag, message)

    private fun write(priority: Int, tag: String, message: String) {
        val decoratedMessage = decorate(message)
        Log.println(priority, tag, decoratedMessage)
        synchronized(lock) {
            val entry = LogEntry(++nextId, System.currentTimeMillis(), priority, tag, decoratedMessage)
            _entries.value = (_entries.value + entry).takeLast(MAX_VISIBLE_LOGS)
        }
        saveLogHandler?.saveLogWithLaunch(message, priority, tag)
    }

    private fun decorate(message: String): String {
        val caller = Thread.currentThread().stackTrace.getOrNull(5)
        return if (caller == null) message else
            "${caller.methodName}() :\t$message (${caller.fileName}:${caller.lineNumber})"
    }
}

abstract class SaveLogHandler {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @WorkerThread
    fun saveLogWithLaunch(message: String, type: Int, tag: String) {
        scope.launch { saveLog(message, type, tag) }
    }

    @WorkerThread
    protected abstract suspend fun saveLog(message: String, type: Int, tag: String)
}
