package com.woxloi.serverreplay.integration

import com.woxloi.serverreplay.recording.session.EventRecorder
import com.woxloi.serverreplay.recording.session.RecordingSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerItemSnapshot
import com.woxloi.serverreplay.recording.snapshot.ContainerSnapshot
import com.woxloi.serverreplay.recording.snapshot.EntitySnapshot
import com.woxloi.serverreplay.recording.snapshot.PlayerSnapshot
import com.woxloi.serverreplay.recording.snapshot.SignSnapshot
import com.woxloi.serverreplay.recording.snapshot.SnapshotRecorder
import com.woxloi.serverreplay.recording.snapshot.TerrainBlockSnapshot
import java.util.UUID

/**
 * 記録から再生適用までの全パイプラインで使う決定論的 fixture。
 *
 * Bukkit、実サーバー、ブラウザを使わず、記録境界へ渡す値と期待値だけを固定する。
 * 時刻はナノ秒の明示的な列で与え、時計やスレッドに依存しない。
 */
object FullPipelineFixture {

    const val SESSION_ID = "fullpipe"
    const val FILE_NAME = "fullpipe.srr"
    const val WORLD_NAME = "world"
    const val WORLD_NAME_REPLAY = "replay_fullpipe_world"
    const val CREATED_AT_NANOS = 1_000L

    /** この fixture から書き出される形式 v1 ファイル全体の SHA-256。 */
    const val EXPECTED_SHA256 = "b433c19cfa1abc89b9493bb1fc4b2c5fffd0ce3d49671cf653484e5e83b8b37e"

    /** スナップショットと 5 件のイベントに対応する記録時刻。 */
    val RECORDING_TIMES = longArrayOf(
        1_000L,
        1_010L,
        1_020L,
        1_030L,
        1_040L,
        1_050L,
    )

    val PARTICIPANT_UUID: UUID = UUID.fromString("00000000-0000-4000-8000-000000000001")
    val ENTITY_UUID: UUID = UUID.fromString("00000000-0000-4000-8000-000000000002")

    val EXPECTED_EVENT_TYPES = listOf(
        "SNAPSHOT",
        EventRecorder.TYPE_PLAYER_JOIN,
        EventRecorder.TYPE_BLOCK_PLACE,
        EventRecorder.TYPE_CONTAINER_CHANGE,
        EventRecorder.TYPE_PLAYER_CHAT,
        EventRecorder.TYPE_BLOCK_BREAK,
    )

    /** スナップショットは参加者 1 名、エンティティ 1 体、地形 2 ブロック、コンテナ 1 台、看板 1 枚を持つ。 */
    fun snapshot() = RecordingSnapshot(
        timestampNanos = CREATED_AT_NANOS,
        world = WORLD_NAME,
        timeTicks = 1_000L,
        raining = false,
        thundering = false,
        players = listOf(
            PlayerSnapshot(
                uuid = PARTICIPANT_UUID.toString(),
                name = "Alice",
                x = 1.5,
                y = 64.0,
                z = 2.5,
                yaw = 10.0f,
                pitch = 0.0f,
            ),
        ),
        entities = listOf(
            EntitySnapshot(
                uuid = ENTITY_UUID.toString(),
                type = "COW",
                x = 3.5,
                y = 64.0,
                z = 4.5,
                yaw = 20.0f,
                pitch = 0.0f,
            ),
        ),
        terrain = listOf(
            TerrainBlockSnapshot(0, 63, 0, "GRASS_BLOCK"),
            TerrainBlockSnapshot(-1, 64, -1, "DIAMOND_BLOCK"),
        ),
        containers = listOf(
            ContainerSnapshot(
                x = 3,
                y = 65,
                z = 3,
                type = "CHEST",
                items = listOf(ContainerItemSnapshot(0, "DIAMOND", 2)),
            ),
        ),
        signs = listOf(
            SignSnapshot(4, 65, 4, "OAK_SIGN", listOf("first", "second")),
        ),
    )

    /** 記録境界へfixture のイベントを順に渡す。不正入力はここでは渡さない。 */
    fun recordAll(events: EventRecorder, snapshots: SnapshotRecorder) {
        snapshots.capture(snapshot())
        events.playerJoin("Alice", WORLD_NAME)
        events.blockPlace("Alice", WORLD_NAME, "STONE", 1, 64, 1)
        events.containerChange(
            playerName = "Alice",
            world = WORLD_NAME,
            blockType = "CHEST",
            x = 2,
            y = 64,
            z = 2,
            items = listOf(
                ContainerItemSnapshot(0, "DIAMOND", 1),
                ContainerItemSnapshot(3, "IRON_INGOT", 4),
            ),
        )
        events.playerChat("Alice", WORLD_NAME, "clear")
        events.blockBreak("Alice", WORLD_NAME, "GRASS_BLOCK", 0, 63, 0)
    }
}
