package com.woxloi.serverreplay.command.debug

import com.woxloi.serverreplay.replay.file.ReplayFileLoader
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import com.woxloi.serverreplay.replay.file.ReplaySession
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * 記録ディレクトリ配下のファイルだけを読み込む [DebugSessionSource]。
 *
 * ファイル名は [ReplayPaths] で検証し、解決済みパスだけを open する。
 * 読み込み例外は利用者向け文字列へ変換せず、失敗の種別だけを返す。
 */
class ReplayFileDebugSessionSource(private val recordsDirectory: Path) : DebugSessionSource {

    override fun load(fileName: String): DebugSessionResult {
        val resolved = ReplayPaths.resolve(recordsDirectory, fileName)
        if (resolved is ReplayPathResult.Failure) return DebugSessionResult.PathRejected

        val path = (resolved as ReplayPathResult.Success).path
        return try {
            Files.newInputStream(path).use { input ->
                DebugSessionResult.Success(ReplaySession(ReplayFileLoader.load(input)))
            }
        } catch (_: IOException) {
            DebugSessionResult.ReadFailed
        } catch (_: SecurityException) {
            DebugSessionResult.PathRejected
        } catch (_: IllegalArgumentException) {
            DebugSessionResult.ReadFailed
        }
    }
}
