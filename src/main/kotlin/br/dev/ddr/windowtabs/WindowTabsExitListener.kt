package br.dev.ddr.windowtabs

import com.intellij.ide.AppLifecycleListener

/**
 * The IDE says it is on its way out here, once nothing can call the exit off any more and before it closes a project.
 */
public class WindowTabsExitListener : AppLifecycleListener {
    override fun appWillBeClosed(isRestart: Boolean) {
        WindowTabsService.getInstance().exiting = true
        LastSession.getInstance().frozen = true
    }
}
