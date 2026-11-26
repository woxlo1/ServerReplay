package com.woxloi.serverreplay.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

/** 公開 API の不変値と検証のテスト。 */
class CustomEventTest {

    @Test
    fun `検証済みの値とマップのコピーを保持する`() {
        val source = linkedMapOf("score" to "10", "note" to "clear")
        val event = CustomEvent.of("example.plugin", "TREASURE_FOUND", "world", source)
        source["score"] = "99"

        assertEquals("example.plugin", event.pluginId)
        assertEquals("TREASURE_FOUND", event.type)
        assertEquals("world", event.world)
        assertEquals(mapOf("score" to "10", "note" to "clear"), event.fields)
    }

    @Test
    fun `保持したマップは書き換えられない`() {
        val event = CustomEvent.of("example.plugin", "TICK", fields = mapOf("v" to "1"))
        val view = event.fields as MutableMap<String, String>

        assertFailsWith<UnsupportedOperationException> { view["v"] = "2" }
    }

    @Test
    fun `プラグイン ID は ASCII トークンだけ許可する`() {
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("", "TICK") }
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("bad id", "TICK") }
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("bad§id", "TICK") }
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("a".repeat(65), "TICK") }
    }

    @Test
    fun `イベント種別も同じ検証を通す`() {
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("example.plugin", "") }
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("example.plugin", "bad/type") }
    }

    @Test
    fun `ワールド名は省略できるが不正文字は拒否する`() {
        assertEquals(null, CustomEvent.of("example.plugin", "TICK").world)
        assertFailsWith<IllegalArgumentException> { CustomEvent.of("example.plugin", "TICK", "bad§world") }
        assertFailsWith<IllegalArgumentException> {
            CustomEvent.of("example.plugin", "TICK", "a".repeat(65))
        }
    }

    @Test
    fun `追加情報のキー、値、件数に上限を設ける`() {
        assertFailsWith<IllegalArgumentException> {
            CustomEvent.of("example.plugin", "TICK", fields = mapOf("bad key" to "1"))
        }
        assertFailsWith<IllegalArgumentException> {
            CustomEvent.of("example.plugin", "TICK", fields = mapOf("v" to "a§b"))
        }
        assertFailsWith<IllegalArgumentException> {
            CustomEvent.of("example.plugin", "TICK", fields = mapOf("v" to "a".repeat(257)))
        }
        assertFailsWith<IllegalArgumentException> {
            CustomEvent.of(
                "example.plugin",
                "TICK",
                fields = (1..17).associate { "k$it" to "v" },
            )
        }
    }

    @Test
    fun `識別子の検証は公開されている`() {
        assertFalse(CustomEvent.isValidId("has space"))
        assertEquals(true, CustomEvent.isValidId("example.plugin-v1"))
    }
}
