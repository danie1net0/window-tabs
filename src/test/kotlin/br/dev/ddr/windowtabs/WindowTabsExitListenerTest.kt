package br.dev.ddr.windowtabs

import com.intellij.ide.AppLifecycleListener
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.net.URL
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory

class WindowTabsExitListenerTest : WindowTabsTestCase() {
    fun `test the IDE closing is passed on to the service and freezes the last session`() {
        val service: WindowTabsService = WindowTabsService.getInstance()
        val session: LastSession = LastSession.getInstance()

        try {
            WindowTabsExitListener().appWillBeClosed(false)

            assertTrue(service.exiting)
            assertTrue(session.frozen)
        } finally {
            service.exiting = false
            session.frozen = false
        }
    }

    /** The test application never closes, so the registration is read from the plugin's own descriptor. */
    fun `test the plugin listens for the IDE closing`() {
        val topics: List<String> =
            listenersOf(pluginDescriptor())
                .filter { listener: Element -> listener.getAttribute("class") == LISTENER }
                .map { listener: Element -> listener.getAttribute("topic") }

        assertEquals(listOf(AppLifecycleListener::class.java.name), topics)
    }

    /** The descriptor is on the test classpath twice, as a resource and inside the sandbox's jar: either will do. */
    private fun pluginDescriptor(): Element =
        javaClass.classLoader
            .getResources("META-INF/plugin.xml")
            .toList()
            .map { descriptor: URL -> parsed(descriptor).documentElement }
            .first { plugin: Element -> plugin.getElementsByTagName("id").item(0)?.textContent == PLUGIN_ID }

    private fun parsed(descriptor: URL): Document {
        val builder: DocumentBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()

        return builder.parse(descriptor.toString())
    }

    private fun listenersOf(plugin: Element): List<Element> {
        val listeners: NodeList = plugin.getElementsByTagName("listener")

        return (0 until listeners.length).map { index: Int -> listeners.item(index) as Element }
    }

    companion object {
        private const val PLUGIN_ID: String = "br.dev.ddr.windowtabs"
        private val LISTENER: String = WindowTabsExitListener::class.java.name
    }
}
