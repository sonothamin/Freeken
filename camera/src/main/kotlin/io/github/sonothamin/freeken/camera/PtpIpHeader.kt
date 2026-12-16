package io.github.sonothamin.freeken.camera

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** PTP/IP packet types as defined by the PTP/IP specification (CIPA DC-005). */
public enum class PtpIpPacketType(public val code: Int) {
    INIT_COMMAND_REQUEST(1),
    INIT_COMMAND_ACK(2),
    INIT_EVENT_REQUEST(3),
    INIT_EVENT_ACK(4),
    INIT_FAIL(5),
    COMMAND_REQUEST(6),
    COMMAND_RESPONSE(7),
    EVENT(8),
    START_DATA(9),
    DATA(10),
    CANCEL(11),
    END_DATA(12),
    PROBE_REQUEST(13),
    PROBE_RESPONSE(14),
    ;

    public companion object {
        public fun fromCode(code: Int): PtpIpPacketType? = entries.firstOrNull { it.code == code }
    }
}

/**
 * The 8-byte header that prefixes every PTP/IP packet: little-endian `length` (including the
 * header itself) followed by little-endian packet `type`.
 */
public data class PtpIpHeader(
    val length: Int,
    val type: PtpIpPacketType,
) {
    init {
        require(length >= SIZE) { "length must be at least $SIZE, was $length" }
    }

    public fun encode(): ByteArray =
        ByteBuffer.allocate(SIZE).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(length)
            .putInt(type.code)
            .array()

    public companion object {
        public const val SIZE: Int = 8

        /** @throws IllegalArgumentException if [bytes] is too short or carries an unknown type. */
        public fun decode(bytes: ByteArray): PtpIpHeader {
            require(bytes.size >= SIZE) { "need $SIZE bytes, got ${bytes.size}" }
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val length = buffer.getInt()
            val code = buffer.getInt()
            val type = requireNotNull(PtpIpPacketType.fromCode(code)) { "unknown PTP/IP packet type $code" }
            return PtpIpHeader(length, type)
        }
    }
}
