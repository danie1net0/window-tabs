package br.dev.ddr.windowtabs

import com.intellij.ide.GeneralSettings
import com.intellij.ide.impl.ProjectUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtilRt
import com.intellij.openapi.wm.IdeFrame
import com.intellij.openapi.wm.impl.welcomeScreen.WelcomeFrame
import com.intellij.testFramework.PlatformTestUtil
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.MockedStatic
import org.mockito.Mockito.CALLS_REAL_METHODS
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import java.awt.Color
import java.awt.Container
import java.awt.Dimension
import java.awt.Frame
import java.awt.GraphicsDevice
import java.awt.Point
import java.awt.Rectangle
import java.nio.file.Files
import javax.swing.JPanel

class WindowTabsServiceTest : WindowTabsTestCase() {
    private val service get() = WindowTabsService.getInstance()

    fun `test lists open projects in the order they were opened`() {
        val second = openAnotherProject("second")
        val third = openAnotherProject("third")

        assertEquals(listOf(project, second, third), openProjects())
    }

    fun `test forgets closed projects`() {
        val second = openAnotherProject("second")
        assertEquals(listOf(project, second), openProjects())

        service.close(second)
        dispatchEvents()

        assertTrue(second.isDisposed)
        assertEquals(listOf(project), openProjects())
    }

    fun `test closing a project that is already gone does nothing`() {
        val gone = closedProject()

        service.close(gone)
        dispatchEvents()

        assertEquals(listOf(project), openProjects())
    }

    fun `test shows the projects still reopening after the open ones`() {
        service.expectReopening(listOf(WindowTab.Reopening("/work/b", "b"), WindowTab.Reopening("/work/c", "c")))

        val tabs = service.tabs(project)

        assertEquals(listOf(keyOf(project), "/work/b", "/work/c"), tabs.map { tab: WindowTab -> tab.key })
        assertInstanceOf(tabs[1], WindowTab.Reopening::class.java)
    }

    fun `test a reopened project takes its placeholder's place`() {
        val directory = Files.createTempDirectory("late")
        val path = directory.toString()
        service.expectReopening(listOf(WindowTab.Reopening(path, "late"), WindowTab.Reopening("/work/last", "last")))
        service.tabs(project)

        Files.createDirectories(directory.resolve(".idea"))
        val late = PlatformTestUtil.loadAndOpenProject(directory, testRootDisposable)
        val tabs = service.tabs(project)

        assertEquals(listOf(keyOf(project), keyOf(late), "/work/last"), tabs.map { tab: WindowTab -> tab.key })
        assertSame(late, (tabs[1] as WindowTab.Open).project)
    }

    fun `test the window's own project counts as open before ProjectManager lists it`() {
        val gone = closedProject()
        service.expectReopening(listOf(WindowTab.Reopening(keyOf(gone), "closed")))

        val tabs = service.tabs(gone)

        assertEquals(listOf(project, gone), tabs.map { tab: WindowTab -> (tab as WindowTab.Open).project })
    }

    fun `test other windows keep the placeholder of a window ProjectManager does not list yet`() {
        val gone = closedProject()
        service.expectReopening(listOf(WindowTab.Reopening(keyOf(gone), "closed")))
        service.tabs(gone)

        val tabs = service.tabs(project)

        assertEquals(listOf(keyOf(project), keyOf(gone)), tabs.map { tab: WindowTab -> tab.key })
        assertInstanceOf(tabs[1], WindowTab.Reopening::class.java)
    }

    fun `test finishing the reopen drops what never opened and refreshes`() {
        service.expectReopening(listOf(WindowTab.Reopening("/work/missing", "missing")))
        val calls = recordTabsChanged()

        service.reopenFinished()
        dispatchEvents()

        assertEquals(listOf(project), openProjects())
        assertEquals(1, service.tabs(project).size)
        assertEquals(1, calls())
    }

    fun `test a first window outside the last session ends the wait at once`() {
        service.expectReopening(listOf(WindowTab.Reopening("/work/missing", "missing")))

        service.projectOpened(project)
        dispatchEvents()

        assertEquals(1, service.tabs(project).size)
    }

