package com.woxloi.serverreplay.recording.catalog

import com.woxloi.serverreplay.integration.ServerRecordingDirectoryResult
import com.woxloi.serverreplay.integration.ServerRecordingLayout
import com.woxloi.serverreplay.recording.integrity.IntegrityLimits
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path
import java.util.PriorityQueue

/**
 * 保存済みの記録ファイルを、固定形式だけを対象に上限付きで一覧する。
 *
 * ディレクトリを再帰探索せず、シンボリックリンクを辿らず、
 * 既存の `ReplayPaths` で各ファイルを記録ディレクトリ配下へ解決する。
 * マニフェストの有無だけを返し、ダイジェスト検証は行わない。
 */
object RecordingCatalog {

    /**
     * ファイル名の昇順で一覧を返す。上限を超えた場合は先頭部分だけを返す。
     *
     * [serverId] を指定した場合は `recordsDirectory/<serverId>` だけを一覧する。
     * 省略した場合は従来どおり `recordsDirectory` 直下を一覧する。
     */
    fun list(
        recordsDirectory: Path,
        serverId: String? = null,
    ): RecordingCatalogResult {
        if (serverId == null) {
            return listResolved(recordsDirectory)
        }

        return when (val resolved = ServerRecordingLayout.resolveDirectory(recordsDirectory, serverId)) {
            is ServerRecordingDirectoryResult.Success -> listResolved(resolved.directory)
            ServerRecordingDirectoryResult.InvalidServerId -> RecordingCatalogResult.InvalidServerId
            ServerRecordingDirectoryResult.OutsideRoot -> RecordingCatalogResult.PathRejected
            ServerRecordingDirectoryResult.IoError -> RecordingCatalogResult.IoError
        }
    }

    private fun listResolved(recordsDirectory: Path): RecordingCatalogResult {
        return try {
            val base = recordsDirectory.toAbsolutePath().normalize()
            if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) {
                return RecordingCatalogResult.DirectoryMissing
            }
            val realBase = base.toRealPath()
            val keep = PriorityQueue<RecordingEntry>(compareByDescending { it.fileName })
            var truncated = false

            Files.newDirectoryStream(realBase).use { stream ->
                for (candidate in stream) {
                    val fileName = candidate.fileName?.toString() ?: continue
                    if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName)) continue
                    if (!Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)) continue

                    val recording = when (val resolved = ReplayPaths.resolve(realBase, fileName)) {
                        is ReplayPathResult.Success -> resolved.path
                        is ReplayPathResult.Failure -> continue
                    }
                    val manifest = recording.resolveSibling(fileName + IntegrityLimits.MANIFEST_EXTENSION)
                    val entry = RecordingEntry(
                        fileName = fileName,
                        sizeBytes = Files.size(recording),
                        manifestPresent = Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS),
                    )

                    if (keep.size < RecordingCatalogLimits.MAX_ENTRIES) {
                        keep.add(entry)
                    } else {
                        truncated = true
                        val largest = keep.peek()
                        if (largest != null && entry.fileName < largest.fileName) {
                            keep.poll()
                            keep.add(entry)
                        }
                    }
                }
            }

            RecordingCatalogResult.Success(keep.sortedBy { it.fileName }, truncated)
        } catch (_: IOException) {
            RecordingCatalogResult.IoError
        } catch (_: InvalidPathException) {
            RecordingCatalogResult.IoError
        } catch (_: SecurityException) {
            RecordingCatalogResult.IoError
        }
    }
}
