package com.woxloi.serverreplay.recording.index

import com.woxloi.serverreplay.integration.ServerRecordingDirectoryResult
import com.woxloi.serverreplay.integration.ServerRecordingLayout
import com.woxloi.serverreplay.recording.format.RecordingFileReader
import com.woxloi.serverreplay.recording.format.RecordingFormatException
import com.woxloi.serverreplay.recording.integrity.IntegrityLimits
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.util.Locale

/**
 * 保存済みの形式 v1 記録ファイルから、固定名の SQLite インデックスを作り直し、
 * イベント本文を上限付きで検索する。
 *
 * 入力は記録ディレクトリ配下の固定形式 `.srr` だけを対象にする。
 * ファイル名は既存の解決器で検証し、シンボリックリンクは追跡しない。
 * インデックスは一時データベースへ書き、検証後に原子移動で公開する。
 */
object RecordingIndex {

    /** 対象ディレクトリのインデックスを一時ファイルから作り直す。 */
    fun rebuild(
        recordsDirectory: Path,
        serverId: String? = null,
    ): RecordingIndexRebuildResult {
        val resolved = resolveDirectory(recordsDirectory, serverId)
        if (resolved !is DirectoryResolution.Success) return resolved.toRebuildResult()
        val directory = resolved.directory

        val indexPath = when (val index = resolveIndexFile(directory)) {
            is IndexResolution.Success -> index.path
            IndexResolution.PathRejected -> return RecordingIndexRebuildResult.PathRejected
        }
        if (!loadDriver()) return RecordingIndexRebuildResult.DatabaseUnavailable

        val temporary = try {
            Files.createTempFile(directory, ".recordings-", ".db.tmp")
        } catch (_: IOException) {
            return RecordingIndexRebuildResult.IoError
        } catch (_: SecurityException) {
            return RecordingIndexRebuildResult.PathRejected
        }

        try {
            val counts = try {
                buildInto(temporary, directory)
            } catch (_: IndexLimitExceeded) {
                return RecordingIndexRebuildResult.LimitExceeded
            } catch (_: RecordingFormatException) {
                return RecordingIndexRebuildResult.InvalidRecordingFormat
            } catch (_: DatabaseWriteFailure) {
                return RecordingIndexRebuildResult.DatabaseWriteFailed
            } catch (_: LinkageError) {
                return RecordingIndexRebuildResult.DatabaseUnavailable
            } catch (_: SQLException) {
                return RecordingIndexRebuildResult.DatabaseWriteFailed
            } catch (_: IOException) {
                return RecordingIndexRebuildResult.IoError
            } catch (_: InvalidPathException) {
                return RecordingIndexRebuildResult.PathRejected
            } catch (_: SecurityException) {
                return RecordingIndexRebuildResult.PathRejected
            }

            publish(temporary, indexPath)
            return RecordingIndexRebuildResult.Success(counts.first, counts.second)
        } catch (_: IOException) {
            return RecordingIndexRebuildResult.DatabaseWriteFailed
        } catch (_: SecurityException) {
            return RecordingIndexRebuildResult.PathRejected
        } finally {
            runCatching { Files.deleteIfExists(temporary) }
        }
    }

    /** 固定名のインデックスから、検索語に一致する先頭部分を返す。 */
    fun search(
        recordsDirectory: Path,
        query: String,
        limit: Int = RecordingIndexLimits.DEFAULT_RESULT_LIMIT,
        serverId: String? = null,
    ): RecordingIndexSearchResult {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isEmpty() ||
            normalizedQuery.length > RecordingIndexLimits.MAX_QUERY_LENGTH ||
            limit < 1 || limit > RecordingIndexLimits.MAX_RESULT_LIMIT
        ) {
            return RecordingIndexSearchResult.InvalidQuery
        }

