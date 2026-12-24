package br.dev.ddr.windowtabs

import org.mockito.Mockito.`when`
import java.awt.Color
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
        val read: () -> Color = {
            reads++
            Color.PINK
        }
        ProjectBadge.colorFor(keyOf(project), read)

        WindowTabsCloseListener().projectClosed(project)
        ProjectBadge.colorFor(keyOf(project), read)

        assertEquals(2, reads)
    }

    fun `test a closed project is off the list the next start reopens, even while still listed as open`() {
        val other = openAnotherProject("other")
        LastSession.getInstance().remember(listOf(project, other))

        WindowTabsCloseListener().projectClosed(other)

        assertEquals(
            listOf(keyOf(project)),
            LastSession.getInstance().projects().map { reopened: WindowTab.Reopening -> reopened.path },
        )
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
