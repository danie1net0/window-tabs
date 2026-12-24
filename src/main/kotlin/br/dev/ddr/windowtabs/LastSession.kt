package br.dev.ddr.windowtabs

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import com.intellij.openapi.components.service
import com.intellij.openapi.project.Project

/**
 * The projects that were open as the IDE last went out, which it reopens at the next start. The IDE's own record of
 * them is internal API, so the plugin keeps one of its own. It stays off settings sync: the paths mean nothing on
 * another machine.
 */
@Service(Service.Level.APP)
@State(name = "WindowTabsLastSession", storages = [Storage(StoragePathMacros.NON_ROAMABLE_FILE)])
public class LastSession : SimplePersistentStateComponent<LastSession.Projects>(Projects()) {
    public class Projects : BaseState() {
        /** Where each project is kept, as the key of its tab. */
        public var paths: MutableList<String> by list<String>()

        /** The name each of [paths] went by, in the same order. */
        public var names: MutableList<String> by list<String>()
    }

    /** Set as the IDE exits: it closes every project on its way out, and those are the very ones it reopens. */
    internal var frozen: Boolean = false

    /** Keeps the record in step with the [open] projects, until it is [frozen]. */
    public fun remember(open: List<Project>) {
        if (frozen) {
            return
        }

        val tabs: List<WindowTab.Open> = open.map { project: Project -> WindowTab.Open(project) }
        state.paths = tabs.map { tab: WindowTab.Open -> tab.key }.toMutableList()
        state.names = tabs.map { tab: WindowTab.Open -> tab.project.name }.toMutableList()
    }

    /** A path saved without its name, as in a file cut short, is left out. */
    public fun projects(): List<WindowTab.Reopening> =
        state.paths.zip(state.names).map { (path: String, name: String) -> WindowTab.Reopening(path, name) }

    public companion object {
        public fun getInstance(): LastSession = service()
    }
}
