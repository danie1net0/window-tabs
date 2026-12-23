package br.dev.ddr.windowtabs

import java.awt.Dimension
import java.awt.Frame
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.util.Collections
import java.util.WeakHashMap
import javax.swing.SwingUtilities

/**
 * The size each project window last had while not maximized. A maximized window moving to another monitor has to be
 * restored first, and by then its own size is the maximized one: without this it would come back from maximized
 * that large. Frames are held weakly, so a closed window is forgotten.
 */
public class NormalSizes {
    private val sizes: MutableMap<Frame, Dimension> = WeakHashMap()
    private val tracked: MutableSet<Frame> = Collections.newSetFromMap(WeakHashMap())

    /**
     * A resize is read once the events queued with it are handled: on X11 the window manager may report the size of
     * a maximize before its state, and reading at once would take the maximized size for the normal one.
     */
    public fun track(frame: Frame) {
        if (!tracked.add(frame)) {
            return
        }

        remember(frame)
        frame.addComponentListener(
            object : ComponentAdapter() {
                override fun componentResized(event: ComponentEvent) {
                    SwingUtilities.invokeLater { remember(frame) }
                }
            },
        )
    }

    /**
     * Null for a window maximized ever since it was tracked: the size the IDE saved when it maximized it is internal
     * API, out of a plugin's reach.
     */
    public fun of(frame: Frame): Dimension? = sizes[frame]

    private fun remember(frame: Frame) {
        if (frame.extendedState and Frame.MAXIMIZED_BOTH != 0) {
            return
        }

        sizes[frame] = frame.size
    }
}
