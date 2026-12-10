package br.dev.ddr.windowtabs

import com.intellij.icons.AllIcons
import org.mockito.Mockito.`when`
import java.awt.Frame

class WindowTabsCloseListenerTest : WindowTabsTestCase() {
    fun `test closing a project refreshes the tabs`() {
        val calls = recordTabsChanged()

        WindowTabsCloseListener().projectClosed(project)
        dispatchEvents()

        assertEquals(1, calls())
    }

    fun `test closing a project forgets its badge`() {
        var reads = 0
        val icon = {
            reads++
            AllIcons.Actions.Close
        }
        ProjectBadge.colorFor(keyOf(project), icon)

        WindowTabsCloseListener().projectClosed(project)
        ProjectBadge.colorFor(keyOf(project), icon)

        assertEquals(2, reads)
    }

    fun `test a project closing hands its neighbour the screen`() {
        val other = openAnotherProject("neighbour")
        val windowManager = fakeWindowManager()
        val closing = fakeFrame()
        val neighbour = fakeFrame(Frame.ICONIFIED)
        `when`(windowManager.getFrame(project)).thenReturn(closing)
        `when`(windowManager.getFrame(other)).thenReturn(neighbour)
        WindowTabsService.getInstance().arranger.placesFrames = false

        WindowTabsCloseListener().projectClosing(project)
        dispatchEvents()

        assertEquals(listOf(other), focused)
    }
}
