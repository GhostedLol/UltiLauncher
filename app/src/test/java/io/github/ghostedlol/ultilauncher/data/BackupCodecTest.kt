package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.settings.BackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** org.json is Android's at runtime; Robolectric provides a real one. */
@RunWith(RobolectricTestRunner::class)
class BackupCodecTest {
    @Test fun roundTripKeepsTypes() {
        val entries = listOf(
            BackupCodec.Entry("theme", "string", "Claude"),
            BackupCodec.Entry("haptics", "boolean", false),
            BackupCodec.Entry("wallpaper_dim", "float", 0.5f),
            BackupCodec.Entry("count", "int", 3),
            BackupCodec.Entry("stamp", "long", 1234567890123L),
            BackupCodec.Entry("hidden_apps", "set", setOf("a/b#0", "c/d#0")),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(entries, "1.1.0")).associateBy { it.key }
        assertEquals("Claude", decoded.getValue("theme").value)
        assertEquals(false, decoded.getValue("haptics").value)
        assertEquals(0.5f, decoded.getValue("wallpaper_dim").value)
        assertEquals(3, decoded.getValue("count").value)
        assertEquals(1234567890123L, decoded.getValue("stamp").value)
        assertEquals(setOf("a/b#0", "c/d#0"), decoded.getValue("hidden_apps").value)
    }

    @Test fun deviceStateIsLeftOut() {
        val json = BackupCodec.encode(
            listOf(BackupCodec.Entry("shell_open_apps", "string", "[]"), BackupCodec.Entry("theme", "string", "Black")),
            "1.1.0",
        )
        assertFalse(json.contains("shell_open_apps"))
        assertEquals(listOf("theme"), BackupCodec.decode(json).map { it.key })
    }

    @Test fun rejectsOtherFiles() {
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode("{\"hello\":1}") }
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode("not json") }
    }
}
