package com.woxloi.serverreplay.recording.format

import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.Closeable
import java.io.DataOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.CheckedOutputStream

/**
 * 記録イベントをバイナリ形式 v1 で書き出すライター。
 *
 * チェックサムはヘッダーとレコードのみを対象とし、フッター自身は対象にしない。
 * このクラスはバッファを保持せず、渡されたストリームへ順次書き出す。
 */
class RecordingFileWriter(
    output: OutputStream,
    sessionId: String,
    createdAtNanos: Long,
) : Closeable {

    private val rawOutput = output
    private val checksum = CRC32()
    private val checked = CheckedOutputStream(output, checksum)
    private val data = DataOutputStream(checked)
    private var recordCount = 0L
    private var closed = false

    init {
        require(sessionId.isNotBlank()) { "セッション ID は空にできません。" }
        data.write(RecordingFormat.MAGIC.toByteArray(Charsets.UTF_8))
        data.writeInt(RecordingFormat.VERSION)
        FormatCodec.writeString(data, sessionId)
        data.writeLong(createdAtNanos)
    }

    /** イベント 1 件を書き出す。 */
    fun write(event: RecordingEvent) {
        check(!closed) { "記録ファイルは既に閉じられています。" }
        data.writeLong(event.sequence)
        data.writeLong(event.timestampNanos)
        FormatCodec.writeString(data, event.type)
        FormatCodec.writeNullableString(data, event.world)
        data.writeInt(event.fields.size)
        event.fields.forEach { (key, value) ->
            FormatCodec.writeString(data, key)
            FormatCodec.writeString(data, value)
        }
        recordCount++
    }

    /** 現在までに書き出した内容をストリームへフラッシュする。 */
    fun flush() {
        check(!closed) { "記録ファイルは既に閉じられています。" }
        data.flush()
    }

    /** フッターを書き出してストリームを閉じる。二重呼び出しは無視する。 */
    override fun close() {
        if (closed) return
        closed = true
        data.flush()
        val footer = DataOutputStream(rawOutput)
        footer.writeLong(recordCount)
        footer.writeInt(checksum.value.toInt())
        footer.flush()
        data.close()
    }
}
