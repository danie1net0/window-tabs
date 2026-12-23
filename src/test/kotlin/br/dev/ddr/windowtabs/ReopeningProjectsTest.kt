package br.dev.ddr.windowtabs

import com.intellij.ide.GeneralSettings
import java.nio.file.Files

class ReopeningProjectsTest : WindowTabsTestCase() {
    private val alpha = WindowTab.Reopening("/work/alpha", "alpha")
    private val beta = WindowTab.Reopening("/work/beta", "beta")

    fun `test waits for every expected project`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha, beta))

        assertEquals(listOf(alpha, beta), reopening.remaining(emptySet()))
    }

    fun `test forgets an opened project even after it closes again`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha, beta))

        assertEquals(listOf(beta), reopening.remaining(setOf("/work/alpha")))
        assertEquals(listOf(beta), reopening.remaining(emptySet()))
    }

    fun `test expecting again replaces the old list`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha))
        reopening.expect(listOf(beta))

        assertEquals(listOf(beta), reopening.remaining(emptySet()))
    }

    fun `test the first window being from the last session keeps waiting for the rest`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha, beta))

        reopening.opened("/work/alpha")
        reopening.opened("/work/elsewhere")

        assertEquals(listOf(alpha, beta), reopening.remaining(emptySet()))
    }

    fun `test a first window its own strip already counted keeps the rest waiting`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha, beta))
        reopening.remaining(setOf("/work/alpha"))

        reopening.opened("/work/alpha")

        assertEquals(listOf(beta), reopening.remaining(emptySet()))
    }

    fun `test a first window from outside the last session stops the wait`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha, beta))

        reopening.opened("/work/elsewhere")

        assertEmpty(reopening.remaining(emptySet()))
    }

    fun `test finishing drops everything still waiting`() {
        val reopening = ReopeningProjects()
        reopening.expect(listOf(alpha, beta))

        reopening.finish()

        assertEmpty(reopening.remaining(emptySet()))
    }

    fun `test the last session's projects are expected in their order, skipping the ones whose folder is gone`() {
        val first = Files.createTempDirectory("first").toString()
        val second = Files.createTempDirectory("second").toString()
        withLastSession(second to "Second", "/work/deleted" to "deleted", first to "First") {
            val projects = ReopeningProjects.fromLastSession()

            assertEquals(listOf(second, first), projects.map { project: WindowTab.Reopening -> project.path })
            assertEquals(listOf("Second", "First"), projects.map { project: WindowTab.Reopening -> project.name })
        }
    }

    fun `test nothing to wait for when the IDE does not reopen projects`() {
        val first = Files.createTempDirectory("first").toString()
        withLastSession(first to "First", reopen = false) {
            assertEmpty(ReopeningProjects.fromLastSession())
        }
    }

    fun `test network, WSL and unparsable paths count as present`() {
        assertTrue(ReopeningProjects.mayExist("//wsl.localhost/Ubuntu/home/user/project"))
        assertTrue(ReopeningProjects.mayExist("\\\\server\\share\\project"))
        assertTrue(ReopeningProjects.mayExist("/work/\u0000broken"))
        assertFalse(ReopeningProjects.mayExist("/work/deleted"))
    }

    /** Swaps the plugin's record of the last session and the reopen setting for the length of [block]. */
    private fun withLastSession(
        vararg projects: Pair<String, String>,
        reopen: Boolean = true,
        block: () -> Unit,
    ) {
        val session: LastSession = LastSession.getInstance()
        val saved: LastSession.Projects = session.state
        val swapped = LastSession.Projects()
        swapped.paths = projects.map { (path: String, _) -> path }.toMutableList()
        swapped.names = projects.map { (_, name: String) -> name }.toMutableList()
        session.loadState(swapped)
        try {
            withReopenSetting(reopen, block)
        } finally {
            session.loadState(saved)
        }
    }

    private fun withReopenSetting(
        reopen: Boolean,
        block: () -> Unit,
    ) {
        val settings = GeneralSettings.getInstance()
        val savedReopen = settings.isReopenLastProject
        settings.isReopenLastProject = reopen
        try {
            block()
        } finally {
            settings.isReopenLastProject = savedReopen
        }
    }
}
