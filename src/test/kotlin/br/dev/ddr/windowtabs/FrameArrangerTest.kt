package br.dev.ddr.windowtabs

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.testFramework.PlatformTestUtil
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.invocation.Invocation
import java.awt.Dimension
import java.awt.Frame
import java.awt.Point
import java.awt.Rectangle
import javax.swing.JFrame

/** Goes through [WindowTabsService.switchTo], which arranges the frames before and after raising the target. */
class FrameArrangerTest : WindowTabsTestCase() {
    private val service get() = WindowTabsService.getInstance()
    private val arranger get() = service.arranger

    fun `test a target left elsewhere turns placement off and minimizes the window left behind`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        val destination = fakeFrame()
        `when`(destination.isShowing).thenReturn(true)
        `when`(destination.locationOnScreen).thenReturn(Point(500, 500))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)
        dispatchEvents()
        verify(source, never()).extendedState = anyInt()

        placementChecks.single().run()

        assertFalse(arranger.placesFrames)
        verify(source).extendedState = Frame.ICONIFIED
    }

    fun `test a target that lands where it was sent keeps placement on`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        val destination = fakeFrame()
        `when`(destination.isShowing).thenReturn(true)
        `when`(destination.locationOnScreen).thenReturn(Point(10, 20))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)
        placementChecks.single().run()

        assertTrue(arranger.placesFrames)
        verify(source, never()).extendedState = anyInt()
    }

    fun `test a target window gone or hidden before the check leaves placement on`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        val destination = fakeFrame()
        `when`(destination.locationOnScreen).thenReturn(Point(500, 500))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        service.switchTo(project, target)
        service.switchTo(project, target)

        placementChecks.first().run()
        `when`(windowManager.getFrame(target)).thenReturn(null)
        placementChecks.last().run()

        assertTrue(arranger.placesFrames)
        verify(source, never()).extendedState = anyInt()
    }

    fun `test without placement the target takes the current size and the current window is minimized`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        val destination = fakeFrame(Frame.MAXIMIZED_BOTH)
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        arranger.placesFrames = false

        service.switchTo(project, target)

        verify(destination).extendedState = Frame.NORMAL
        verify(destination).size = Dimension(1000, 700)
        verify(destination, never()).bounds = any()
        verify(source, never()).extendedState = anyInt()

        dispatchEvents()
        assertEquals(listOf(target), focused)
        verify(source).extendedState = Frame.ICONIFIED
        assertEmpty(placementChecks)
    }

    fun `test without placement a maximized current window keeps the target maximized`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH)
        val destination = fakeFrame()
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        arranger.placesFrames = false

        service.switchTo(project, target)
        dispatchEvents()

        verify(destination).extendedState = Frame.MAXIMIZED_BOTH
        verify(destination, never()).size = any()
        verify(source, never()).extendedState = Frame.MAXIMIZED_BOTH or Frame.ICONIFIED
    }

    fun `test without placement a target already maximized like the current window is left alone`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH)
        val destination = fakeFrame(Frame.MAXIMIZED_BOTH)
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        arranger.placesFrames = false

        service.switchTo(project, target)
        dispatchEvents()

        verify(destination, never()).extendedState = anyInt()
        verify(destination, never()).size = any()
        verify(source, never()).extendedState = anyInt()
    }

    fun `test without placement a target already normal and of the same size is left alone`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        val destination = fakeFrame(Frame.NORMAL, Rectangle(500, 500, 1000, 700))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        arranger.placesFrames = false

        service.switchTo(project, target)

        verify(destination, never()).extendedState = anyInt()
        verify(destination, never()).size = any()
    }

    fun `test without placement a window stacked with the target stays up`() {
        assertFalse(minimizedAfterSwitch(Point(10, 20), Dimension(1000, 700), targetShowing = true))
    }

    fun `test without placement a window elsewhere is minimized`() {
        assertTrue(minimizedAfterSwitch(Point(500, 500), Dimension(1000, 700), targetShowing = true))
    }

    fun `test without placement a window in the same spot but of another size is minimized`() {
        assertTrue(minimizedAfterSwitch(Point(10, 20), Dimension(800, 600), targetShowing = true))
    }

    fun `test without placement a window is minimized when the target is not on screen to compare`() {
        assertTrue(minimizedAfterSwitch(Point(10, 20), Dimension(1000, 700), targetShowing = false))
    }

    fun `test without placement a window not on screen itself is minimized`() {
        assertTrue(
            minimizedAfterSwitch(Point(10, 20), Dimension(1000, 700), targetShowing = true, sourceShowing = false),
        )
    }

    /** Switches without placement from a window at 10,20 sized 1000x700 to one at [targetSpot] sized [targetSize]. */
    private fun minimizedAfterSwitch(
        targetSpot: Point,
        targetSize: Dimension,
        targetShowing: Boolean,
        sourceShowing: Boolean = true,
    ): Boolean {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        `when`(source.isShowing).thenReturn(sourceShowing)
        `when`(source.locationOnScreen).thenReturn(Point(10, 20))
        val destination = fakeFrame(Frame.NORMAL, Rectangle(targetSpot, targetSize))
        `when`(destination.isShowing).thenReturn(targetShowing)
        `when`(destination.locationOnScreen).thenReturn(targetSpot)
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        arranger.placesFrames = false

        service.switchTo(project, target)
        dispatchEvents()

        return mockingDetails(source).invocations.any { call: Invocation ->
            call.method.name == "setExtendedState" && call.arguments.single() == Frame.ICONIFIED
        }
    }

    fun `test without placement or a current window the target is only raised`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val destination = fakeFrame()
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        arranger.placesFrames = false

        service.switchTo(project, target)
        dispatchEvents()

        verify(destination, never()).extendedState = anyInt()
        assertEquals(listOf(target), focused)
    }

    fun `test without placement or a target window the current window stays up`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame()
        `when`(windowManager.getFrame(project)).thenReturn(source)
        arranger.placesFrames = false

        service.switchTo(project, target)
        dispatchEvents()

        verify(source, never()).extendedState = anyInt()
    }

    fun `test the real placement check runs on the event thread a moment later`() {
        var ran = false

        arranger.afterPlacement(Runnable { ran = ApplicationManager.getApplication().isDispatchThread })

        assertFalse(ran)
        PlatformTestUtil.waitWithEventsDispatching("the placement check never ran", { ran }, 5)
    }

    fun `test without placement closing the window on screen brings the neighbour back up`() {
        val neighbour = closeBeside(Frame.NORMAL, Frame.ICONIFIED)

        verify(neighbour).extendedState = Frame.NORMAL
        assertEquals(1, focused.size)
    }

    fun `test a neighbour minimized while maximized comes back maximized`() {
        val neighbour = closeBeside(Frame.MAXIMIZED_BOTH, Frame.ICONIFIED or Frame.MAXIMIZED_BOTH)

        verify(neighbour).extendedState = Frame.MAXIMIZED_BOTH
        assertEquals(1, focused.size)
    }

    fun `test a neighbour already up is only raised`() {
        val neighbour = closeBeside(Frame.NORMAL, Frame.MAXIMIZED_BOTH)

        verify(neighbour, never()).extendedState = anyInt()
        assertEquals(1, focused.size)
    }

    fun `test closing a minimized window leaves the neighbour alone`() {
        val neighbour = closeBeside(Frame.ICONIFIED, Frame.ICONIFIED)

        verify(neighbour, never()).extendedState = anyInt()
        assertEmpty(focused)
    }

    fun `test with placement closing a window leaves the neighbour alone`() {
        val neighbour = closeBeside(Frame.NORMAL, Frame.ICONIFIED, placesFrames = true)

        verify(neighbour, never()).extendedState = anyInt()
        assertEmpty(focused)
    }

    fun `test nothing comes back while the IDE exits`() {
        val realExiting = service.exiting
        service.exiting = { true }

        try {
            val neighbour = closeBeside(Frame.NORMAL, Frame.ICONIFIED)

            verify(neighbour, never()).extendedState = anyInt()
            assertEmpty(focused)
        } finally {
            service.exiting = realExiting
        }
    }

    /** Closes this test's project, its window in [closingState], beside one whose window is in [neighbourState]. */
    private fun closeBeside(
        closingState: Int,
        neighbourState: Int,
        placesFrames: Boolean = false,
    ): JFrame {
        val other = openAnotherProject("neighbour")
        val windowManager = fakeWindowManager()
        val closing = fakeFrame(closingState)
        val neighbour = fakeFrame(neighbourState)
        `when`(windowManager.getFrame(project)).thenReturn(closing)
        `when`(windowManager.getFrame(other)).thenReturn(neighbour)
        arranger.placesFrames = placesFrames

        service.projectClosing(project)
        dispatchEvents()

        assertTrue(focused.all { raised: Project -> raised == other })

        return neighbour
    }

    fun `test closing without a window of its own or of the neighbour brings nothing up`() {
        val other = openAnotherProject("neighbour")
        val windowManager = fakeWindowManager()
        val closing = fakeFrame()
        val neighbour = fakeFrame(Frame.ICONIFIED)
        `when`(windowManager.getFrame(other)).thenReturn(neighbour)
        arranger.placesFrames = false

        service.projectClosing(project)
        `when`(windowManager.getFrame(project)).thenReturn(closing)
        `when`(windowManager.getFrame(other)).thenReturn(null)
        service.projectClosing(project)
        dispatchEvents()

        verify(neighbour, never()).extendedState = anyInt()
        assertEmpty(focused)
    }

    fun `test closing the only project brings nothing up`() {
        val windowManager = fakeWindowManager()
        val closing = fakeFrame()
        `when`(windowManager.getFrame(project)).thenReturn(closing)
        arranger.placesFrames = false

        service.projectClosing(project)
        dispatchEvents()

        assertEmpty(focused)
    }
}
