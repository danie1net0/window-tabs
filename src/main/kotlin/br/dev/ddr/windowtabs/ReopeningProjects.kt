package br.dev.ddr.windowtabs

import com.intellij.ide.GeneralSettings
import com.intellij.ide.RecentProjectMetaInfo
import com.intellij.ide.RecentProjectsManagerBase
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.util.io.FileUtilRt
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/**
 * The IDE reopens the last session's projects one window at a time, which takes a while with several of them.
 * These are the ones still on their way, so the strip can show every tab from the first window on.
 */
public class ReopeningProjects {
    private val waiting = mutableListOf<WindowTab.Reopening>()
    private var expected: Set<String> = emptySet()
    private var anyOpened = false

    public fun expect(projects: List<WindowTab.Reopening>) {
        anyOpened = false
        expected = projects.map { project: WindowTab.Reopening -> project.key }.toSet()
        waiting.clear()
        waiting.addAll(projects)
    }

    /** Forgets, for good, the ones whose window is open now: closing that project later leaves no placeholder. */
    public fun remaining(openKeys: Set<String>): List<WindowTab.Reopening> {
        waiting.removeAll { project: WindowTab.Reopening -> project.key in openKeys }

        return waiting.toList()
    }

    /**
     * When the first window to open is not one of the last session's, the IDE was started with a project of its own
     * and is not reopening the session, so nothing more is coming. [key] is checked against the whole session, not
     * what is still waiting: the window's own strip already took it off.
     */
    public fun opened(key: String) {
        val first: Boolean = !anyOpened
        anyOpened = true

        if (!first || key in expected) {
            return
        }

        waiting.clear()
    }

    public fun finish() {
        waiting.clear()
    }

    public companion object {
        private val LOG: Logger = logger<ReopeningProjects>()

        /**
         * The internal recent-projects state is the only record of the last session; should a future IDE take it away,
         * the strip goes without placeholders rather than failing to start.
         */
        public fun fromLastSession(): List<WindowTab.Reopening> =
            try {
                lastOpenedProjects(GeneralSettings.getInstance().isReopenLastProject)
            } catch (error: LinkageError) {
                LOG.warn("The last session's projects could not be read", error)
                emptyList()
            }

        /** Nothing to wait for when the IDE does not reopen the last session's projects ([reopens] off). */
        private fun lastOpenedProjects(reopens: Boolean): List<WindowTab.Reopening> {
            val recentProjects: RecentProjectsManagerBase = RecentProjectsManagerBase.getInstanceEx()

            return recentProjects.state.additionalInfo.entries
                .takeIf { _: Set<Map.Entry<String, RecentProjectMetaInfo>> -> reopens }
                .orEmpty()
                .filter { (path: String, metadata: RecentProjectMetaInfo) ->
                    metadata.opened && !metadata.hidden && mayExist(path)
                }.sortedBy { (_, metadata: RecentProjectMetaInfo) -> metadata.projectOpenTimestamp }
                .map { (path: String, metadata: RecentProjectMetaInfo) ->
                    WindowTab.Reopening(path, metadata.displayName ?: recentProjects.getProjectName(path))
                }
        }

        /**
         * A project whose folder is gone is skipped: the IDE will not reopen it, and its placeholder would linger
         * until the reopen is called over. This runs as the first window opens, so a network or WSL path, which could
         * stall that window while it answers, counts as present, as does a path this OS cannot even parse.
         */
        internal fun mayExist(path: String): Boolean {
            if (FileUtilRt.toSystemIndependentName(path).startsWith(NETWORK_PREFIX)) {
                return true
            }

            return try {
                Files.exists(Path.of(path))
            } catch (ignored: InvalidPathException) {
                true
            }
        }

        private const val NETWORK_PREFIX: String = "//"
    }
}
