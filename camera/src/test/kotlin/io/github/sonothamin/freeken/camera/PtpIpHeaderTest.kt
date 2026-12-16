package io.github.sonothamin.freeken.camera

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PtpIpHeaderTest {
    @Test
    fun `encodes little-endian length then type`() {
        val bytes = PtpIpHeader(length = 16, type = PtpIpPacketType.COMMAND_REQUEST).encode()
        assertContentEquals(byteArrayOf(16, 0, 0, 0, 6, 0, 0, 0), bytes)
    }

    @Test
    fun `decode is the inverse of encode`() {
        val header = PtpIpHeader(length = 0x0102, type = PtpIpPacketType.END_DATA)
        assertEquals(header, PtpIpHeader.decode(header.encode()))
    }

    @Test
    fun `rejects short input`() {
        assertFailsWith<IllegalArgumentException> { PtpIpHeader.decode(ByteArray(7)) }
    }

    @Test
    fun `rejects unknown packet type`() {
        val bytes = byteArrayOf(8, 0, 0, 0, 99, 0, 0, 0)
        assertFailsWith<IllegalArgumentException> { PtpIpHeader.decode(bytes) }
    }

    @Test
    fun `rejects length smaller than header`() {
        assertFailsWith<IllegalArgumentException> { PtpIpHeader(4, PtpIpPacketType.EVENT) }
    }
}
