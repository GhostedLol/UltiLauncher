package io.github.ghostedlol.ultilauncher.shell.shizuku

import io.github.ghostedlol.ultilauncher.shell.apps.OpenApp
import io.github.ghostedlol.ultilauncher.shell.apps.withTasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShizukuTasksTest {

    @Test
    fun taskRoundTrips() {
        val task = ShellTask(42, "com.example", "com.example.Main", 1234L, running = false)
        assertEquals(task, ShellTask.decode(task.encode()))
    }

    @Test
    fun taskWithoutClassRoundTrips() {
        val task = ShellTask(7, "com.example", null, 0L, running = true)
        assertEquals(task, ShellTask.decode(task.encode()))
    }

    @Test
    fun malformedLinesAreNull() {
        assertNull(ShellTask.decode(""))
        assertNull(ShellTask.decode("x\tcom.example\t\t0\ttrue"))
        assertNull(ShellTask.decode("1\t\t\t0\ttrue"))
        assertNull(ShellTask.decode("1\tcom.example"))
    }

    @Test
    fun appsTakeTheirNewestTaskAndClosedOnesLeave() {
        val apps = listOf(
            OpenApp("com.mail", label = "Mail"),
            OpenApp("com.maps", label = "Maps"),
            OpenApp("com.work", userSerial = 10L, label = "Work"),
        )
        val tasks = listOf(
            ShellTask(1, "com.mail", "com.mail.Old", 10L, true),
            ShellTask(2, "com.mail", "com.mail.New", 20L, true),
        )
        val result = apps.withTasks(tasks)
        // Mail has two windows: the newest is the main tab, the older one an extra tab.
        assertEquals(listOf("com.mail", "com.mail", "com.work"), result.map { it.packageName })
        assertEquals(2, result[0].taskId)
        assertEquals("com.mail.New", result[0].className)
        assertEquals(1, result[1].taskId)
        assertEquals(1, result[1].taskKey)
        assertNull(result[2].taskId)
    }

    @Test
    fun knownClassNameIsKept() {
        val apps = listOf(OpenApp("com.mail", className = "com.mail.Launcher", label = "Mail"))
        val result = apps.withTasks(listOf(ShellTask(5, "com.mail", "com.mail.Compose", 1L, true)))
        assertEquals("com.mail.Launcher", result.single().className)
        assertEquals(5, result.single().taskId)
    }
}
