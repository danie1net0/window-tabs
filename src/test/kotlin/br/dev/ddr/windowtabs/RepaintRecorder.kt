package br.dev.ddr.windowtabs

import javax.swing.JComponent
import javax.swing.RepaintManager

/**
 * Stands in for Swing's repaint manager while [block] runs, recording which components asked to be laid out again
 * and which to be repainted, as a headless test has no screen to see either on.
 */
class RepaintRecorder : RepaintManager() {
    val revalidated = mutableListOf<JComponent>()
    val repainted = mutableListOf<JComponent>()

    override fun addInvalidComponent(invalidComponent: JComponent) {
        revalidated.add(invalidComponent)
    }

    override fun addDirtyRegion(
        component: JComponent,
        left: Int,
        top: Int,
        width: Int,
        height: Int,
    ) {
        repainted.add(component)
    }

    companion object {
        fun recording(block: () -> Unit): RepaintRecorder {
            val recorder = RepaintRecorder()
            val previous: RepaintManager = currentManager(null as JComponent?)
            setCurrentManager(recorder)

            try {
                block()
            } finally {
                setCurrentManager(previous)
            }

            return recorder
        }
    }
}
