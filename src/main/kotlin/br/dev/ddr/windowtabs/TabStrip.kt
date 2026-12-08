package br.dev.ddr.windowtabs

import com.intellij.util.ui.JBUI
import java.awt.Component
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Point
import java.awt.Rectangle
import javax.swing.JPanel
import javax.swing.JViewport
import javax.swing.Scrollable
import javax.swing.SwingConstants
import kotlin.math.sign

public class TabStrip :
    JPanel(),
    Scrollable {
    private var drag: TabDrag? = null
    private val stripLayout = TabStripLayout({ JBUI.scale(MINIMUM_TAB_WIDTH) }, { drag })

    public val draggedTab: Component?
        get() = drag?.tab

    /** Scrolls to the selected tab only when the selection changes, so a refresh keeps where the user scrolled to. */
    public var selectedIndex: Int? = null
        set(value) {
            scrollPending = scrollPending || value != field
            field = value
        }

    /**
     * Scrolling moves the viewport, which lays the scroll pane out again and comes back here;
     * scrolling only once per new selection keeps that from looping.
     */
    private var scrollPending = false

    /** Runs after each layout and any scroll to the selection, once the tabs sit where the user sees them. */
    public var laidOut: () -> Unit = {}

    /** The part of a pixel the wheel moved but the strip did not, kept for the next turn. */
    private var wheelLeftover: Double = 0.0

    init {
        isOpaque = false
        layout = stripLayout
    }

    override fun doLayout() {
        super.doLayout()

        val index: Int? = selectedIndex?.takeIf { selected: Int -> scrollPending && selected < componentCount }
        scrollPending = false
        index?.let { selected: Int -> scrollRectToVisible(getComponent(selected).bounds) }

        laidOut()
    }

    /**
     * Draws [tab] with its left edge at [left] while the other tabs slide aside to open its drop slot.
     * A tab the strip no longer holds, because the strip was rebuilt mid-drag, is ignored:
     * dropping it would put the stale tab back.
     */
    public fun dragTo(
        tab: Component,
        left: Int,
    ) {
        if (tab.parent !== this) {
            return
        }

        drag = TabDrag(tab, left)

        revalidate()
        repaint()
    }

    /**
     * Moves [tab] into its slot right away, so it does not jump back before the strips rebuild.
     * Nothing happens unless [tab] is the one being dragged.
     */
    public fun drop(tab: Component): Int? {
        val current: TabDrag = drag?.takeIf { dragged: TabDrag -> dragged.tab === tab } ?: return null
        val index: Int = stripLayout.dropIndex(this, current)
        drag = null

        // Adding a child the strip already holds takes it out of its old slot first.
        add(current.tab, index)
        revalidate()
        repaint()

        return index
    }

    override fun removeAll() {
        drag = null

        super.removeAll()
    }

    /** Paints the dragged tab again on top: Swing paints children in reverse order, so a neighbour would cover it. */
    override fun paintChildren(graphics: Graphics) {
        super.paintChildren(graphics)

        val tab: Component = draggedTab ?: return
        Painting.inBounds(graphics, tab.bounds) { tabGraphics: Graphics -> tab.paint(tabGraphics) }
    }

    override fun getPreferredScrollableViewportSize(): Dimension = preferredSize

    override fun getScrollableUnitIncrement(
        visibleRect: Rectangle,
        orientation: Int,
        direction: Int,
    ): Int = JBUI.scale(MINIMUM_TAB_WIDTH) / 2

    override fun getScrollableBlockIncrement(
        visibleRect: Rectangle,
        orientation: Int,
        direction: Int,
    ): Int = visibleRect.width

    override fun getScrollableTracksViewportWidth(): Boolean {
        val viewport: JViewport? = parent as? JViewport

        if (viewport == null) {
            return true
        }

        return viewport.width >= preferredSize.width
    }

    override fun getScrollableTracksViewportHeight(): Boolean = true

    /** A trackpad turns the wheel by fractions of a notch, so the strip follows it pixel by pixel. */
    public fun scrollBy(wheelRotation: Double) {
        val viewport: JViewport? = parent as? JViewport

        if (viewport == null) {
            return
        }

        val direction: Int = wheelRotation.sign.toInt()
        val step: Int = getScrollableUnitIncrement(viewport.viewRect, SwingConstants.HORIZONTAL, direction)
        val distance: Double = wheelRotation * step + wheelLeftover
        val pixels: Int = distance.toInt()
        wheelLeftover = distance - pixels
        val farthestLeft: Int = maxOf(0, width - viewport.width)
        val left: Int = (viewport.viewPosition.x + pixels).coerceIn(0, farthestLeft)
        viewport.viewPosition = Point(left, 0)
    }

    public companion object {
        /** Below this a project name is mostly an ellipsis. */
        public const val MINIMUM_TAB_WIDTH: Int = 120
    }
}
