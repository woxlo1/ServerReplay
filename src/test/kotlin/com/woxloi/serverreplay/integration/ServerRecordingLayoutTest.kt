package com.woxloi.serverreplay.integration

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir

/** サーバー ID 検証とサーバー別記録レイアウトを確認する。 */
class ServerRecordingLayoutTest {

    @field:TempDir
    lateinit var directory: File

    private val root: Path get() = directory.toPath().resolve("records")

    @Test
    fun `許可された文字のサーバーIDを受け付ける`() {
        val result = ServerId.parse("Paper-1_21")

        assertTrue(result is ServerIdResult.Valid)
        assertEquals("Paper-1_21", result.id.value)
    }

    @Test
    fun `最大長ちょうどのサーバーIDを受け付ける`() {
        val id = "a".repeat(ServerIdentityLimits.MAX_LENGTH)

        assertTrue(ServerId.parse(id) is ServerIdResult.Valid)
    }

    @Test
    fun `不正なサーバーIDを拒否する`() {
        val invalid = listOf(
            "",
            "a".repeat(ServerIdentityLimits.MAX_LENGTH + 1),
            "a/b",
            "a\\b",
            "..",
            "a.b",
            "サーバー",
            "a b",
        )

        for (raw in invalid) {
            assertEquals(ServerIdResult.Invalid, ServerId.parse(raw), "受け付けてはいけない ID: $raw")
        }
    }

    @Test
    fun `正しいサーバーIDとファイル名を解決できる`() {
        Files.createDirectories(root)

        val result = ServerRecordingLayout.resolve(root, "paper-1", "server.srr")

        assertTrue(result is ServerRecordingLayoutResult.Success)
        assertEquals(root.toRealPath().resolve("paper-1"), result.directory)
        assertEquals(result.directory.resolve("server.srr"), result.recording)
    }

    @Test
    fun `解決してもサーバーディレクトリは作成しない`() {
        Files.createDirectories(root)

        val result = ServerRecordingLayout.resolve(root, "new-server", "server.srr")

        assertTrue(result is ServerRecordingLayoutResult.Success)
        assertFalse(Files.exists(result.directory))
    }

    @Test
    fun `不正なサーバーIDはパス解決前に拒否する`() {
        val result = ServerRecordingLayout.resolve(root, "../outside", "server.srr")

        assertEquals(ServerRecordingLayoutResult.InvalidServerId, result)
    }

    @Test
    fun `不正なファイル名は拒否する`() {
        for (name in listOf("../evil.srr", "a/b.srr", "server.txt", "server.srr.bak", "")) {
            assertEquals(
                ServerRecordingLayoutResult.InvalidFileName,
                ServerRecordingLayout.resolve(root, "paper-1", name),
                "受け付けてはいけないファイル名: $name",
            )
        }
    }

    @Test
    fun `ルートパスの余分な区切りを正規化する`() {
        Files.createDirectories(root)
        val noisyRoot = root.resolve("missing").resolve("..")

        val result = ServerRecordingLayout.resolve(noisyRoot, "paper-1", "server.srr")

        assertTrue(result is ServerRecordingLayoutResult.Success)
        assertEquals(root.toRealPath().resolve("paper-1"), result.directory)
    }

    @Test
    fun `サーバーIDと同名の通常ファイルはディレクトリとして使わない`() {
        Files.createDirectories(root)
        Files.write(root.resolve("paper-1"), "not a directory".toByteArray(StandardCharsets.UTF_8))

        assertEquals(
            ServerRecordingLayoutResult.OutsideRoot,
            ServerRecordingLayout.resolve(root, "paper-1", "server.srr"),
        )
    }

    @Test
    fun `異なるサーバーの記録パスは分離する`() {
        Files.createDirectories(root)

        val first = ServerRecordingLayout.resolve(root, "paper-1", "server.srr")
        val second = ServerRecordingLayout.resolve(root, "velocity-1", "server.srr")

        assertTrue(first is ServerRecordingLayoutResult.Success)
        assertTrue(second is ServerRecordingLayoutResult.Success)
        assertEquals(root.toRealPath().resolve("paper-1"), first.directory)
        assertEquals(root.toRealPath().resolve("velocity-1"), second.directory)
        assertTrue(first.recording != second.recording)
    }

    @Test
    fun `サーバーディレクトリだけを解決できる`() {
        Files.createDirectories(root)

        val result = ServerRecordingLayout.resolveDirectory(root, "paper-1")

        assertTrue(result is ServerRecordingDirectoryResult.Success)
        assertEquals(root.toRealPath().resolve("paper-1"), result.directory)
        assertFalse(Files.exists(result.directory))
    }

    @Test
    fun `不正なサーバーIDはディレクトリ解決でも拒否する`() {
        assertEquals(
            ServerRecordingDirectoryResult.InvalidServerId,
            ServerRecordingLayout.resolveDirectory(root, "../outside"),
        )
    }

    @Test
    fun `サーバーIDと同名の通常ファイルはディレクトリ解決でも拒否する`() {
        Files.createDirectories(root)
        Files.write(root.resolve("paper-1"), "not a directory".toByteArray(StandardCharsets.UTF_8))

        assertEquals(
            ServerRecordingDirectoryResult.OutsideRoot,
            ServerRecordingLayout.resolveDirectory(root, "paper-1"),
        )
    }

    @Test
    fun `異なるサーバーのディレクトリは分離する`() {
        Files.createDirectories(root)

        val first = ServerRecordingLayout.resolveDirectory(root, "paper-1")
        val second = ServerRecordingLayout.resolveDirectory(root, "velocity-1")

        assertTrue(first is ServerRecordingDirectoryResult.Success)
        assertTrue(second is ServerRecordingDirectoryResult.Success)
        assertTrue(first.directory != second.directory)
    }
}
