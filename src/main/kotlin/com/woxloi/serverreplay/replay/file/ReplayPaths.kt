package com.woxloi.serverreplay.replay.file

import com.woxloi.serverreplay.recording.format.RecordingFormat
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption
import java.nio.file.Path

/** 再生ファイルの解決結果。失敗時には日本語の理由を保持する。 */
sealed class ReplayPathResult {
    data class Success(val path: Path) : ReplayPathResult()

    data class Failure(val reason: String) : ReplayPathResult()
}

/**
 * 利用者指定のファイル名を記録ディレクトリ配下へ安全に解決する。
 *
 * ファイル名は固定形式だけを許可し、生のパス文字列をファイル API へ渡さない。
 * 解決後も正規パスが記録ディレクトリ配下にあることを確認する。
 */
object ReplayPaths {

    private val FILE_NAME_PATTERN = Regex("[A-Za-z0-9_-]+${Regex.escape(RecordingFormat.EXTENSION)}")

    fun resolve(recordsDirectory: Path, fileName: String): ReplayPathResult {
        if (!FILE_NAME_PATTERN.matches(fileName)) {
            return ReplayPathResult.Failure(
                "ファイル名は英数字、'-'、'_' と '${RecordingFormat.EXTENSION}' のみ使用できます。",
            )
        }

        return try {
            val base = recordsDirectory.toAbsolutePath().normalize()
            val realBase = if (Files.exists(base)) base.toRealPath() else base
            val candidate = realBase.resolve(fileName).normalize()

            if (!candidate.startsWith(realBase)) {
                return ReplayPathResult.Failure("記録ディレクトリ外のファイルは指定できません。")
            }

            if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS) &&
                !candidate.toRealPath().startsWith(realBase)
            ) {
                return ReplayPathResult.Failure("記録ディレクトリ外へのリンクは使用できません。")
            }

            ReplayPathResult.Success(candidate)
        } catch (_: IOException) {
            ReplayPathResult.Failure("ファイルの解決に失敗しました。")
        } catch (_: InvalidPathException) {
            ReplayPathResult.Failure("ファイル名が不正です。")
        } catch (_: SecurityException) {
            ReplayPathResult.Failure("ファイルへのアクセスが拒否されました。")
        }
    }
}
