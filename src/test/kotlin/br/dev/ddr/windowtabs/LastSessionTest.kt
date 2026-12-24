package br.dev.ddr.windowtabs

import com.intellij.util.xmlb.XmlSerializer
import org.jdom.Element

class LastSessionTest : WindowTabsTestCase() {
    fun `test nothing is remembered before any project opened`() {
        assertEmpty(LastSession().projects())
    }

    fun `test the open projects are remembered by path and name, in their order`() {
        val other = openAnotherProject("other")
        val session = LastSession()

        session.remember(listOf(other, project))

        assertEquals(listOf(keyOf(other) to "other", keyOf(project) to project.name), pathsAndNames(session))
    }

    fun `test remembering again replaces what was there`() {
        val session = LastSession()
        session.remember(listOf(project))

        session.remember(emptyList())

        assertEmpty(session.projects())
    }

    fun `test a frozen record keeps what it had`() {
        val session = LastSession()
        session.remember(listOf(project))
        session.frozen = true

        session.remember(emptyList())

        assertEquals(listOf(keyOf(project) to project.name), pathsAndNames(session))
    }

    fun `test a record follows the open projects until it is frozen`() {
        assertFalse(LastSession().frozen)
    }

    fun `test the record comes back from what was saved of it`() {
        val session = LastSession()
        session.remember(listOf(project))
        val saved: Element = XmlSerializer.serialize(session.state)

        val loaded = LastSession()
        loaded.loadState(XmlSerializer.deserialize(saved, LastSession.Projects::class.java))

        assertEquals(listOf(keyOf(project) to project.name), pathsAndNames(loaded))
    }

    fun `test a path saved without its name is left out`() {
        val session = LastSession()
        session.state.paths = mutableListOf("/work/alpha", "/work/beta")
        session.state.names = mutableListOf("alpha")

        assertEquals(listOf("/work/alpha" to "alpha"), pathsAndNames(session))
    }

    fun `test the record is one application-wide instance`() {
        assertSame(LastSession.getInstance(), LastSession.getInstance())
    }

    private fun pathsAndNames(session: LastSession): List<Pair<String, String>> =
        session.projects().map { project: WindowTab.Reopening -> project.path to project.name }
}
