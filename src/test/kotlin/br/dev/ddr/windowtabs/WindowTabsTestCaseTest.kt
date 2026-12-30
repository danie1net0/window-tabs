package br.dev.ddr.windowtabs

import com.intellij.openapi.wm.ex.WindowManagerEx
import java.nio.file.Path

class WindowTabsTestCaseTest : WindowTabsTestCase() {
    /** With the folder named too, the project's name does not depend on the platform reading a file. */
    fun `test another project is named after its own folder`() {
        val other = openAnotherProject("other")

        assertEquals("other", other.name)
        assertEquals("other", Path.of(other.basePath!!).fileName.toString())
    }

    /** A progress bar a project's opening queued can reach the status bar after the swap, through WindowManagerEx. */
    fun `test the fake window manager survives the platform's own cast and has no frame to show progress in`() {
        fakeWindowManager()

        assertNull(WindowManagerEx.getInstanceEx().findFrameHelper(project))
    }
}
