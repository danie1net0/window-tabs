package br.dev.ddr.windowtabs

import com.intellij.openapi.wm.ex.WindowManagerEx

class WindowTabsTestCaseTest : WindowTabsTestCase() {
    /** A progress bar a project's opening queued can reach the status bar after the swap, through WindowManagerEx. */
    fun `test the fake window manager survives the platform's own cast and has no frame to show progress in`() {
        fakeWindowManager()

        assertNull(WindowManagerEx.getInstanceEx().findFrameHelper(project))
    }
}
