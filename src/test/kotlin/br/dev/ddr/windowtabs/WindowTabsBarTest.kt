package br.dev.ddr.windowtabs

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.ui.AnimatedIcon
import com.intellij.ui.PopupHandler
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import java.awt.Frame
import java.awt.Point
import java.awt.event.MouseEvent
import java.awt.event.MouseListener
import java.awt.event.MouseWheelEvent
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.ToolTipManager

class WindowTabsBarTest : WindowTabsBarTestCase() {
    fun `test hidden while only one project is open`() {
        val bar = WindowTabsBar(project)

        assertFalse(bar.isVisible)
        assertEquals(1, bar.tabs().size)
    }

    fun `test one tab per project with the frame's own project selected`() {
        val other = openAnotherProject("other")
        val bar = WindowTabsBar(project)

        assertTrue(bar.isVisible)
        assertEquals(listOf(project.name, "other"), bar.tabs().map { tab: JPanel -> tab.title().text })
        assertEquals(project.basePath, bar.tabs()[0].toolTipText)
        assertEquals(other.basePath, bar.tabs()[1].toolTipText)
        assertEquals(1, WindowTabsBar(other).strip().selectedIndex)
        assertEquals(UIUtil.getLabelForeground(), bar.tabs()[0].title().foreground)
        assertEquals(UIUtil.getContextHelpForeground(), bar.tabs()[1].title().foreground)
    }

