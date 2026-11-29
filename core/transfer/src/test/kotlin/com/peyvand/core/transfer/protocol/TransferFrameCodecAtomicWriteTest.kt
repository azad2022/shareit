package com.peyvand.core.transfer.protocol

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TransferFrameCodecAtomicWriteTest {

    @Test
    fun writeEmitsOneCompleteFrameInOneOutputWriteCall() {
        val sessionId = UUID.randomUUID()
        val expected = TransferFrame(
            protocolVersion = TransferFrameCodec.CHAT_ATTACHMENT_PROTOCOL_VERSION,
            type = TransferFrameType.BATCH_OFFER,
            sessionId = sessionId,
            payload = ByteArray(16) { it.toByte() },
        )
        val bytes = ByteArrayOutputStream()
        var writeCalls = 0
        val output = object : OutputStream() {
            override fun write(value: Int) {
                writeCalls += 1
                bytes.write(value)
            }

            override fun write(source: ByteArray, offset: Int, length: Int) {
                writeCalls += 1
                bytes.write(source, offset, length)
            }
        }

        TransferFrameCodec.write(expected, output)

        assertEquals(1, writeCalls)
        val actual = TransferFrameCodec.read(bytes.toByteArray().inputStream())
        assertNotNull(actual)
        assertEquals(expected, actual)
    }
}
