package br.dev.ddr.windowtabs

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer

class WindowTabsBarTestCaseTest : WindowTabsBarTestCase() {
    fun `test a shown bar is displayable and listens for the active window`() {
        val bar = WindowTabsBar(project)

        show(bar)

        assertTrue(bar.isDisplayable)
        assertSize(1, activeWindowListeners())
    }

    fun `test a shown bar takes itself down when the test ends`() {
        val bar = WindowTabsBar(project)
        val testEnd: Disposable = Disposer.newDisposable()
        show(bar, testEnd)

        Disposer.dispose(testEnd)

        assertFalse(bar.isDisplayable)
        assertEmpty(activeWindowListeners())
    }
}
