package com.woxloi.serverreplay.recording.storage

import com.woxloi.serverreplay.recording.format.RecordingFileWriter
import com.woxloi.serverreplay.recording.format.RecordingFormat
import com.woxloi.serverreplay.recording.session.RecordingEvent
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE

/**
 * バッファから受け取ったイベントを一時ファイルへ書き出し、完了時に完成ファイルへ公開する。
 *
 * 保存先は指定されたディレクトリ直下の固定名だけを使用し、セッション ID にパス区切りを許さない。
 * 不完全なファイルを完成ファイルとして公開しないため、書き出し中は一時ファイル名を用いる。
 */
class RecordingStorage(
    private val directory: File,
    private val sessionId: String,
) : Closeable {

    private val finalPath: Path
    private val temporaryPath: Path
    private var writer: RecordingFileWriter? = null
    private var closed = false

    init {
        require(sessionId.isNotBlank()) { "セッション ID は空にできません。" }
        require(SESSION_ID_PATTERN.matches(sessionId)) {
            "セッション ID は英数字、'-'、'_' のみ使用できます: $sessionId"
        }
        val base = directory.toPath()
        finalPath = base.resolve("$sessionId${RecordingFormat.EXTENSION}")
        temporaryPath = base.resolve(".$sessionId${RecordingFormat.EXTENSION}.tmp")
    }

    /** 一時ファイルを開き、ヘッダーを書き込む。 */
    fun start(createdAtNanos: Long) {
        check(writer == null) { "記録ファイルは既に開始されています。" }
        check(!closed) { "記録ファイルは既に閉じられています。" }
        Files.createDirectories(directory.toPath())
        val stream = BufferedOutputStream(
            Files.newOutputStream(temporaryPath, CREATE, TRUNCATE_EXISTING, WRITE),
        )
        writer = RecordingFileWriter(stream, sessionId, createdAtNanos)
    }

    /** イベントを順次書き出す。 */
    fun append(events: Iterable<RecordingEvent>) {
        val active = writer ?: error("記録ファイルが開始されていません。")
        events.forEach(active::write)
    }

    /** 現在までに書き出した内容をフラッシュする。 */
    fun flush() {
        writer?.flush()
    }

    /** 完成ファイルを公開する。失敗時は一時ファイルを削除する。 */
    override fun close() {
        if (closed) return
        closed = true
        val active = writer ?: return
        try {
            active.close()
            try {
                Files.move(temporaryPath, finalPath, REPLACE_EXISTING, ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temporaryPath, finalPath, REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            runCatching { Files.deleteIfExists(temporaryPath) }
            throw e
        }
    }

    /** 完成ファイルのパス。close() 後に存在する。 */
    fun completedFile(): Path = finalPath

    private companion object {
        val SESSION_ID_PATTERN = Regex("[A-Za-z0-9_-]+")
    }
}
