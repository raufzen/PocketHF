package com.localhf.chat

import com.localhf.chat.data.bridge.BridgeProto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgeProtoTest {

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun `string field uses tag length and utf8 bytes`() {
        val body = BridgeProto.Writer().string(7, "ab").toByteArray()
        // field 7, wire type 2 -> tag 0x3a, length 2, then "ab"
        assertEquals("3a026162", hex(body))
    }

    @Test
    fun `varint field carries its value and zero stays off the wire`() {
        assertEquals("2001", hex(BridgeProto.Writer().varint(4, 1).toByteArray()))
        assertTrue(BridgeProto.Writer().varint(4, 0).toByteArray().isEmpty())
    }

    @Test
    fun `nested messages round trip`() {
        val item = BridgeProto.Writer().string(1, "hello").toByteArray()
        val message = BridgeProto.Writer().string(1, "cascade-1").message(2, item).varint(22, 1).toByteArray()

        val fields = BridgeProto.parse(message)
        assertEquals("cascade-1", BridgeProto.string(fields, 1))
        assertEquals(1L, BridgeProto.long(fields, 22))
        val nested = BridgeProto.message(fields, 2)!!
        assertEquals("hello", BridgeProto.string(nested, 1))
    }

    @Test
    fun `a long varint and a large body decode without an offset drift`() {
        val big = "x".repeat(300)
        val body = BridgeProto.Writer().string(1, big).varint(2, 300_000L).toByteArray()
        val fields = BridgeProto.parse(body)
        assertEquals(big, BridgeProto.string(fields, 1))
        assertEquals(300_000L, BridgeProto.long(fields, 2))
    }

    @Test
    fun `trajectory steps are read the way the agy chat reads them`() {
        // one Step: type (1) = 2 FINISH, planner_response (20) { modified_response (8) = "hi" }
        val planner = BridgeProto.Writer().string(8, "hi").toByteArray()
        val step = BridgeProto.Writer().varint(1, 2).message(20, planner).toByteArray()
        // GetCascadeTrajectoryStepsResponse: repeated Step = 1
        val response = BridgeProto.Writer().message(1, step).message(1, step).toByteArray()

        val steps = BridgeProto.messageAll(BridgeProto.parse(response), 1)
        assertEquals(2, steps.size)
        val text = BridgeProto.message(steps.last(), 20)?.let { BridgeProto.string(it, 8) }
        assertEquals("hi", text)
        assertEquals(2L, BridgeProto.long(steps.last(), 1))
    }
}
