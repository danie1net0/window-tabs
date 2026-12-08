package br.dev.ddr.windowtabs

import com.intellij.ide.actions.RevealFileAction
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.actionSystem.Separator
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.testFramework.TestActionEvent
import org.mockito.MockedStatic
import org.mockito.Mockito.CALLS_REAL_METHODS
import org.mockito.Mockito.mockStatic
import org.mockito.invocation.InvocationOnMock
import java.awt.datatransfer.DataFlavor
import java.nio.file.Path

class TabMenuTest : WindowTabsTestCase() {
    fun `test offers closing, copying the path and showing the folder`() {
        val labels: List<String?> =
            actions(project, project).map { action: AnAction ->
                action.takeUnless { item: AnAction -> item is Separator }?.templatePresentation?.text
            }

        assertEquals(
            listOf("Close Project", "Close Other Projects", null, "Copy Path", RevealFileAction.getActionName()),
            labels,
        )
    }

    fun `test closing the project of another window's tab`() {
        val other = openAnotherProject("other")

        run(project, other, "Close Project")

        assertTrue(other.isDisposed)
        assertFalse(project.isDisposed)
    }

    fun `test closing the other projects from the window's own tab stays put`() {
        val second = openAnotherProject("second")
        val third = openAnotherProject("third")
        fakeWindowManager()

        run(project, project, "Close Other Projects")

        assertTrue(second.isDisposed)
        assertTrue(third.isDisposed)
        assertFalse(project.isDisposed)
        assertEmpty(focused)
    }

    fun `test closing the other projects from another window's tab brings that project up first`() {
        val second = openAnotherProject("second")
        val third = openAnotherProject("third")
        fakeWindowManager()

        run(second, project, "Close Other Projects")

        assertTrue(second.isDisposed)
        assertTrue(third.isDisposed)
        assertFalse(project.isDisposed)
        assertEquals(listOf(project), focused)
    }

    fun `test copying the path puts the project folder on the clipboard`() {
        run(project, project, "Copy Path")

        assertEquals(project.basePath, CopyPasteManager.getInstance().getContents<String>(DataFlavor.stringFlavor))
    }

    /** The file manager itself is mocked out, so none opens while the tests run. */
    fun `test showing the folder opens it in the file manager`() {
        val folder: Path = Path.of(project.basePath.toString())

        mockStatic(RevealFileAction::class.java, CALLS_REAL_METHODS).use { reveal: MockedStatic<RevealFileAction> ->
            reveal.`when`<Unit> { RevealFileAction.openDirectory(folder) }.then { _: InvocationOnMock -> null }

            run(project, project, RevealFileAction.getActionName())

            reveal.verify { RevealFileAction.openDirectory(folder) }
        }
    }

    private fun actions(
        current: Project,
        target: Project,
    ): List<AnAction> = (TabMenu(current, target).group() as DefaultActionGroup).childActionsOrStubs.toList()

    private fun run(
        current: Project,
        target: Project,
        label: String,
    ) {
        actions(current, target)
            .single { action: AnAction -> action.templatePresentation.text == label }
            .actionPerformed(TestActionEvent.createTestEvent())
        dispatchEvents()
    }
}
