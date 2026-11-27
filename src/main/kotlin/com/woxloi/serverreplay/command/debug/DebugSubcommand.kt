package com.woxloi.serverreplay.command.debug

import com.woxloi.serverreplay.command.CommandEnvironment
import com.woxloi.serverreplay.command.Permissions
import com.woxloi.serverreplay.command.Subcommand
import com.woxloi.serverreplay.command.UsageFormatter
import com.woxloi.serverreplay.core.message.Messages
import com.woxloi.serverreplay.debugger.model.ReplayBreakpoint
import com.woxloi.serverreplay.debugger.model.ReplayEventTrace
import com.woxloi.serverreplay.debugger.runtime.ReplayInspector
import java.util.concurrent.TimeUnit
import org.bukkit.command.CommandSender

/** `/sr debug <file> <millis> [type] [world] [sequence]` を処理する。 */
class DebugSubcommand(private val source: DebugSessionSource?) : Subcommand {

    override val name = "debug"
    override val permission: String? = null
    override val description = "記録済みリプレイを検査します"
    override val usage = "debug <file> <millis> [type] [world] [sequence]"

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

        val debugSource = source
        if (debugSource == null) {
            sender.sendMessage(Messages.debugUnavailable())
            return
        }
        if (args.size < 2 || args.size > 5) {
            sendUsage(sender, label)
            return
        }

        val fileName = args[0]
        val millis = args[1].toLongOrNull()
        if (millis == null || millis < 0) {
            sender.sendMessage(Messages.debugInvalidArgument("ミリ秒"))
            return
        }
        val elapsedNanos = try {
            Math.multiplyExact(millis, MILLIS_TO_NANOS)
        } catch (_: ArithmeticException) {
            sender.sendMessage(Messages.debugInvalidArgument("指定した時刻が大きすぎます"))
            return
        }

        val type = args.getOrNull(2)?.takeIf { it.isNotBlank() }
        val world = args.getOrNull(3)?.takeIf { it.isNotBlank() }
        val sequenceArgument = args.getOrNull(4)
        val sequence = if (sequenceArgument == null) {
            null
        } else {
            val parsed = sequenceArgument.toLongOrNull()
            if (parsed == null || parsed < 0) {
                sender.sendMessage(Messages.debugInvalidArgument("連番"))
                return
            }
            parsed
        }
        val breakpoints = if (type == null && world == null && sequence == null) {
            emptyList()
        } else {
            listOf(ReplayBreakpoint(type, world, sequence))
        }

        val session = when (val result = debugSource.load(fileName)) {
            is DebugSessionResult.Success -> result.session
            DebugSessionResult.PathRejected -> {
                sender.sendMessage(Messages.debugPathRejected())
                return
            }
            DebugSessionResult.ReadFailed -> {
                sender.sendMessage(Messages.debugLoadFailed())
                return
            }
        }

        val inspection = try {
            val trace = ReplayEventTrace.from(session.timeline)
            ReplayInspector.inspect(session, elapsedNanos, breakpoints, trace)
        } catch (_: IllegalArgumentException) {
            sender.sendMessage(Messages.debugInvalidArgument("条件または時刻"))
            return
        }

        sender.sendMessage(Messages.debugInspectionHeader(fileName, millis))
        val current = inspection.currentEntry
        if (current == null) {
            sender.sendMessage(Messages.debugNoCurrentEvent())
        } else {
            sender.sendMessage(Messages.debugCurrentEvent(current.sequence, current.type, current.world))
        }

        val state = inspection.state
        if (state == null) {
            sender.sendMessage(Messages.debugNoProjectedState())
        } else {
            sender.sendMessage(
                Messages.debugProjectedState(
                    state.playerNames.size,
                    TimeUnit.NANOSECONDS.toMillis(state.snapshotTimestampNanos),
                ),
            )
        }
        sender.sendMessage(Messages.debugMatchedBreakpoints(inspection.matchedBreakpoints.size))
    }

    private fun sendUsage(sender: CommandSender, label: String) {
        sender.sendMessage(Messages.helpHeader())
        UsageFormatter.expand(usage).forEach { expanded ->
            sender.sendMessage(Messages.helpLine(label, expanded))
        }
        sender.sendMessage(Messages.helpFooter())
    }

    private companion object {
        const val MILLIS_TO_NANOS = 1_000_000L
    }
}
