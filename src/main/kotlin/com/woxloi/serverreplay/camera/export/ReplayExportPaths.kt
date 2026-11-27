package com.woxloi.serverreplay.camera.export

import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path

/** エクスポート先を記録ディレクトリ直下の固定拡張子へ安全に解決する。 */
object ReplayExportPaths {

    const val EXTENSION = ".camera.txt"

    private val FILE_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(EXTENSION)}")

    fun resolve(recordsDirectory: Path, fileName: String): ReplayExportPathResult {
        if (!FILE_NAME_PATTERN.matches(fileName)) {
            return ReplayExportPathResult.Failure(
                "ファイル名は英数字、'-'、'_' と '$EXTENSION' のみ使用できます。",
            )
        }

        return try {
            val base = recordsDirectory.toAbsolutePath().normalize()
            val realBase = if (Files.exists(base)) base.toRealPath() else base
            val candidate = realBase.resolve(fileName).normalize()

            if (!candidate.startsWith(realBase)) {
                return ReplayExportPathResult.Failure("記録ディレクトリ外のファイルは指定できません。")
            }
            if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS) &&
                !candidate.toRealPath().startsWith(realBase)
            ) {
                return ReplayExportPathResult.Failure("記録ディレクトリ外へのリンクは使用できません。")
            }

            ReplayExportPathResult.Success(candidate)
        } catch (_: IOException) {
            ReplayExportPathResult.Failure("ファイルの解決に失敗しました。")
        } catch (_: InvalidPathException) {
            ReplayExportPathResult.Failure("ファイル名が不正です。")
        } catch (_: SecurityException) {
            ReplayExportPathResult.Failure("ファイルへのアクセスが拒否されました。")
        }
    }
}