    fun `test a project opening forgets its badge`() {
        var reads = 0
        val read: () -> Color = {
            reads++
            Color.PINK
        }
        ProjectBadge.colorFor(keyOf(project), read)

        service.projectOpened(project)
        dispatchEvents()
        ProjectBadge.colorFor(keyOf(project), read)

        assertEquals(2, reads)
    }

    fun `test the mouse is only asked about a component on screen`() {
        val hidden = mock(Container::class.java)
        val shown = mock(Container::class.java)
        `when`(shown.isShowing).thenReturn(true)
        `when`(shown.getMousePosition(true)).thenReturn(Point(4, 2))

        assertNull(service.mouseOver(JPanel()))
        assertEquals(Point(4, 2), service.mouseOver(showingWithMouseAt(Point(4, 2))))
        assertNull(WindowTabsService.mouseOverShowing(hidden))
        assertEquals(Point(4, 2), WindowTabsService.mouseOverShowing(shown))
    }

    /** A panel that says it is on screen with the mouse over it, which a headless test cannot otherwise have. */
    private fun showingWithMouseAt(point: Point): JPanel =
        object : JPanel() {
            override fun isShowing(): Boolean = true

            override fun getMousePosition(allowChildren: Boolean): Point = point
        }

    fun `test notifies listeners on the event thread`() {
        val calls = recordTabsChanged()

        service.notifyChanged()
        assertEquals(0, calls())

        dispatchEvents()
        assertEquals(1, calls())
    }

