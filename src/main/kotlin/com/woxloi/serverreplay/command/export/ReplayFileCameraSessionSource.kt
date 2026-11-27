package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.replay.file.ReplayFileLoader
import com.woxloi.serverreplay.replay.file.ReplayPathResult
import com.woxloi.serverreplay.replay.file.ReplayPaths
import com.woxloi.serverreplay.replay.file.ReplaySession
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * 記録ディレクトリ配下のファイルだけを読み込む [CameraSessionSource]。
 *
 * ファイル名は [ReplayPaths] で検証し、解決済みパスだけを open する。
 */
class ReplayFileCameraSessionSource(private val recordsDirectory: Path) : CameraSessionSource {

    override fun load(fileName: String): CameraSessionResult {
        val resolved = ReplayPaths.resolve(recordsDirectory, fileName)
        if (resolved is ReplayPathResult.Failure) return CameraSessionResult.PathRejected

        val path = (resolved as ReplayPathResult.Success).path
        return try {
            Files.newInputStream(path).use { input ->
                CameraSessionResult.Success(ReplaySession(ReplayFileLoader.load(input)))
            }
        } catch (_: IOException) {
            CameraSessionResult.ReadFailed
        } catch (_: SecurityException) {
            CameraSessionResult.PathRejected
        } catch (_: IllegalArgumentException) {
            CameraSessionResult.ReadFailed
        }
    }
}
