package br.dev.ddr.windowtabs

import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle

/** Paints on a copy of a Graphics, disposed of once done with, so nothing set on the copy reaches the caller. */
public object Painting {
    /** The copy has its origin at the corner of [bounds] and is clipped to them. */
    public fun inBounds(
        graphics: Graphics,
        bounds: Rectangle,
        painter: (Graphics) -> Unit,
    ) {
        val copy: Graphics = graphics.create(bounds.x, bounds.y, bounds.width, bounds.height)
        painter(copy)
        copy.dispose()
    }

    public fun onCopy(
        graphics: Graphics,
        painter: (Graphics2D) -> Unit,
    ) {
        val copy: Graphics2D = graphics.create() as Graphics2D
        painter(copy)
        copy.dispose()
    }
}
