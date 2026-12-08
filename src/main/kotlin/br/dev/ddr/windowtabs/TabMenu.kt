package br.dev.ddr.windowtabs

import com.intellij.ide.actions.RevealFileAction
import com.intellij.openapi.actionSystem.ActionGroup
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.DefaultActionGroup
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import java.awt.datatransfer.StringSelection
import java.nio.file.Path

/** What a right click on [target]'s tab offers in [current]'s window. */
public class TabMenu(
    private val current: Project,
    private val target: Project,
) {
    private val service: WindowTabsService get() = WindowTabsService.getInstance()

    /** The project's folder, as the tab's tooltip shows it. */
    private val folder: String get() = target.basePath.toString()

    public fun group(): ActionGroup {
        val group = DefaultActionGroup()
        group.add(DumbAwareAction.create("Close Project") { _: AnActionEvent -> service.close(target) })
        group.add(DumbAwareAction.create("Close Other Projects") { _: AnActionEvent -> closeOthers() })
        group.addSeparator()
        group.add(DumbAwareAction.create("Copy Path") { _: AnActionEvent -> copyPath() })
        group.add(
            DumbAwareAction.create(RevealFileAction.getActionName()) { _: AnActionEvent ->
                RevealFileAction.openDirectory(Path.of(folder))
            },
        )

        return group
    }

    /**
     * The tab's project comes to the front first when it is another window's, so it is the one left on screen; the
     * window the menu opened in may be among those closing.
     */
    private fun closeOthers() {
        if (target != current) {
            service.switchTo(current, target)
        }

        ProjectManager
            .getInstance()
            .openProjects
            .filter { project: Project -> project != target }
            .forEach { project: Project -> service.close(project) }
    }

    private fun copyPath() {
        CopyPasteManager.getInstance().setContents(StringSelection(folder))
    }
}
