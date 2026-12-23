package br.dev.ddr.windowtabs

import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.project.ProjectManagerListener

public class WindowTabsCloseListener : ProjectManagerListener {
    override fun projectClosing(project: Project) {
        WindowTabsService.getInstance().projectClosing(project)
    }

    /**
     * Forgets the project's badge too, so reopening it after changing its icon shows the new one. The project comes
     * off the list the next start reopens even if it is still listed as open while its closing is announced.
     */
    override fun projectClosed(project: Project) {
        val listed: List<Project> = ProjectManager.getInstance().openProjects.toList()
        val stillOpen: List<Project> = listed.filterNot { open: Project -> open == project }
        ProjectBadge.forget(WindowTab.Open(project).key)
        LastSession.getInstance().remember(stillOpen)
        WindowTabsService.getInstance().notifyChanged()
    }
}