    fun `test switching moves the target frame over a normal current frame`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.NORMAL, Rectangle(10, 20, 1000, 700))
        val destination = fakeFrame()
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)

        verify(destination).bounds = Rectangle(10, 20, 1000, 700)
        verify(destination, times(2)).extendedState = Frame.NORMAL
        assertEmpty(focused)

        dispatchEvents()
        assertEquals(listOf(target), focused)
    }

    fun `test switching keeps the target maximized when the current frame is`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH, Rectangle(1920, 0, 2560, 1440))
        val destination = fakeFrame(Frame.NORMAL, Rectangle(0, 0, 800, 600))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)

        verify(destination).bounds = Rectangle(2800, 420, 800, 600)
        verify(destination).extendedState = Frame.MAXIMIZED_BOTH
        assertEmpty(placementChecks)
    }

    fun `test switching leaves a target maximized on the same screen alone`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH)
        val destination = fakeFrame(Frame.MAXIMIZED_BOTH)
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)

        verify(destination, never()).bounds = any()
        verify(destination, never()).extendedState = anyInt()
        dispatchEvents()
        assertEquals(listOf(target), focused)
    }

    fun `test switching moves a target maximized on another screen`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH, Rectangle(1920, 0, 2560, 1440))
        val destination = fakeFrame(Frame.MAXIMIZED_BOTH, Rectangle(0, 0, 800, 600), mock(GraphicsDevice::class.java))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)

        verify(destination).bounds = Rectangle(2800, 420, 800, 600)
        verify(destination).extendedState = Frame.MAXIMIZED_BOTH
    }

    fun `test a target maximized on another screen keeps the size it had unmaximized`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH, Rectangle(1920, 0, 2560, 1440))
        val destination = fakeFrame(Frame.NORMAL, Rectangle(0, 0, 800, 600), mock(GraphicsDevice::class.java))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        service.projectOpened(target)
        dispatchEvents()
        `when`(destination.extendedState).thenReturn(Frame.MAXIMIZED_BOTH)
        `when`(destination.size).thenReturn(Dimension(1920, 1080))

        service.switchTo(project, target)

        verify(destination).bounds = Rectangle(2800, 420, 800, 600)
        verify(destination).extendedState = Frame.MAXIMIZED_BOTH
    }

    fun `test a target that is not maximized goes by its own size`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame(Frame.MAXIMIZED_BOTH, Rectangle(1920, 0, 2560, 1440))
        val destination = fakeFrame(Frame.NORMAL, Rectangle(0, 0, 800, 600))
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(target)).thenReturn(destination)
        service.projectOpened(target)
        dispatchEvents()
        `when`(destination.size).thenReturn(Dimension(1000, 700))

        service.switchTo(project, target)

        verify(destination).bounds = Rectangle(2700, 370, 1000, 700)
    }

    fun `test switching without the current frame leaves the target where it is`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val destination = fakeFrame()
        `when`(windowManager.getFrame(target)).thenReturn(destination)

        service.switchTo(project, target)

        verify(destination, never()).extendedState = anyInt()
        dispatchEvents()
        assertEquals(listOf(target), focused)
    }

    fun `test switching without the target frame touches nothing`() {
        val target = openAnotherProject("target")
        val windowManager = fakeWindowManager()
        val source = fakeFrame()
        `when`(windowManager.getFrame(project)).thenReturn(source)

        service.switchTo(project, target)

        verify(source, never()).extendedState
    }

    fun `test the real focus leaves a project without a window alone`() {
        val target = openAnotherProject("target")

        service.switchTo(project, target)
        dispatchEvents()

        assertFalse(target.isDisposed)
    }

    fun `test the real focus raises the frame through AWT as well`() {
        val target = openAnotherProject("target")
        val realFocus: (Project) -> Unit = service.focusWindow
        val windowManager = fakeWindowManager()
        val frame = fakeFrame()
        val content: JPanel =
            object : JPanel() {
                override fun getParent(): Container = frame
            }
        `when`((frame as IdeFrame).component).thenReturn(content)
        `when`(windowManager.getFrame(target)).thenReturn(frame)

        mockStatic(ProjectUtil::class.java, CALLS_REAL_METHODS).use { platform: MockedStatic<ProjectUtil> ->
            realFocus(target)

            platform.verify { ProjectUtil.focusProjectWindow(target, true) }
        }

        verify(frame).toFront()
    }

    fun `test a drag in a window ProjectManager does not list yet still counts its own tab`() {
        val gone = closedProject()

        service.move(gone, keyOf(gone), keyOf(project))

        assertEquals(listOf(keyOf(gone), keyOf(project)), service.tabs(gone).map { tab: WindowTab -> tab.key })
    }

    fun `test moving a tab changes the order and refreshes`() {
        val second = openAnotherProject("second")
        val calls = recordTabsChanged()

        service.move(project, keyOf(second), keyOf(project))
        dispatchEvents()

        assertEquals(listOf(second, project), openProjects())
        assertEquals(1, calls())
    }

    fun `test the strip follows the settings and the OS`() {
        assertFalse(service.showsStrip(1))
        assertTrue(service.showsStrip(2))

        service.isMac = true
        assertFalse(service.showsStrip(2))
        assertTrue(service.isMac)
        service.isMac = false
        assertFalse(service.isMac)
    }

    fun `test a new service waits for the projects of the last session`() {
        val folder = FileUtilRt.toSystemIndependentName(Files.createTempDirectory("last").toString())
        val settings = GeneralSettings.getInstance()
        val savedReopen = settings.isReopenLastProject
        LastSession.getInstance().state.paths = mutableListOf(folder)
        LastSession.getInstance().state.names = mutableListOf("last")
        settings.isReopenLastProject = true

        try {
            val keys: List<String> = WindowTabsService().tabs(project).map { tab: WindowTab -> tab.key }

            assertTrue(folder in keys)
        } finally {
            settings.isReopenLastProject = savedReopen
        }
    }

    fun `test an opened project joins the list the next start reopens`() {
        val other = openAnotherProject("other")
        LastSession.getInstance().remember(emptyList())

        service.projectOpened(other)
        dispatchEvents()

        assertEquals(listOf(keyOf(project) to project.name, keyOf(other) to "other"), sessionProjects())
    }

    private fun sessionProjects(): List<Pair<String, String>> =
        LastSession.getInstance().projects().map { reopened: WindowTab.Reopening -> reopened.path to reopened.name }

    fun `test closing a project asks for the Welcome screen once it is gone`() {
        val other = openAnotherProject("other")

        mockStatic(WelcomeFrame::class.java).use { welcome: MockedStatic<WelcomeFrame> ->
            service.close(other)
            dispatchEvents()

            assertTrue(other.isDisposed)
            welcome.verify(welcomeShown)
        }
    }

    fun `test the IDE is not taken for exiting until it says so`() {
        assertFalse(service.exiting)
    }
}
