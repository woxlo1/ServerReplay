package com.woxloi.serverreplay.command.export

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.camera.export.ReplayCinematicScript
import com.woxloi.serverreplay.camera.export.ReplayExportPaths
import com.woxloi.serverreplay.camera.export.ReplayExportResult
import com.woxloi.serverreplay.camera.plan.CameraLimits
import com.woxloi.serverreplay.camera.plan.ReplayCameraPlanResult
import com.woxloi.serverreplay.camera.plan.ReplayCameraPlanner
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.recording.format.RecordingFormat
import org.bukkit.command.CommandSender

/** `/sr export <file> [focus] [interval-millis]` を処理する。 */
class ExportSubcommand(
    private val source: CameraSessionSource?,
    private val target: CinematicExportTarget?,
) : Subcommand {

    override val name = "export"
    override val permission: String? = null
    override val description = "記録からカメラ経路をエクスポートします"
    override val usage = "export <file> [focus] [interval-millis]"

    override fun execute(
        sender: CommandSender,
        label: String,
        args: Array<out String>,
        environment: CommandEnvironment,
    ) {
        if (!sender.hasPermission(Permissions.STATUS)) {
            sender.sendMessage(Messages.noPermission())
            return
        }

        val cameraSource = source
        val exportTarget = target
        if (cameraSource == null || exportTarget == null) {
            sender.sendMessage(Messages.exportUnavailable())
            return
        }
        if (args.isEmpty() || args.size > 3) {
            sendUsage(sender, label)
            return
        }

        val fileName = args[0]
        val focus = args.getOrNull(1)
        if (focus != null && focus.isBlank()) {
            sender.sendMessage(Messages.exportInvalidArgument("追跡対象"))
            return
        }
        val intervalArgument = args.getOrNull(2)
        val intervalMillis = if (intervalArgument == null) {
            ReplayCameraPlanner.DEFAULT_INTERVAL_MILLIS
        } else {
            val parsed = intervalArgument.toLongOrNull()
            if (parsed == null || parsed <= 0) {
                sender.sendMessage(Messages.exportInvalidArgument("サンプリング間隔"))
                return
            }
            parsed
        }

        val session = when (val result = cameraSource.load(fileName)) {
            is CameraSessionResult.Success -> result.session
            CameraSessionResult.PathRejected -> {
                sender.sendMessage(Messages.exportPathRejected())
                return
            }
            CameraSessionResult.ReadFailed -> {
                sender.sendMessage(Messages.exportLoadFailed())
                return
            }
        }

        val planned = ReplayCameraPlanner.plan(
            session,
            focus = focus,
            intervalMillis = intervalMillis,
        )
        if (planned !is ReplayCameraPlanResult.Success) {
            sender.sendMessage(Messages.exportFailed())
            return
        }
        val path = planned.path

        val markers = session.snapshotIndex.entries.take(CameraLimits.MAX_MARKERS)
        val script = try {
            ReplayCinematicScript(
                sessionId = exportSessionId(fileName),
                world = path.frames.first().world,
                durationNanos = session.timeline.durationNanos,
                path = path,
                markers = markers,
            )
        } catch (_: IllegalArgumentException) {
            sender.sendMessage(Messages.exportFailed())
            return
        }

        val result = try {
            exportTarget.export(script, exportFileName(fileName))
        } catch (_: IllegalArgumentException) {
            sender.sendMessage(Messages.exportFailed())
            return
        }
        if (result !is ReplayExportResult.Success) {
            sender.sendMessage(Messages.exportFailed())
            return
        }

        sender.sendMessage(
            Messages.exportCompleted(
                fileName,
                result.path.fileName.toString(),
                path.frames.size,
                markers.size,
            ),
        )
    }

    private fun exportSessionId(fileName: String): String =
        fileName.removeSuffix(RecordingFormat.EXTENSION)

    private fun exportFileName(fileName: String): String =
        exportSessionId(fileName) + ReplayExportPaths.EXTENSION

    private fun sendUsage(sender: CommandSender, label: String) {
        sender.sendMessage(Messages.helpHeader())
        UsageFormatter.expand(usage).forEach { expanded ->
            sender.sendMessage(Messages.helpLine(label, expanded))
        }
        sender.sendMessage(Messages.helpFooter())
    }
}
