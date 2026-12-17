package io.github.sonothamin.freeken.camera

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

public enum class LogLevel(public val symbol: String) {
    SENT("→"),
    RECEIVED("←"),
    INFO("·"),
    WARN("!"),
    ERROR("✕"),
}

/** [routine] marks keep-alive traffic, which the log screen hides by default. */
public data class LogEntry(
    val id: Long,
    val timeMillis: Long,
    val level: LogLevel,
    val message: String,
    val routine: Boolean = false,
) {
    public fun format(): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timeMillis)) + " " + level.symbol + " " + message
}

/** Recent camera traffic and app events, kept in memory for bug reports. */
public object ProtocolLog {
    private const val MAX_ENTRIES = 2_000
    private const val MAX_ROUTINE = 100
    private const val MAX_LENGTH = 4_000
    private val buffer = ArrayDeque<LogEntry>()
    private var nextId = 0L
    private var routineCount = 0

    /** Mirrors each entry elsewhere, for example to logcat. */
    @Volatile
    public var sink: ((LogEntry) -> Unit)? = null

    public fun add(level: LogLevel, message: String, routine: Boolean = false) {
        val entry = synchronized(this) {
            val text = if (message.length > MAX_LENGTH) {
                message.take(MAX_LENGTH) + "… (${message.length} chars)"
            } else {
                message
            }
            val entry = LogEntry(nextId++, System.currentTimeMillis(), level, text, routine)
            // Keep-alive traffic has its own small budget, so it cannot push real requests out.
            if (routine && ++routineCount > MAX_ROUTINE) {
                buffer.removeAt(buffer.indexOfFirst { it.routine })
                routineCount--
            }
            if (buffer.size == MAX_ENTRIES && buffer.removeFirst().routine) routineCount--
            buffer.addLast(entry)
            entry
        }
        sink?.invoke(entry)
    }

    @Synchronized
    public fun entries(): List<LogEntry> = buffer.toList()

    @Synchronized
    public fun clear() {
        buffer.clear()
        routineCount = 0
    }

    public fun dump(): String = entries().joinToString("\n") { it.format() }
}
