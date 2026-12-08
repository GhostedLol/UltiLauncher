package io.github.ghostedlol.ultilauncher.ui.components

import androidx.compose.ui.graphics.vector.PathParser
import org.junit.Assert.assertTrue
import org.junit.Test

class LineIconsTest {
    @Test
    fun `every icon path parses`() {
        LineIcons.all.forEach { path ->
            assertTrue(path, PathParser().parsePathString(path).toNodes().isNotEmpty())
        }
    }
}
