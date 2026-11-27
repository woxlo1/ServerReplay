package com.woxloi.serverreplay.recording.format

import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32

/** 読み込んだ記録ファイルの内容。 */
data class RecordingFile(
    val sessionId: String,
    val createdAtNanos: Long,
    val events: List<RecordingEvent>,
)

/**
 * バイナリ形式 v1 の記録ファイルを読み込む。
 *
 * ファイル全体をメモリ上に展開し、ヘッダーとレコードを検証してからイベントを返す。
 * 破損・不正な形式・未対応バージョンは [RecordingFormatException] として扱う。
 */
object RecordingFileReader {

    /** 読み込みを許可するファイルサイズの上限。 */
    const val MAX_FILE_SIZE = 64L * 1024L * 1024L

    private const val FOOTER_SIZE = Long.SIZE_BYTES + Int.SIZE_BYTES

    /** ストリームを末尾まで読み込み、記録ファイルとして解析する。 */
    fun read(input: InputStream): RecordingFile {
        val bytes = readAll(input)
        if (bytes.size < RecordingFormat.MAGIC.length + FOOTER_SIZE) {
            throw RecordingFormatException("記録ファイルが短すぎます。")
        }

        val footerOffset = bytes.size - FOOTER_SIZE
        val footer = DataInputStream(ByteArrayInputStream(bytes, footerOffset, FOOTER_SIZE))
        val recordCount = footer.readLong()
        val storedChecksum = footer.readInt()
        if (recordCount < 0 || recordCount > Int.MAX_VALUE) {
            throw RecordingFormatException("レコード数が不正です: $recordCount")
        }

        val crc = CRC32()
        crc.update(bytes, 0, footerOffset)
        if (crc.value.toInt() != storedChecksum) {
            throw RecordingFormatException("記録ファイルのチェックサムが一致しません。")
        }

        val data = DataInputStream(ByteArrayInputStream(bytes, 0, footerOffset))
        val magic = ByteArray(RecordingFormat.MAGIC.length)
        data.readFully(magic)
        if (String(magic, Charsets.UTF_8) != RecordingFormat.MAGIC) {
            throw RecordingFormatException("記録ファイルの識別子が不正です。")
        }
        val version = data.readInt()
        if (version != RecordingFormat.VERSION) {
            throw RecordingFormatException("サポートされていないフォーマットバージョンです: $version")
        }

        val sessionId = FormatCodec.readString(data)
        val createdAtNanos = data.readLong()
        val events = ArrayList<RecordingEvent>(minOf(recordCount, MAX_LIST_SIZE.toLong()).toInt())
        try {
            repeat(recordCount.toInt()) {
                val sequence = data.readLong()
                val timestampNanos = data.readLong()
                val type = FormatCodec.readString(data)
                val world = FormatCodec.readNullableString(data)
                val fieldCount = data.readInt()
                if (fieldCount < 0) {
                    throw RecordingFormatException("追加情報の個数が不正です: $fieldCount")
                }
                val fields = LinkedHashMap<String, String>(fieldCount)
                repeat(fieldCount) {
                    val key = FormatCodec.readString(data)
                    val value = FormatCodec.readString(data)
                    fields[key] = value
                }
                events.add(RecordingEvent(sequence, timestampNanos, type, world, fields))
            }
        } catch (e: RecordingFormatException) {
            throw e
        } catch (e: EOFException) {
            throw RecordingFormatException("記録ファイルが途中で終わっています。", e)
        } catch (e: IllegalArgumentException) {
            throw RecordingFormatException("記録ファイルの内容が不正です。", e)
        } catch (e: IOException) {
            throw RecordingFormatException("記録ファイルを読み込めませんでした。", e)
        }

        if (data.available() != 0) {
            throw RecordingFormatException("レコード数と実際の内容が一致しません。")
        }
        return RecordingFile(sessionId, createdAtNanos, events)
    }

    private fun readAll(input: InputStream): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > MAX_FILE_SIZE) {
                throw RecordingFormatException("記録ファイルがサイズ上限を超えています。")
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private const val MAX_LIST_SIZE = 1_000_000
}
