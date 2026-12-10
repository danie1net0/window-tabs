package br.dev.ddr.windowtabs

import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManagerListener

public class WindowTabsCloseListener : ProjectManagerListener {
    override fun projectClosing(project: Project) {
        WindowTabsService.getInstance().projectClosing(project)
    }

    /** Forgets the project's badge too, so reopening it after changing its icon shows the new one. */
    override fun projectClosed(project: Project) {
        ProjectBadge.forget(WindowTab.Open(project).key)
        WindowTabsService.getInstance().notifyChanged()
    }
}
