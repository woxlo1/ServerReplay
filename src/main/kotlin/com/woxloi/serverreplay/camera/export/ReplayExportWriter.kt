package com.woxloi.serverreplay.camera.export

import com.woxloi.serverreplay.camera.plan.CameraLimits
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** 決定論的なテキストを一時ファイル経由でatomicに公開する。 */
object ReplayExportWriter {

    fun write(recordsDirectory: Path, fileName: String, text: String): ReplayExportResult {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > CameraLimits.MAX_OUTPUT_BYTES) {
            return ReplayExportResult.Failure(
                "エクスポート結果が上限の ${CameraLimits.MAX_OUTPUT_BYTES} バイトを超えました。",
            )
        }

        val resolved = ReplayExportPaths.resolve(recordsDirectory, fileName)
        if (resolved is ReplayExportPathResult.Failure) {
            return ReplayExportResult.Failure(resolved.reason)
        }
        val path = (resolved as ReplayExportPathResult.Success).path

        return try {
            Files.createDirectories(path.parent)
            val temporary = Files.createTempFile(path.parent, ".export-", ".tmp")
            try {
                Files.write(temporary, bytes)
                try {
                    Files.move(
                        temporary,
                        path,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (e: Exception) {
                runCatching { Files.deleteIfExists(temporary) }
                throw e
            }
            ReplayExportResult.Success(path)
        } catch (_: IOException) {
            ReplayExportResult.Failure("エクスポート先へ書き込めませんでした。")
        } catch (_: SecurityException) {
            ReplayExportResult.Failure("エクスポート先へのアクセスが拒否されました。")
        }
    }
}
