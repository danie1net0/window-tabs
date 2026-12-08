package br.dev.ddr.windowtabs

import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle

class PaintingTest {
    @Test
    fun `paints within bounds on a copy and disposes of it`() {
        val graphics: Graphics = mock(Graphics::class.java)
        val copy: Graphics = mock(Graphics::class.java)
        `when`(graphics.create(1, 2, 30, 40)).thenReturn(copy)
        val painted = mutableListOf<Graphics>()

        Painting.inBounds(graphics, Rectangle(1, 2, 30, 40)) { target: Graphics -> painted.add(target) }

        assertEquals(listOf(copy), painted)
        verify(copy).dispose()
    }

    @Test
    fun `paints on a whole copy and disposes of it`() {
        val graphics: Graphics = mock(Graphics::class.java)
        val copy: Graphics2D = mock(Graphics2D::class.java)
        `when`(graphics.create()).thenReturn(copy)
        val painted = mutableListOf<Graphics2D>()

        Painting.onCopy(graphics) { target: Graphics2D -> painted.add(target) }

        assertEquals(listOf(copy), painted)
        verify(copy).dispose()
    }
}