        val resolved = resolveDirectory(recordsDirectory, serverId)
        if (resolved !is DirectoryResolution.Success) return resolved.toSearchResult()
        val indexPath = when (val index = resolveIndexFile(resolved.directory)) {
            is IndexResolution.Success -> index.path
            IndexResolution.PathRejected -> return RecordingIndexSearchResult.PathRejected
        }
        if (!Files.isRegularFile(indexPath, LinkOption.NOFOLLOW_LINKS)) {
            return RecordingIndexSearchResult.IndexMissing
        }
        if (!loadDriver()) return RecordingIndexSearchResult.DatabaseUnavailable

        return try {
            open(indexPath).use { connection ->
                connection.createStatement().use { statement ->
                    statement.execute("PRAGMA query_only = ON")
                    statement.executeQuery("SELECT value FROM meta WHERE key = 'schema_version'").use { rows ->
                        if (!rows.next() || rows.getString(1) != RecordingIndexLimits.SCHEMA_VERSION.toString()) {
                            return@search RecordingIndexSearchResult.SchemaMismatch
                        }
                    }
                }

                val pattern = likePattern(normalizedQuery)
                val sql = """
                    SELECT file_name, sequence, event_type, world, matched_text
                    FROM event_text
                    WHERE text_lower LIKE ? ESCAPE '\'
                    ORDER BY file_name, sequence, row_id
                    LIMIT ?
                """.trimIndent()
                val hits = ArrayList<IndexSearchHit>(limit + 1)
                connection.prepareStatement(sql).use { statement ->
                    statement.setString(1, pattern)
                    statement.setInt(2, limit + 1)
                    statement.executeQuery().use { rows ->
                        while (rows.next() && hits.size <= limit) {
                            hits.add(
                                IndexSearchHit(
                                    fileName = rows.getString(1),
                                    sequence = rows.getLong(2),
                                    type = rows.getString(3),
                                    world = rows.getString(4),
                                    matchedText = rows.getString(5),
                                ),
                            )
                        }
                    }
                }

                val truncated = hits.size > limit
                RecordingIndexSearchResult.Success(if (truncated) hits.take(limit) else hits, truncated)
            }
        } catch (_: SQLException) {
            RecordingIndexSearchResult.SchemaMismatch
        } catch (_: LinkageError) {
            RecordingIndexSearchResult.DatabaseUnavailable
        } catch (_: IOException) {
            RecordingIndexSearchResult.IoError
        } catch (_: InvalidPathException) {
            RecordingIndexSearchResult.PathRejected
        } catch (_: SecurityException) {
            RecordingIndexSearchResult.PathRejected
        }
    }

    private fun buildInto(temporary: Path, directory: Path): Pair<Int, Int> {
        open(temporary).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute("PRAGMA journal_mode = OFF")
                statement.execute("PRAGMA synchronous = OFF")
                statement.execute("PRAGMA temp_store = MEMORY")
            }

            connection.autoCommit = false
            try {
                createSchema(connection)
                val counts = populate(connection, directory)
                connection.commit()
                connection.autoCommit = true
                verify(connection)
                return counts
            } catch (failure: Throwable) {
                runCatching { connection.rollback() }
                throw failure
            } finally {
                connection.autoCommit = true
            }
        }
    }

    private fun createSchema(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.execute(
                "CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)",
            )
            statement.execute(
                "INSERT INTO meta (key, value) VALUES ('schema_version', '${RecordingIndexLimits.SCHEMA_VERSION}')",
            )
            statement.execute(
                """
                CREATE TABLE recordings (
                    file_name TEXT PRIMARY KEY,
                    session_id TEXT NOT NULL,
                    created_at_nanos INTEGER NOT NULL,
                    size_bytes INTEGER NOT NULL,
                    manifest_present INTEGER NOT NULL,
                    event_count INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            statement.execute(
                """
                CREATE TABLE event_text (
                    row_id INTEGER PRIMARY KEY,
                    file_name TEXT NOT NULL,
                    sequence INTEGER NOT NULL,
                    event_type TEXT NOT NULL,
                    world TEXT,
                    field_key TEXT NOT NULL,
                    text_lower TEXT NOT NULL,
                    matched_text TEXT NOT NULL
                )
                """.trimIndent(),
            )
            statement.execute(
                "CREATE INDEX event_text_lower_idx ON event_text (text_lower)",
            )
        }
    }

    private fun populate(connection: Connection, directory: Path): Pair<Int, Int> {
        val recordingStatement = connection.prepareStatement(
            """
            INSERT INTO recordings
                (file_name, session_id, created_at_nanos, size_bytes, manifest_present, event_count)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        )
        val textStatement = connection.prepareStatement(
            """
            INSERT INTO event_text
                (file_name, sequence, event_type, world, field_key, text_lower, matched_text)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        )

        recordingStatement.use { recordings ->
            textStatement.use { texts ->
                var fileCount = 0
                var eventCount = 0L
                var rowCount = 0L

                for (candidate in sortedCandidates(directory)) {
                    if (fileCount >= RecordingIndexLimits.MAX_FILES) throw IndexLimitExceeded()
                    val recording = RecordingFileReader.read(Files.newInputStream(candidate))
                    if (eventCount + recording.events.size > RecordingIndexLimits.MAX_EVENTS) {
                        throw IndexLimitExceeded()
                    }

                    val fileName = candidate.fileName.toString()
                    val manifest = candidate.resolveSibling(fileName + IntegrityLimits.MANIFEST_EXTENSION)
                    recordings.setString(1, fileName)
                    recordings.setString(2, recording.sessionId)
                    recordings.setLong(3, recording.createdAtNanos)
                    recordings.setLong(4, Files.size(candidate))
                    recordings.setInt(5, if (Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) 1 else 0)
                    recordings.setInt(6, recording.events.size)
                    recordings.executeUpdate()

                    for (event in recording.events) {
                        fun addIndexedText(value: String, fieldKey: String) {
                            if (rowCount >= RecordingIndexLimits.MAX_INDEX_ROWS) throw IndexLimitExceeded()
                            if (addText(texts, fileName, event.sequence, event.type, event.world, fieldKey, value)) {
                                rowCount++
                            }
                        }

                        addIndexedText(event.type, "type")
                        event.world?.let { addIndexedText(it, "world") }
                        for ((key, value) in event.fields) {
                            addIndexedText(value, "field:$key")
                        }
                    }
                    eventCount += recording.events.size
                    fileCount++
                }
                return fileCount to eventCount.toInt()
            }
        }
    }

    private fun addText(
        statement: java.sql.PreparedStatement,
        fileName: String,
        sequence: Long,
        type: String,
        world: String?,
        fieldKey: String,
        value: String,
    ): Boolean {
        val boundedValue = boundText(value) ?: return false
        val boundedKey = boundText(fieldKey) ?: return false
        val boundedType = boundText(type) ?: return false
        val boundedWorld = world?.let { boundText(it) }

        statement.setString(1, fileName)
        statement.setLong(2, sequence)
        statement.setString(3, boundedType.second)
        if (boundedWorld == null) statement.setNull(4, java.sql.Types.VARCHAR)
        else statement.setString(4, boundedWorld.second)
        statement.setString(5, boundedKey.first)
        statement.setString(6, boundedValue.first)
        statement.setString(7, boundedValue.second)
        statement.executeUpdate()
        return true
    }

    private fun boundText(value: String): Pair<String, String>? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null
        val matched = if (trimmed.length > RecordingIndexLimits.MAX_TEXT_LENGTH) {
            trimmed.substring(0, RecordingIndexLimits.MAX_TEXT_LENGTH)
        } else {
            trimmed
        }
        return matched.lowercase(Locale.ROOT) to matched
    }

    private fun sortedCandidates(directory: Path): List<Path> {
        val candidates = ArrayList<Path>()
        Files.newDirectoryStream(directory).use { stream ->
            for (candidate in stream) {
                val fileName = candidate.fileName?.toString() ?: continue
                if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName)) continue
                if (!Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)) continue
                when (ReplayPaths.resolve(directory, fileName)) {
                    is ReplayPathResult.Success -> candidates.add(candidate)
                    is ReplayPathResult.Failure -> continue
                }
            }
        }
        return candidates.sortedBy { it.fileName.toString() }
    }

    private fun verify(connection: Connection) {
        connection.createStatement().use { statement ->
            statement.executeQuery("PRAGMA quick_check").use { rows ->
                if (!rows.next() || rows.getString(1) != "ok") throw DatabaseWriteFailure()
            }
        }
    }

    private fun publish(temporary: Path, target: Path) {
        try {
            Files.move(
                temporary,
                target,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun open(path: Path): Connection = DriverManager.getConnection("jdbc:sqlite:$path")

    private fun loadDriver(): Boolean = try {
        Class.forName("org.sqlite.JDBC")
        true
    } catch (_: ClassNotFoundException) {
        false
    } catch (_: LinkageError) {
        false
    }

    private fun likePattern(query: String): String {
        val lower = query.lowercase(Locale.ROOT)
        val escaped = lower
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }

    private fun resolveDirectory(
        recordsDirectory: Path,
        serverId: String?,
    ): DirectoryResolution {
        if (serverId != null) {
            return when (val resolved = ServerRecordingLayout.resolveDirectory(recordsDirectory, serverId)) {
                is ServerRecordingDirectoryResult.Success -> DirectoryResolution.Success(resolved.directory)
                ServerRecordingDirectoryResult.InvalidServerId -> DirectoryResolution.InvalidServerId
                ServerRecordingDirectoryResult.OutsideRoot -> DirectoryResolution.PathRejected
                ServerRecordingDirectoryResult.IoError -> DirectoryResolution.IoError
            }
        }

        return try {
            val base = recordsDirectory.toAbsolutePath().normalize()
            if (!Files.exists(base, LinkOption.NOFOLLOW_LINKS)) {
                DirectoryResolution.DirectoryMissing
            } else if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) {
                DirectoryResolution.PathRejected
            } else {
                DirectoryResolution.Success(base.toRealPath())
            }
        } catch (_: IOException) {
            DirectoryResolution.IoError
        } catch (_: InvalidPathException) {
            DirectoryResolution.PathRejected
        } catch (_: SecurityException) {
            DirectoryResolution.PathRejected
        }
    }

    private fun resolveIndexFile(directory: Path): IndexResolution = try {
        val index = directory.resolve(RecordingIndexLimits.INDEX_FILE_NAME).normalize()
        if (Files.exists(index, LinkOption.NOFOLLOW_LINKS) &&
            (!Files.isRegularFile(index, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(index))
        ) {
            IndexResolution.PathRejected
        } else {
            IndexResolution.Success(index)
        }
    } catch (_: InvalidPathException) {
        IndexResolution.PathRejected
    } catch (_: SecurityException) {
        IndexResolution.PathRejected
    }

    private sealed class DirectoryResolution {
        data class Success(val directory: Path) : DirectoryResolution()
        object DirectoryMissing : DirectoryResolution()
        object InvalidServerId : DirectoryResolution()
        object PathRejected : DirectoryResolution()
        object IoError : DirectoryResolution()

        fun toRebuildResult(): RecordingIndexRebuildResult = when (this) {
            is Success -> error("成功時は変換しません。")
            DirectoryMissing -> RecordingIndexRebuildResult.DirectoryMissing
            InvalidServerId -> RecordingIndexRebuildResult.InvalidServerId
            PathRejected -> RecordingIndexRebuildResult.PathRejected
            IoError -> RecordingIndexRebuildResult.IoError
        }

        fun toSearchResult(): RecordingIndexSearchResult = when (this) {
            is Success -> error("成功時は変換しません。")
            DirectoryMissing -> RecordingIndexSearchResult.DirectoryMissing
            InvalidServerId -> RecordingIndexSearchResult.InvalidServerId
            PathRejected -> RecordingIndexSearchResult.PathRejected
            IoError -> RecordingIndexSearchResult.IoError
        }
    }

    private sealed class IndexResolution {
        data class Success(val path: Path) : IndexResolution()
        object PathRejected : IndexResolution()
    }

    private class IndexLimitExceeded : Exception()

    private class DatabaseWriteFailure : Exception()
}
