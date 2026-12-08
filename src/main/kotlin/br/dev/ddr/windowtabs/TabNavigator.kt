package br.dev.ddr.windowtabs

import com.intellij.openapi.project.Project

public object TabNavigator {
    private val service: WindowTabsService get() = WindowTabsService.getInstance()

    public fun selectTab(
        current: Project,
        index: Int,
    ) {
        val target: WindowTab? = service.tabs(current).getOrNull(index)

        if (target !is WindowTab.Open || target.project == current) {
            return
        }

        service.switchTo(current, target.project)
    }

    public fun stepTab(
        current: Project,
        step: Int,
    ) {
        val openProjects: List<Project> = openProjects(current)

        if (openProjects.size < 2) {
            return
        }

        val index: Int = openProjects.indexOf(current)
        val target: Project = openProjects[Math.floorMod(index + step, openProjects.size)]
        service.switchTo(current, target)
    }

    /** The tab after [current], or the one before it for the last tab; none when [current] is the only open project. */
    public fun neighbourOf(current: Project): Project? {
        val openProjects: List<Project> = openProjects(current)
        val index: Int = openProjects.indexOf(current)

        return openProjects.getOrNull(index + 1) ?: openProjects.getOrNull(index - 1)
    }

    private fun openProjects(current: Project): List<Project> =
        service.tabs(current).filterIsInstance<WindowTab.Open>().map { tab: WindowTab.Open -> tab.project }
}
