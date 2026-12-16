package io.github.sonothamin.freeken.camera

/** The most recent control messages, kept in memory for bug reports. */
public object ProtocolLog {
    private const val MAX_LINES = 80
    private const val MAX_LENGTH = 2_000
    private val lines = ArrayDeque<String>()

    @Synchronized
    public fun add(line: String) {
        if (lines.size == MAX_LINES) lines.removeFirst()
        lines.addLast(line.take(MAX_LENGTH))
    }

    @Synchronized
    public fun dump(): String = lines.joinToString("\n")
}
