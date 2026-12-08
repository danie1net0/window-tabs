package br.dev.ddr.windowtabs

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.WindowManager
import com.intellij.util.concurrency.AppExecutorUtil
import java.awt.Dimension
import java.awt.Frame
import java.awt.Point
import java.util.concurrent.TimeUnit
import javax.swing.JFrame

/**
 * Lines the target window up with the current one when switching tabs. Where the window manager decides where every
 * window goes, as COSMIC and other Wayland compositors do, the target only takes the current one's size and the window
 * left behind is minimized instead, so a single project window shows at a time.
 */
public class FrameArranger(
    private val normalSizes: NormalSizes,
) {
    /** Whether the window manager puts a frame where it is asked; the first frame seen landing elsewhere ends it. */
    internal var placesFrames: Boolean = true

    /** Runs [Runnable] on the EDT once the window manager has had time to move a frame; tests run it on demand. */
    internal var afterPlacement: (Runnable) -> Unit = { check: Runnable ->
        val onEdt = Runnable { ApplicationManager.getApplication().invokeLater(check, ModalityState.any()) }
        AppExecutorUtil.getAppScheduledExecutorService().schedule(onEdt, PLACEMENT_CHECK_MILLIS, TimeUnit.MILLISECONDS)
    }

    /** Runs before the target is raised. */
    public fun arrange(
        current: Project,
        target: Project,
    ) {
        if (placesFrames) {
            placeOver(current, target)

            return
        }

        matchSize(current, target)
    }

    /**
     * Runs once the target is raised. The current window stays up when the target has no window to show instead, and
     * when it already sits where the target is.
     */
    public fun hideLeftBehind(
        current: Project,
        target: Project,
    ) {
        val left: JFrame? = frame(current)?.takeUnless { _: JFrame -> placesFrames }
        val shown: JFrame? = frame(target)

        if (left == null || shown == null || sharesSpot(left, shown)) {
            return
        }

        left.extendedState = left.extendedState or Frame.ICONIFIED
    }

    /**
     * Runs as [closing] closes. Where windows left behind are minimized and [closing]'s is the one on screen,
     * [neighbour]'s comes back up, or no project window would be left. Says whether it did, so the caller raises it.
     */
    public fun uncover(
        closing: Project,
        neighbour: Project,
    ): Boolean {
        val shown: JFrame? = frame(closing)?.takeUnless { left: JFrame -> placesFrames || iconified(left) }
        val hidden: JFrame? = frame(neighbour)

        if (shown == null || hidden == null) {
            return false
        }

        restore(hidden)

        return true
    }

    /** A window already up keeps its state: setting it again replays a maximize. */
    private fun restore(frame: JFrame) {
        if (!iconified(frame)) {
            return
        }

        frame.extendedState = frame.extendedState and Frame.ICONIFIED.inv()
    }

    /**
     * A maximized current window keeps the target maximized; otherwise the target takes its size. A target already
     * in that state is left alone: asking again makes the window manager play the maximize all over.
     */
    private fun matchSize(
        current: Project,
        target: Project,
    ) {
        val source: JFrame? = frame(current)
        val destination: JFrame? = frame(target)

        if (source == null || destination == null) {
            return
        }

        val wanted: Int = source.extendedState and Frame.MAXIMIZED_BOTH

        if (destination.extendedState != wanted) {
            destination.extendedState = wanted
        }

        resizeLike(source, destination)
    }

    private fun resizeLike(
        source: JFrame,
        destination: JFrame,
    ) {
        if (maximized(source) || destination.size == source.size) {
            return
        }

        destination.size = source.size
    }

    /**
     * A target already maximized where it belongs stays put: new bounds would overwrite its restore size. One moving
     * monitors keeps the size it last had unmaximized, as its own size by then is the maximized one.
     */
    private fun placeOver(
        current: Project,
        target: Project,
    ) {
        val source: JFrame? = frame(current)
        val destination: JFrame? = frame(target)

        if (source == null || destination == null) {
            return
        }

        val sameScreen: Boolean = source.graphicsConfiguration.device == destination.graphicsConfiguration.device

        if (FramePlacement.alreadyInPlace(source.extendedState, destination.extendedState, sameScreen)) {
            return
        }

        val restoreSize: Dimension? = normalSizes.of(destination).takeIf { _: Dimension? -> maximized(destination) }
        val targetSize: Dimension = restoreSize ?: destination.size
        destination.extendedState = Frame.NORMAL
        val placement: FramePlacement = FramePlacement.matching(source.extendedState, source.bounds, targetSize)
        destination.bounds = placement.bounds
        destination.extendedState = placement.extendedState
        checkLater(current, target, placement)
    }

    /** Only a normal frame can be checked: a maximized one ends up wherever its monitor is, not at its bounds. */
    private fun checkLater(
        current: Project,
        target: Project,
        placement: FramePlacement,
    ) {
        if (placement.extendedState != Frame.NORMAL) {
            return
        }

        afterPlacement(Runnable { confirmPlaced(current, target, placement.bounds.location) })
    }

    /**
     * A target left elsewhere turns placing off, and the window left behind is minimized this time too. The frame's
     * own location only echoes what was asked, as a window manager that ignores a move does not say so; where it is
     * on screen comes from the X server. A target no longer on screen tells nothing either way.
     */
    private fun confirmPlaced(
        current: Project,
        target: Project,
        expected: Point,
    ) {
        val landed: Point? = frame(target)?.takeIf { shown: JFrame -> shown.isShowing }?.locationOnScreen

        if (landed == null || landed == expected) {
            return
        }

        placesFrames = false
        hideLeftBehind(current, target)
    }

    private companion object {
        /** Long enough for the window manager to have moved a frame and told AWT where it ended up. */
        const val PLACEMENT_CHECK_MILLIS: Long = 1000L

        fun frame(project: Project): JFrame? = WindowManager.getInstance().getFrame(project)

        fun maximized(frame: Frame): Boolean = frame.extendedState and Frame.MAXIMIZED_BOTH != 0

        fun iconified(frame: Frame): Boolean = frame.extendedState and Frame.ICONIFIED != 0

        /**
         * A maximized window fills the spot the target takes, and one stacked with the target, as COSMIC's window
         * stacks do, shares it: minimizing either could take the target down with it.
         */
        fun sharesSpot(
            left: JFrame,
            shown: JFrame,
        ): Boolean = maximized(left) || stacked(left, shown)

        fun stacked(
            left: JFrame,
            shown: JFrame,
        ): Boolean =
            left.isShowing &&
                shown.isShowing &&
                left.locationOnScreen == shown.locationOnScreen &&
                left.size == shown.size
    }
}
