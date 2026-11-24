package com.woxloi.serverreplay.recording.format

import java.io.DataInput
import java.io.DataOutput

/**
 * 記録ファイル内の文字列を「長さ（int）+ UTF-8 バイト列」として読み書きする。
 *
 * null 許容文字列は長さ `-1` として表現する。
 */
internal object FormatCodec {

    fun writeString(output: DataOutput, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    fun readString(input: DataInput): String {
        val bytes = readBytes(input)
        return String(bytes, Charsets.UTF_8)
    }

    fun writeNullableString(output: DataOutput, value: String?) {
        if (value == null) {
            output.writeInt(NULL_LENGTH)
            return
        }
        writeString(output, value)
    }

    fun readNullableString(input: DataInput): String? {
        val length = input.readInt()
        if (length == NULL_LENGTH) return null
        require(length >= 0) { "文字列長が不正です: $length" }
        return String(readBytes(input, length), Charsets.UTF_8)
    }

    private fun readBytes(input: DataInput): ByteArray {
        val length = input.readInt()
        return readBytes(input, length)
    }

    private fun readBytes(input: DataInput, length: Int): ByteArray {
        require(length >= 0) { "文字列長が不正です: $length" }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return bytes
    }

    private const val NULL_LENGTH = -1
}
