package br.dev.ddr.windowtabs

import com.intellij.openapi.wm.impl.IdeFrameImpl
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

    /** A window never unmaximized since it was tracked falls back on the size the IDE saved when it maximized it. */
    public fun of(frame: Frame): Dimension? = sizes[frame] ?: savedByIde(frame)

    private fun remember(frame: Frame) {
        if (frame.extendedState and Frame.MAXIMIZED_BOTH != 0) {
            return
        }

        sizes[frame] = frame.size
    }

    private companion object {
        /** The IDE's own record is internal API, so an IDE without it only loses the fallback. */
        fun savedByIde(frame: Frame): Dimension? =
            try {
                (frame as? IdeFrameImpl)?.normalBounds?.size
            } catch (ignored: LinkageError) {
                null
            }
    }
}
