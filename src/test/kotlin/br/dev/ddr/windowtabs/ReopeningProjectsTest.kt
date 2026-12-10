package br.dev.ddr.windowtabs

import com.intellij.ide.GeneralSettings
import com.intellij.ide.RecentProjectMetaInfo
import com.intellij.ide.RecentProjectsManager
import com.intellij.ide.RecentProjectsManagerBase
import com.intellij.openapi.application.ApplicationManager
import com.intellij.testFramework.LoggedErrorProcessor
import com.intellij.testFramework.replaceService
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.nio.file.Files
import java.nio.file.Path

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

    fun `test the last session's open projects, oldest first, skipping closed, hidden and missing ones`() {
        val first = Files.createTempDirectory("first").toString()
        val second = Files.createTempDirectory("second").toString()
        withLastSession(
            second to projectMetadata(opened = true, timestamp = 2, displayName = "Second"),
            first to projectMetadata(opened = true, timestamp = 1),
            "/work/closed" to projectMetadata(opened = false, timestamp = 3),
            "/work/hidden" to projectMetadata(opened = true, timestamp = 4, hidden = true),
            "/work/deleted" to projectMetadata(opened = true, timestamp = 5),
        ) {
            val projects = ReopeningProjects.fromLastSession()

            assertEquals(listOf(first, second), projects.map { project: WindowTab.Reopening -> project.path })
            assertEquals(
                listOf(Path.of(first).fileName.toString(), "Second"),
                projects.map { project: WindowTab.Reopening -> project.name },
            )
        }
    }

    fun `test nothing to wait for when the IDE does not reopen projects`() {
        val first = Files.createTempDirectory("first").toString()
        withLastSession(first to projectMetadata(opened = true, timestamp = 1), reopen = false) {
            assertEmpty(ReopeningProjects.fromLastSession())
        }
    }

    fun `test nothing to wait for when the recent projects cannot be read`() {
        val recentProjects = mock(RecentProjectsManagerBase::class.java)
        `when`(recentProjects.state).thenThrow(NoSuchMethodError("getState"))
        ApplicationManager
            .getApplication()
            .replaceService(RecentProjectsManager::class.java, recentProjects, testRootDisposable)

        val warnings = mutableListOf<String>()
        val recorder =
            object : LoggedErrorProcessor() {
                override fun processWarn(
                    category: String,
                    message: String,
                    throwable: Throwable?,
                ): Boolean {
                    warnings.add(message)

                    return false
                }
            }

        LoggedErrorProcessor.executeWith<RuntimeException>(recorder) {
            withReopenSetting(true) {
                assertEmpty(ReopeningProjects.fromLastSession())
            }
        }

        assertEquals(listOf("The last session's projects could not be read"), warnings)
    }

    fun `test network, WSL and unparsable paths count as present`() {
        assertTrue(ReopeningProjects.mayExist("//wsl.localhost/Ubuntu/home/user/project"))
        assertTrue(ReopeningProjects.mayExist("\\\\server\\share\\project"))
        assertTrue(ReopeningProjects.mayExist("/work/\u0000broken"))
        assertFalse(ReopeningProjects.mayExist("/work/deleted"))
    }

    private fun projectMetadata(
        opened: Boolean,
        timestamp: Long,
        hidden: Boolean = false,
        displayName: String? = null,
    ): RecentProjectMetaInfo {
        val projectMetadata = RecentProjectMetaInfo()
        projectMetadata.opened = opened
        projectMetadata.hidden = hidden
        projectMetadata.projectOpenTimestamp = timestamp
        projectMetadata.displayName = displayName

        return projectMetadata
    }

    /** Swaps the recent-projects state and the reopen setting for the length of [block]. */
    private fun withLastSession(
        vararg entries: Pair<String, RecentProjectMetaInfo>,
        reopen: Boolean = true,
        block: () -> Unit,
    ) {
        val additionalInfo = RecentProjectsManagerBase.getInstanceEx().state.additionalInfo
        val saved = additionalInfo.toMap()
        additionalInfo.clear()
        additionalInfo.putAll(entries)
        try {
            withReopenSetting(reopen, block)
        } finally {
            additionalInfo.clear()
            additionalInfo.putAll(saved)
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
