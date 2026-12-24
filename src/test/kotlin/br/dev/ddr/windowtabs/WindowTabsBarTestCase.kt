package br.dev.ddr.windowtabs

import com.intellij.openapi.Disposable
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.JBLabel
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.awt.Component
import java.awt.Container
import java.awt.Dialog
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.Window
import java.awt.event.MouseEvent
import java.beans.PropertyChangeEvent
import java.beans.PropertyChangeListener
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.SwingUtilities

/** Builds strips for real projects and sends them made-up mouse events, as a headless test has no mouse. */
abstract class WindowTabsBarTestCase : WindowTabsTestCase() {
    /** Where the made-up mouse is over the strip: the events a test sends do not move the real one. */
    protected var mouseOverStrip: Point? = null
    private lateinit var realMouseOver: (Container) -> Point?

    override fun setUp() {
        super.setUp()
        realMouseOver = WindowTabsService.getInstance().mouseOver
        WindowTabsService.getInstance().mouseOver = { _: Container -> mouseOverStrip }
    }

    override fun tearDown() {
        try {
            WindowTabsService.getInstance().mouseOver = realMouseOver
        } finally {
            super.tearDown()
        }
    }

    /**
     * Shows [bar] as a frame would and has the bar take itself down when [testEnd] comes, so that a test failing
     * before it removes the bar leaves nothing registered. Mutation testing keeps running tests in the same JVM after
     * such a failure, and would credit a later test that counts the bars still listening with a mutant it never
     * exercises.
     */
    protected fun show(
        bar: WindowTabsBar,
        testEnd: Disposable = testRootDisposable,
    ) {
        bar.addNotify()
        Disposer.register(testEnd) { bar.removeNotify() }
    }

    protected fun WindowTabsBar.strip(): TabStrip = ((getComponent(0) as JScrollPane).viewport.view as TabStrip)

    protected fun WindowTabsBar.tabs(): List<JPanel> {
        val components: Array<Component> = strip().components

        return components.map { component: Component -> component as JPanel }
    }

    protected fun WindowTabsBar.plusButton(): JBLabel = getComponent(1) as JBLabel

    protected fun JPanel.labels(): List<JBLabel> = components.filterIsInstance<JBLabel>()

    protected fun JPanel.title(): JBLabel = labels().first { label: JBLabel -> !label.text.isNullOrEmpty() }

    protected fun drag(
        tab: JPanel,
        startPosition: Int,
        endPosition: Int,
    ) {
        press(tab, startPosition)
        move(tab, endPosition)
        val button: Int = MouseEvent.BUTTON1
        tab.dispatchEvent(MouseEvent(tab, MouseEvent.MOUSE_RELEASED, 0, 0, endPosition, 5, 1, false, button))
    }

    protected fun press(
        tab: JPanel,
        position: Int,
    ) {
        val pressed: Int = MouseEvent.BUTTON1_DOWN_MASK
        val button: Int = MouseEvent.BUTTON1
        tab.dispatchEvent(MouseEvent(tab, MouseEvent.MOUSE_PRESSED, 0, pressed, position, 5, 1, false, button))
    }

    /** [position] is relative to where the tab is now, as the mouse moves it along. */
    protected fun move(
        tab: JPanel,
        position: Int,
    ) {
        val pressed: Int = MouseEvent.BUTTON1_DOWN_MASK
        val button: Int = MouseEvent.BUTTON1
        tab.dispatchEvent(MouseEvent(tab, MouseEvent.MOUSE_DRAGGED, 0, pressed, position, 5, 0, false, button))
    }

    /** Only the strip's own listeners: the IDE's would react to a made-up window change. */
    protected fun activeWindowListeners(): List<PropertyChangeListener> =
        KeyboardFocusManager
            .getCurrentKeyboardFocusManager()
            .getPropertyChangeListeners("activeWindow")
            .filter { listener: PropertyChangeListener ->
                listener.javaClass.name.startsWith(WindowTabsBar::class.java.name)
            }

    protected fun dialog(modal: Boolean): Dialog {
        val dialog = mock(Dialog::class.java)
        `when`(dialog.isModal).thenReturn(modal)

        return dialog
    }

    protected fun activeWindowChanged(window: Window?) {
        val focusManager: KeyboardFocusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        val change = PropertyChangeEvent(focusManager, "activeWindow", null, window)
        activeWindowListeners().forEach { listener: PropertyChangeListener -> listener.propertyChange(change) }
    }

    /** Lays the bar out by hand, as a headless test has no peer to do it; the viewport sizes the strip itself. */
    protected fun laidOut(bar: WindowTabsBar): WindowTabsBar {
        val scrollPane = bar.getComponent(0) as JScrollPane
        bar.setSize(600, 30)
        bar.doLayout()
        scrollPane.doLayout()
        scrollPane.viewport.doLayout()
        bar.strip().doLayout()

        return bar
    }

    protected fun JPanel.closeButton(): JBLabel = labels().first { label: JBLabel -> label.text.isNullOrEmpty() }

    /** Ends a press on [tab], as a click once the mouse lets go over it. */
    protected fun release(
        tab: JPanel,
        button: Int,
        horizontalPosition: Int = 1,
    ) {
        val event = MouseEvent(tab, MouseEvent.MOUSE_RELEASED, 0, 0, horizontalPosition, 1, 1, false, button)
        tab.dispatchEvent(event)
    }

    /** Presses and lets go over [target], which gets a size first: a headless test lays nothing out. */
    protected fun click(
        target: Component,
        button: Int,
    ) {
        target.setSize(20, 20)
        target.dispatchEvent(MouseEvent(target, MouseEvent.MOUSE_RELEASED, 0, 0, 1, 1, 1, false, button))
    }

    protected fun mouse(
        target: Component,
        eventId: Int,
        horizontalPosition: Int,
        verticalPosition: Int,
    ) {
        val strip: Component? = SwingUtilities.getAncestorOfClass(TabStrip::class.java, target)
        strip?.let { found: Component ->
            mouseOverStrip = SwingUtilities.convertPoint(target, horizontalPosition, verticalPosition, found)
        }
        target.dispatchEvent(MouseEvent(target, eventId, 0, 0, horizontalPosition, verticalPosition, 0, false))
        SwingUtilities.invokeLater { }
    }
}
