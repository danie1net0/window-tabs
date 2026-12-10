package br.dev.ddr.windowtabs

import com.intellij.openapi.wm.impl.IdeFrameImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.awt.Dimension
import java.awt.Frame
import java.awt.Rectangle
import java.awt.event.ComponentEvent
import java.awt.event.ComponentListener
import javax.swing.SwingUtilities

class NormalSizesTest {
    @Test
    fun `remembers a normal window's size and follows its resizes`() {
        val sizes = NormalSizes()
        val frame = frame(Frame.NORMAL, Dimension(800, 600))

        sizes.track(frame)
        `when`(frame.size).thenReturn(Dimension(1000, 700))
        listenerOf(frame).componentResized(ComponentEvent(frame, ComponentEvent.COMPONENT_RESIZED))
        SwingUtilities.invokeAndWait {}

        assertEquals(Dimension(1000, 700), sizes.of(frame))
    }

    @Test
    fun `keeps the last normal size while the window is maximized`() {
        val sizes = NormalSizes()
        val frame = frame(Frame.NORMAL, Dimension(800, 600))
        sizes.track(frame)

        `when`(frame.extendedState).thenReturn(Frame.MAXIMIZED_BOTH)
        `when`(frame.size).thenReturn(Dimension(1920, 1080))
        listenerOf(frame).componentResized(ComponentEvent(frame, ComponentEvent.COMPONENT_RESIZED))
        SwingUtilities.invokeAndWait {}

        assertEquals(Dimension(800, 600), sizes.of(frame))
    }

    @Test
    fun `knows nothing of a window that was maximized all along or never tracked`() {
        val sizes = NormalSizes()
        val maximized = frame(Frame.MAXIMIZED_BOTH, Dimension(1920, 1080))

        sizes.track(maximized)

        assertNull(sizes.of(maximized))
        assertNull(sizes.of(frame(Frame.NORMAL, Dimension(800, 600))))
    }

    @Test
    fun `reads a resize only after the events queued with it`() {
        val sizes = NormalSizes()
        val frame = frame(Frame.NORMAL, Dimension(800, 600))
        sizes.track(frame)
        val resize = ComponentEvent(frame, ComponentEvent.COMPONENT_RESIZED)

        SwingUtilities.invokeAndWait {
            `when`(frame.size).thenReturn(Dimension(1920, 1080))
            listenerOf(frame).componentResized(resize)
            `when`(frame.extendedState).thenReturn(Frame.MAXIMIZED_BOTH)
        }
        SwingUtilities.invokeAndWait {}

        assertEquals(Dimension(800, 600), sizes.of(frame))
    }

    @Test
    fun `falls back on the size the IDE saved for a window maximized all along`() {
        val sizes = NormalSizes()
        val frame = mock(IdeFrameImpl::class.java)
        `when`(frame.extendedState).thenReturn(Frame.MAXIMIZED_BOTH)
        `when`(frame.normalBounds).thenReturn(Rectangle(10, 20, 900, 650))
        val unsaved = mock(IdeFrameImpl::class.java)
        val unreadable = mock(IdeFrameImpl::class.java)
        `when`(unreadable.normalBounds).thenThrow(NoSuchMethodError("getNormalBounds"))

        sizes.track(frame)

        assertEquals(Dimension(900, 650), sizes.of(frame))
        assertNull(sizes.of(unsaved))
        assertNull(sizes.of(unreadable))
    }

    @Test
    fun `listens to a window once however often it is tracked`() {
        val sizes = NormalSizes()
        val frame = frame(Frame.NORMAL, Dimension(800, 600))

        sizes.track(frame)
        sizes.track(frame)

        verify(frame, times(1)).addComponentListener(any())
    }

    private fun frame(
        state: Int,
        size: Dimension,
    ): Frame {
        val frame = mock(Frame::class.java)
        `when`(frame.extendedState).thenReturn(state)
        `when`(frame.size).thenReturn(size)

        return frame
    }

    private fun listenerOf(frame: Frame): ComponentListener {
        val listener: ArgumentCaptor<ComponentListener> = ArgumentCaptor.forClass(ComponentListener::class.java)
        verify(frame).addComponentListener(listener.capture())

        return listener.value
    }
}
