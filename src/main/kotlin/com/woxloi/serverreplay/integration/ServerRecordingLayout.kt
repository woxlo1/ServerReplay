package com.woxloi.serverreplay.integration

import com.woxloi.serverreplay.recording.integrity.IntegrityLimits
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path

/**
 * マルチサーバー記録のレイアウトを解決する。
 *
 * 記録ルート直下に検証済みサーバー ID のディレクトリを置き、
 * その配下だけに固定形式の `.srr` ファイルを配置する。
 * 生の入力文字列からパスを組み立てず、既存の `ReplayPaths` で最終的な解決も行う。
 */
object ServerRecordingLayout {

    /** サーバー ID だけから、記録ルート配下の安全なディレクトリを解決する。 */
    fun resolveDirectory(
        recordsRoot: Path,
        serverId: String,
    ): ServerRecordingDirectoryResult {
        val id = when (val parsed = ServerId.parse(serverId)) {
            is ServerIdResult.Valid -> parsed.id
            ServerIdResult.Invalid -> return ServerRecordingDirectoryResult.InvalidServerId
        }

        return try {
            val lexicalRoot = recordsRoot.toAbsolutePath().normalize()
            val root = if (Files.exists(lexicalRoot, LinkOption.NOFOLLOW_LINKS)) {
                lexicalRoot.toRealPath()
            } else {
                lexicalRoot
            }
            val directory = root.resolve(id.value).normalize()
            if (!directory.startsWith(root)) {
                return ServerRecordingDirectoryResult.OutsideRoot
            }
            if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS) &&
                !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)
            ) {
                return ServerRecordingDirectoryResult.OutsideRoot
            }

            ServerRecordingDirectoryResult.Success(directory)
        } catch (_: IOException) {
            ServerRecordingDirectoryResult.IoError
        } catch (_: InvalidPathException) {
            ServerRecordingDirectoryResult.IoError
        } catch (_: SecurityException) {
            ServerRecordingDirectoryResult.IoError
        }
    }

    /** サーバー ID とファイル名から、記録ルート配下の安全なパスを解決する。 */
    fun resolve(
        recordsRoot: Path,
        serverId: String,
        fileName: String,
    ): ServerRecordingLayoutResult {
        val directory = when (val resolved = resolveDirectory(recordsRoot, serverId)) {
            is ServerRecordingDirectoryResult.Success -> resolved.directory
            ServerRecordingDirectoryResult.InvalidServerId -> return ServerRecordingLayoutResult.InvalidServerId
            ServerRecordingDirectoryResult.OutsideRoot -> return ServerRecordingLayoutResult.OutsideRoot
            ServerRecordingDirectoryResult.IoError -> return ServerRecordingLayoutResult.IoError
        }
        if (!IntegrityLimits.FILE_NAME_PATTERN.matches(fileName)) {
            return ServerRecordingLayoutResult.InvalidFileName
        }

        return try {
            when (val resolved = ReplayPaths.resolve(directory, fileName)) {
                is ReplayPathResult.Success -> ServerRecordingLayoutResult.Success(directory, resolved.path)
                is ReplayPathResult.Failure -> ServerRecordingLayoutResult.InvalidFileName
            }
        } catch (_: IOException) {
            ServerRecordingLayoutResult.IoError
        } catch (_: InvalidPathException) {
            ServerRecordingLayoutResult.InvalidFileName
        } catch (_: SecurityException) {
            ServerRecordingLayoutResult.IoError
        }
    }
}
