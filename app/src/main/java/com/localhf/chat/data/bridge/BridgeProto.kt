package com.localhf.chat.data.bridge

import java.io.ByteArrayOutputStream

/**
 * Minimal protocol buffers reader/writer.
 *
 * The AntiGem hub speaks Connect with the `application/proto` codec. Two of its calls are all a chat needs
 * (`StartCascade`, `SendUserCascadeMessage`) and one reader (`GetCascadeTrajectorySteps`), so the whole descriptor
 * set is a few field numbers instead of a generated codebase.
 */
object BridgeProto {

    // ------------------------------------------------------------------ writing

    class Writer {
        private val out = ByteArrayOutputStream(256)

        fun toByteArray(): ByteArray = out.toByteArray()

        fun varint(field: Int, value: Long): Writer {
            if (value == 0L) return this // proto3: default values stay off the wire
            tag(field, 0)
            rawVarint(value)
            return this
        }

        fun bool(field: Int, value: Boolean): Writer = varint(field, if (value) 1L else 0L)

        fun string(field: Int, value: String?): Writer {
            if (value.isNullOrEmpty()) return this
            return bytes(field, value.toByteArray(Charsets.UTF_8))
        }

        fun bytes(field: Int, value: ByteArray): Writer {
            tag(field, 2)
            rawVarint(value.size.toLong())
            out.write(value)
            return this
        }

        fun message(field: Int, body: ByteArray): Writer {
            if (body.isEmpty()) return this
            return bytes(field, body)
        }

        private fun tag(field: Int, wire: Int) = rawVarint(((field shl 3) or wire).toLong())

        private fun rawVarint(value: Long) {
            var v = value
            while (true) {
                val b = (v and 0x7F).toInt()
                v = v ushr 7
                if (v == 0L) {
                    out.write(b)
                    return
                }
                out.write(b or 0x80)
            }
        }
    }

    // ------------------------------------------------------------------ reading

    /** One field of a parsed message: either a varint or length-delimited bytes. */
    class Field(val number: Int, val wireType: Int, val varint: Long, val bytes: ByteArray?)

    /** Parses a message into its fields, in wire order. Unknown fields are kept, nothing is interpreted. */
    fun parse(data: ByteArray): List<Field> {
        val out = ArrayList<Field>(16)
        var i = 0
        while (i < data.size) {
            val (tagValue, afterTag) = readVarint(data, i) ?: break
            i = afterTag
            val number = (tagValue ushr 3).toInt()
            val wire = (tagValue and 0x7).toInt()
            when (wire) {
                0 -> {
                    val (v, next) = readVarint(data, i) ?: break
                    i = next
                    out.add(Field(number, wire, v, null))
                }
                1 -> {
                    if (i + 8 > data.size) break
                    i += 8
                }
                2 -> {
                    val (lenValue, afterLen) = readVarint(data, i) ?: break
                    val len = lenValue.toInt()
                    if (len < 0 || afterLen + len > data.size) break
                    out.add(Field(number, wire, 0L, data.copyOfRange(afterLen, afterLen + len)))
                    i = afterLen + len
                }
                5 -> {
                    if (i + 4 > data.size) break
                    i += 4
                }
                else -> break // groups (3/4) never appear here
            }
        }
        return out
    }

    fun all(fields: List<Field>, number: Int): List<Field> = fields.filter { it.number == number }

    fun message(fields: List<Field>, number: Int): List<Field>? {
        val f = fields.lastOrNull { it.number == number && it.bytes != null } ?: return null
        return parse(f.bytes!!)
    }

    fun messageAll(fields: List<Field>, number: Int): List<List<Field>> =
        fields.filter { it.number == number && it.bytes != null }.map { parse(it.bytes!!) }

    fun string(fields: List<Field>, number: Int): String {
        val f = fields.lastOrNull { it.number == number && it.bytes != null } ?: return ""
        return f.bytes!!.toString(Charsets.UTF_8)
    }

    fun long(fields: List<Field>, number: Int, default: Long = 0L): Long =
        fields.lastOrNull { it.number == number && it.wireType == 0 }?.varint ?: default

    private fun readVarint(data: ByteArray, start: Int): Pair<Long, Int>? {
        var result = 0L
        var shift = 0
        var i = start
        while (i < data.size && shift < 64) {
            val b = data[i].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            i++
            if (b and 0x80 == 0) return result to i
            shift += 7
        }
        return null
    }
}
