package com.woxloi.serverreplay.camera.export

import com.woxloi.serverreplay.camera.plan.CameraLimits
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.Locale

/** シネマティック文書を依存なしの決定論的な LF テキストへ変換して書き出す。 */
object ReplayCinematicExporter {

    const val SCHEMA_VERSION = 1

    private const val HEADER = "SRREPLAY-CAMERA"

    /** 同一入力から常に同一バイト列を返す。 */
    fun toText(script: ReplayCinematicScript): String {
        val output = StringBuilder()
        output.append(HEADER).append(' ').append(script.schemaVersion).append('\n')
        output.append("session ").append(escape(script.sessionId)).append('\n')
        output.append("world ").append(escape(script.world)).append('\n')
        output.append("duration-ns ").append(script.durationNanos).append('\n')
        output.append("frames ").append(script.path.frames.size).append('\n')

        script.path.frames.forEach { frame ->
            output.append("frame ")
                .append(frame.elapsedNanos).append(' ')
                .append(frame.sequence).append(' ')
                .append(format(frame.x)).append(' ')
                .append(format(frame.y)).append(' ')
                .append(format(frame.z)).append(' ')
                .append(format(frame.yaw.toDouble())).append(' ')
                .append(format(frame.pitch.toDouble())).append(' ')
                .append(escape(frame.targetUuid)).append(' ')
                .append(escapeOptional(frame.targetName)).append(' ')
                .append(escapeOptional(frame.targetType)).append(' ')
                .append(escape(frame.world)).append('\n')
        }

        output.append("markers ").append(script.markers.size).append('\n')
        script.markers.forEach { marker ->
            output.append("marker ")
                .append(marker.elapsedNanos).append(' ')
                .append(marker.sequence).append(' ')
                .append(escape(marker.snapshot.world)).append('\n')
        }
        output.append("END\n")

        val bytes = output.toString().toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= CameraLimits.MAX_OUTPUT_BYTES) {
            "エクスポート結果が上限の ${CameraLimits.MAX_OUTPUT_BYTES} バイトを超えました。"
        }
        return String(bytes, StandardCharsets.UTF_8)
    }

    fun export(
        script: ReplayCinematicScript,
        recordsDirectory: Path,
        fileName: String,
    ): ReplayExportResult {
        val text = try {
            toText(script)
        } catch (e: IllegalArgumentException) {
            return ReplayExportResult.Failure(e.message ?: "エクスポート文書が不正です。")
        }
        return ReplayExportWriter.write(recordsDirectory, fileName, text)
    }

    private fun format(value: Double): String = String.format(Locale.ROOT, "%.6f", value)

    private fun escapeOptional(value: String?): String = value?.let(::escape) ?: "-"

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
        .replace(" ", "\\s")
}
