package br.dev.ddr.windowtabs

import com.intellij.icons.AllIcons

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
}