    fun `test a project still reopening shows as a dimmed tab with a spinner`() {
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))

        val bar = WindowTabsBar(project)
        val placeholder = bar.tabs()[1]

        assertTrue(bar.isVisible)
        assertEquals("later", placeholder.title().text)
        assertEquals("Reopening /work/later", placeholder.toolTipText)
        assertEquals(
            UIUtil.getLabelDisabledForeground(),
            placeholder.title().foreground,
        )
        assertSame(
            AnimatedIcon.Default.INSTANCE,
            placeholder.components
                .filterIsInstance<JBLabel>()
                .first { label: JBLabel -> label.text.isNullOrEmpty() }
                .icon,
        )
    }

    fun `test refreshes when told the tabs changed while shown`() {
        val bar = WindowTabsBar(project)
        show(bar)
        openAnotherProject("other")

        WindowTabsService.getInstance().notifyChanged()
        dispatchEvents()

        assertEquals(2, bar.tabs().size)
    }

    /**
     * The bar sits in a panel, as a component without a parent asks nobody to lay it out again, and it is visible
     * before the refresh and after it, so that becoming visible is not what asks.
     */
    fun `test a refresh lays the bar out again and repaints it`() {
        openAnotherProject("other")
        val bar = WindowTabsBar(project)
        JPanel().add(bar)
        show(bar)

        val recorder =
            RepaintRecorder.recording {
                WindowTabsService.getInstance().notifyChanged()
                dispatchEvents()
            }

        assertTrue(bar in recorder.revalidated)
        assertTrue(bar in recorder.repainted)
    }

    fun `test becomes displayable when shown, like any panel`() {
        val bar = WindowTabsBar(project)

        show(bar)

        assertTrue(bar.isDisplayable)
    }

    fun `test stops being displayable once removed, like any panel`() {
        val bar = WindowTabsBar(project)
        show(bar)

        bar.removeNotify()

        assertFalse(bar.isDisplayable)
    }

    /** Nothing tells a bar of the tabs that change while it is not shown. */
    fun `test catches up, once shown, on a project opened meanwhile`() {
        val bar = WindowTabsBar(project)
        openAnotherProject("other")

        show(bar)

        assertEquals(2, bar.tabs().size)
    }

    fun `test stops listening once removed`() {
        val bar = WindowTabsBar(project)
        show(bar)
        bar.removeNotify()
        openAnotherProject("other")

        WindowTabsService.getInstance().notifyChanged()
        dispatchEvents()

        assertEquals(1, bar.tabs().size)
    }

    fun `test a disposed project builds no tabs`() {
        val disposed = closedProject()

        val bar = WindowTabsBar(disposed)

        assertEmpty(bar.tabs())
    }

    fun `test clicking another tab switches to its project`() {
        val other = openAnotherProject("other")
        val windowManager = fakeWindowManager()
        val source = fakeFrame()
        val destination = fakeFrame()
        `when`(windowManager.getFrame(project)).thenReturn(source)
        `when`(windowManager.getFrame(other)).thenReturn(destination)
        val bar = laidOut(WindowTabsBar(project))

        release(bar.tabs()[1], MouseEvent.BUTTON1)

        verify(destination, times(2)).extendedState = Frame.NORMAL
        dispatchEvents()
        assertEquals(listOf(other), focused)
    }

    fun `test clicking the selected tab or with the right button does nothing`() {
        val other = openAnotherProject("other")
        val windowManager = fakeWindowManager()
        val bar = laidOut(WindowTabsBar(project))

        release(bar.tabs()[0], MouseEvent.BUTTON1)
        release(bar.tabs()[1], MouseEvent.BUTTON3)
        release(bar.tabs()[1], MouseEvent.BUTTON1, -5)
        release(bar.tabs()[1], MouseEvent.BUTTON2, -5)
        dispatchEvents()

        verifyNoInteractions(windowManager)
        assertFalse(other.isDisposed)
    }

    fun `test open tabs have a menu and placeholders do not`() {
        openAnotherProject("other")
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))
        val bar = WindowTabsBar(project)

        val menus: List<Int> =
            bar.tabs().map { tab: JPanel -> tab.mouseListeners.filterIsInstance<PopupHandler>().size }

        assertEquals(listOf(1, 1, 0), menus)
    }

    fun `test middle click closes the tab's project`() {
        val other = openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))

        release(bar.tabs()[1], MouseEvent.BUTTON2)
        dispatchEvents()

        assertTrue(other.isDisposed)
    }

    fun `test right-clicking the close button keeps the project open`() {
        val other = openAnotherProject("other")
        val bar = WindowTabsBar(project)

        click(bar.tabs()[1].closeButton(), MouseEvent.BUTTON3)
        dispatchEvents()

        assertFalse(other.isDisposed)
    }

    fun `test a press after a drag whose release never came calls the drag off`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        press(first, 10)
        move(first, first.width / 2)

        press(bar.tabs()[1], 10)

        assertNull(bar.strip().draggedTab)
        assertNotSame(first, bar.tabs()[0])
        assertEquals(listOf(project, second), openProjects())
    }

    fun `test a modal dialog going active calls a drag off`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        press(first, 10)
        move(first, first.width / 2)
        show(bar)

        activeWindowChanged(dialog(modal = true))

        assertNull(bar.strip().draggedTab)
        assertNotSame(first, bar.tabs()[0])
        assertEquals(listOf(project, second), openProjects())
        bar.removeNotify()
        assertEmpty(activeWindowListeners())
    }

    fun `test a frame or modeless dialog going active leaves a drag on`() {
        openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        press(first, 10)
        move(first, first.width / 2)
        show(bar)

        activeWindowChanged(null)
        activeWindowChanged(fakeFrame())
        activeWindowChanged(dialog(modal = false))

        assertSame(first, bar.strip().draggedTab)
    }

    fun `test a modal dialog going active leaves the strip alone without a drag`() {
        openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        show(bar)
        val first = bar.tabs()[0]

        activeWindowChanged(dialog(modal = true))

        assertSame(first, bar.tabs()[0])
    }

    fun `test letting go over a tab the strip has since replaced does nothing`() {
        val other = openAnotherProject("other")
        val windowManager = fakeWindowManager()
        val bar = laidOut(WindowTabsBar(project))
        val stale = bar.tabs()[1]
        press(bar.tabs()[0], 10)
        move(bar.tabs()[0], bar.tabs()[0].width / 2)
        press(stale, 10)

        release(stale, MouseEvent.BUTTON1)
        dispatchEvents()

        verifyNoInteractions(windowManager)
        assertFalse(other.isDisposed)
    }

    fun `test letting go of another button mid-drag neither drops nor clicks`() {
        val second = openAnotherProject("second")
        val windowManager = fakeWindowManager()
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        press(first, 10)
        move(first, first.width / 2)
        val right: Int = MouseEvent.BUTTON3
        val held: Int = MouseEvent.BUTTON1_DOWN_MASK
        val chordPress = MouseEvent(first, MouseEvent.MOUSE_PRESSED, 0, held, 20, 5, 1, false, right)

        first.dispatchEvent(chordPress)
        release(first, MouseEvent.BUTTON3, first.width / 2)
        release(bar.tabs()[1], MouseEvent.BUTTON1)

        assertSame(first, bar.strip().draggedTab)
        verifyNoInteractions(windowManager)
        assertEquals(listOf(project, second), openProjects())
    }

    fun `test pressing another button mid-drag keeps the tab following the mouse`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        val width: Int = first.width
        press(first, 10)
        move(first, width / 2)
        val held: Int = MouseEvent.BUTTON1_DOWN_MASK or MouseEvent.BUTTON3_DOWN_MASK
        val chordPress = MouseEvent(first, MouseEvent.MOUSE_PRESSED, 0, held, 20, 5, 1, false, MouseEvent.BUTTON3)

        first.dispatchEvent(chordPress)
        move(first, width + 10)
        release(first, MouseEvent.BUTTON1, width + 10)

        assertEquals(listOf(second, project), openProjects())
    }

    fun `test dropping a tab between two others lands it in front of the next one`() {
        val second = openAnotherProject("second")
        val third = openAnotherProject("third")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        val width: Int = first.width

        press(first, 10)
        move(first, width + 10)
        release(first, MouseEvent.BUTTON1, width + 10)

        assertEquals(listOf(second, project, third), openProjects())
    }

    fun `test a press with another button forgets an earlier left press`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        press(first, 10)
        val right: Int = MouseEvent.BUTTON3
        val held: Int = MouseEvent.BUTTON3_DOWN_MASK

        first.dispatchEvent(MouseEvent(first, MouseEvent.MOUSE_PRESSED, 0, held, 10, 5, 1, false, right))
        first.dispatchEvent(MouseEvent(first, MouseEvent.MOUSE_DRAGGED, 0, held, first.width, 5, 0, false, right))

        assertNull(bar.strip().draggedTab)
        assertEquals(listOf(project, second), openProjects())
    }

    fun `test dragging with another button reorders nothing`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        val pressed: Int = MouseEvent.BUTTON3_DOWN_MASK
        val button: Int = MouseEvent.BUTTON3

        first.dispatchEvent(MouseEvent(first, MouseEvent.MOUSE_PRESSED, 0, pressed, 10, 5, 1, false, button))
        val far: Int = first.width + 10
        first.dispatchEvent(MouseEvent(first, MouseEvent.MOUSE_DRAGGED, 0, pressed, far, 5, 0, false, button))

        assertNull(bar.strip().draggedTab)
        assertEquals(listOf(project, second), openProjects())
    }

    fun `test the strip waits for the drop before it refreshes`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        press(first, 10)
        move(first, first.width / 2)
        val button: Int = MouseEvent.BUTTON1
        val release = MouseEvent(first, MouseEvent.MOUSE_RELEASED, 0, 0, first.width / 2, 5, 1, false, button)
        show(bar)

        WindowTabsService.getInstance().notifyChanged()
        dispatchEvents()
        assertSame(first, bar.tabs()[0])

        first.mouseListeners
            .filterNot { listener: MouseListener -> listener is ToolTipManager }
            .forEach { listener: MouseListener -> listener.mouseReleased(release) }
        dispatchEvents()

        assertNotSame(first, bar.tabs()[0])
        assertEquals(listOf(project, second), openProjects())
    }

    fun `test close button shows on hover and closes the project`() {
        val other = openAnotherProject("other")
        val bar = WindowTabsBar(project)
        val tab = bar.tabs()[1]
        tab.setSize(200, 30)
        val close = tab.closeButton()

        val balance = tab.getComponent(2)

        mouse(tab, MouseEvent.MOUSE_ENTERED, 10, 10)
        assertTrue(close.isVisible)
        assertTrue(balance.isVisible)
        assertEquals(close.preferredSize, balance.preferredSize)
        mouse(close, MouseEvent.MOUSE_ENTERED, 1, 1)
        assertSame(AllIcons.Actions.CloseHovered, close.icon)
        mouse(close, MouseEvent.MOUSE_EXITED, 1, 1)
        assertSame(AllIcons.Actions.Close, close.icon)
        mouse(tab, MouseEvent.MOUSE_EXITED, -5, -5)
        assertFalse(close.isVisible)
        assertFalse(balance.isVisible)

        click(close, MouseEvent.BUTTON1)
        dispatchEvents()

        assertTrue(other.isDisposed)
    }

    fun `test a tab rebuilt under a still mouse shows hover`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        mouse(bar.tabs()[1], MouseEvent.MOUSE_MOVED, 10, 10)
        val before = bar.tabs()[1]
        assertTrue(before.closeButton().isVisible)
        show(bar)

        WindowTabsService.getInstance().notifyChanged()
        dispatchEvents()
        bar.strip().doLayout()

        assertNotSame(before, bar.tabs()[1])
        assertTrue(bar.tabs()[1].closeButton().isVisible)
        assertFalse(bar.tabs()[0].closeButton().isVisible)
    }

    fun `test the tab sliding under the mouse after a close shows hover`() {
        val second = openAnotherProject("second")
        openAnotherProject("third")
        val bar = laidOut(WindowTabsBar(project))
        mouse(bar.tabs()[1], MouseEvent.MOUSE_MOVED, bar.tabs()[1].width * 3 / 4, 10)
        show(bar)

        WindowTabsService.getInstance().close(second)
        dispatchEvents()
        bar.strip().doLayout()

        assertEquals(2, bar.tabs().size)
        assertTrue(bar.tabs()[1].closeButton().isVisible)
    }

    fun `test the event shows where the mouse is when the mouse cannot say`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        val second = bar.tabs()[1]

        second.dispatchEvent(MouseEvent(second, MouseEvent.MOUSE_MOVED, 0, 0, 10, 10, 0, false))

        assertTrue(second.closeButton().isVisible)
        assertFalse(bar.tabs()[0].closeButton().isVisible)
    }

    fun `test leaving one tab for the next moves the hover along`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        mouse(first, MouseEvent.MOUSE_MOVED, 10, 10)

        mouse(first, MouseEvent.MOUSE_EXITED, first.width + 5, 10)

        assertFalse(first.closeButton().isVisible)
        assertTrue(bar.tabs()[1].closeButton().isVisible)
    }

    fun `test leaving the close button straight out of the strip hides it`() {
        openAnotherProject("other")
        val bar: WindowTabsBar = laidOut(WindowTabsBar(project))
        val second: JPanel = bar.tabs()[1]
        mouse(second, MouseEvent.MOUSE_MOVED, 10, 10)
        val close: JBLabel = second.closeButton()

        mouse(close, MouseEvent.MOUSE_EXITED, 1, -second.height)

        assertFalse(close.isVisible)
        assertFalse(bar.tabs()[0].closeButton().isVisible)
    }

    fun `test a dragged tab keeps its look while the strip lays out`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        mouse(first, MouseEvent.MOUSE_MOVED, 10, 10)
        press(first, 10)
        move(first, first.width + 10)

        bar.strip().doLayout()

        assertTrue(first.closeButton().isVisible)
        assertFalse(bar.tabs()[1].closeButton().isVisible)
    }

    fun `test plus button runs the open project action`() {
        val calls = mutableListOf<AnActionEvent>()
        val recorder =
            object : AnAction() {
                override fun actionPerformed(event: AnActionEvent) {
                    calls.add(event)
                }
            }
        val actionManager = ActionManager.getInstance()
        val original = actionManager.getAction(WindowTabsBar.OPEN_PROJECT_ACTION)
        actionManager.replaceAction(WindowTabsBar.OPEN_PROJECT_ACTION, recorder)
        try {
            click(WindowTabsBar(project).plusButton(), MouseEvent.BUTTON1)
            dispatchEvents()
        } finally {
            actionManager.replaceAction(WindowTabsBar.OPEN_PROJECT_ACTION, original)
        }

        assertEquals(1, calls.size)
    }

    fun `test plus button does nothing when the open project action is missing`() {
        val actionManager = ActionManager.getInstance()
        val original = actionManager.getAction(WindowTabsBar.OPEN_PROJECT_ACTION)
        actionManager.unregisterAction(WindowTabsBar.OPEN_PROJECT_ACTION)
        try {
            click(WindowTabsBar(project).plusButton(), MouseEvent.BUTTON1)
            dispatchEvents()
        } finally {
            actionManager.registerAction(WindowTabsBar.OPEN_PROJECT_ACTION, original)
        }
    }

    fun `test hidden on macOS unless the settings ask for it`() {
        openAnotherProject("other")
        WindowTabsService.getInstance().isMac = true

        assertFalse(WindowTabsBar(project).isVisible)

        WindowTabsSettings.getInstance().state.showOnMac = true
        assertTrue(WindowTabsBar(project).isVisible)
    }

    fun `test shows a single project when the settings ask for it`() {
        WindowTabsSettings.getInstance().state.showWithSingleProject = true

        assertTrue(WindowTabsBar(project).isVisible)
    }

    fun `test dragging a tab drops it where the mouse lets go`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]

        press(first, 10)
        move(first, first.width / 2)
        bar.strip().doLayout()
        assertEquals(first.width / 2 - 10, first.x)
        assertSame(first, bar.strip().draggedTab)

        move(first, 12)
        bar.strip().doLayout()
        assertEquals(first.width / 2 - 8, first.x)

        move(first, first.width + 10)
        release(first, MouseEvent.BUTTON1, first.width + 10)

        assertEquals(listOf(second, project), openProjects())
        assertSame(first, bar.strip().getComponent(1))
        assertNull(bar.strip().draggedTab)
    }

    fun `test a press that barely moves stays a click`() {
        val second = openAnotherProject("second")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]

        drag(first, 10, 12)
        first.dispatchEvent(MouseEvent(first, MouseEvent.MOUSE_DRAGGED, 0, 0, 40, 5, 0, false))

        assertEquals(listOf(project, second), openProjects())
    }

    fun `test the wheel scrolls a crowded strip`() {
        repeat(8) { number: Int -> openAnotherProject("project$number") }
        val bar = laidOut(WindowTabsBar(project))
        val scrollPane = bar.getComponent(0) as JScrollPane

        val fourth = bar.tabs()[3]
        mouseOverStrip = Point(fourth.x + 10, 10)
        assertFalse(fourth.closeButton().isVisible)

        val unit = MouseWheelEvent.WHEEL_UNIT_SCROLL
        scrollPane.dispatchEvent(
            MouseWheelEvent(scrollPane, MouseWheelEvent.MOUSE_WHEEL, 0, 0, 5, 5, 0, false, unit, 1, 1),
        )
        assertTrue(scrollPane.viewport.viewPosition.x > 0)
        assertTrue(fourth.closeButton().isVisible)
    }

    fun `test a drag starts once the mouse moves the threshold away from the press`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        val first = bar.tabs()[0]
        val threshold: Int = JBUI.scale(8)

        press(first, 50)
        move(first, 50 + threshold - 1)
        assertNull(bar.strip().draggedTab)

        move(first, 50 + threshold)
        assertSame(first, bar.strip().draggedTab)
    }

    fun `test letting go of a dragged tab over itself does not also click it`() {
        val other = openAnotherProject("other")
        fakeWindowManager().withFrames(project, other)
        val bar = laidOut(WindowTabsBar(project))
        val second = bar.tabs()[1]

        press(second, 50)
        move(second, 20)
        release(second, MouseEvent.BUTTON1, 20)
        dispatchEvents()

        assertNull(bar.strip().draggedTab)
        assertEmpty(focused)
    }

    fun `test the mouse leaving a tab lays it out again and repaints it`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        val second = bar.tabs()[1]
        mouse(second, MouseEvent.MOUSE_MOVED, 10, 10)

        val recorder = RepaintRecorder.recording { mouse(second, MouseEvent.MOUSE_EXITED, second.width + 50, 10) }

        assertFalse(second.closeButton().isVisible)
        assertTrue(second in recorder.revalidated)
        assertTrue(second in recorder.repainted)
    }
}
