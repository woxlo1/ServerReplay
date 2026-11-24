package com.woxloi.serverreplay.recording.format

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** FormatCodec の文字列ラウンドトリップを確認する。 */
class FormatCodecTest {

    @Test
    fun `日本語文字列をラウンドトリップする`() {
        val bytes = write { FormatCodec.writeString(it, "ワールド") }
        val input = DataInputStream(ByteArrayInputStream(bytes))

        assertEquals("ワールド", FormatCodec.readString(input))
    }

    @Test
    fun `null 許容文字列をラウンドトリップする`() {
        val bytes = write {
            FormatCodec.writeNullableString(it, null)
            FormatCodec.writeNullableString(it, "world")
        }
        val input = DataInputStream(ByteArrayInputStream(bytes))

        assertNull(FormatCodec.readNullableString(input))
        assertEquals("world", FormatCodec.readNullableString(input))
    }

    @Test
    fun `不正な文字列長は拒否する`() {
        val input = DataInputStream(ByteArrayInputStream(byteArrayOf(-1, -1, -1, -2)))

        assertFailsWith<IllegalArgumentException> { FormatCodec.readString(input) }
    }

    private fun write(body: (DataOutputStream) -> Unit): ByteArray {
        val buffer = ByteArrayOutputStream()
        val output = DataOutputStream(buffer)
        body(output)
        output.flush()
        return buffer.toByteArray()
    }
}
