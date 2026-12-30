package br.dev.ddr.windowtabs

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.wm.WindowManager
import com.intellij.openapi.wm.ex.WindowManagerEx
import com.intellij.openapi.wm.impl.IdeFrameImpl
import com.intellij.testFramework.HeavyPlatformTestCase
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.replaceService
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.awt.Frame
import java.awt.GraphicsConfiguration
import java.awt.GraphicsDevice
import java.awt.Rectangle
import java.nio.file.Files
import javax.swing.JFrame

/** Real projects, so the tests see what ProjectManager really reports, plus a fake WindowManager for the frames. */
abstract class WindowTabsTestCase : HeavyPlatformTestCase() {
    protected val mainScreen: GraphicsDevice = mock(GraphicsDevice::class.java)

    /** Projects whose window the code under test asked to raise, once [fakeWindowManager] is in place. */
    protected val focused = mutableListOf<Project>()

    /** Checks of where a moved frame landed, held back until a test runs them, once [fakeWindowManager] is in place. */
    protected val placementChecks = mutableListOf<Runnable>()

    /** The service and the settings outlive each test, so nothing a test left behind may leak into the next one. */
    override fun setUp() {
        super.setUp()
        WindowTabsSettings.getInstance().loadState(WindowTabsSettings.Options())
        LastSession.getInstance().loadState(LastSession.Projects())
        WindowTabsService.getInstance().expectReopening(emptyList())
        WindowTabsService.getInstance().order = WindowTabsService.savedOrder()
        WindowTabsService.getInstance().isMac = false
        WindowTabsService.getInstance().arranger.placesFrames = true
    }

    protected fun openProjects(current: Project = project): List<Project> =
        WindowTabsService
            .getInstance()
            .tabs(current)
            .filterIsInstance<WindowTab.Open>()
            .map { tab: WindowTab.Open -> tab.project }

    /** The key the strip files [project] under, which for the test framework's own project is its .ipr file. */
    protected fun keyOf(project: Project): String = WindowTab.Open(project).key

    /**
     * The folder itself is called [name], inside a temporary one, with no .idea/.name: a busy CI runner once failed to
     * read that file, and the platform then names the project after its folder.
     */
    protected fun openAnotherProject(name: String): Project {
        val directory = Files.createTempDirectory("window-tabs").resolve(name)
        Files.createDirectories(directory.resolve(".idea"))

        val opened = PlatformTestUtil.loadAndOpenProject(directory, testRootDisposable)
        // Opening queues platform tasks (VCS refreshing the main menu) that cast WindowManager to WindowManagerEx:
        // run them now, before a test swaps in fakeWindowManager().
        dispatchEvents()

        return opened
    }

    /** A project that was open and is now closed, for the code paths that must ignore disposed projects. */
    protected fun closedProject(): Project {
        val project = openAnotherProject("closed")
        WindowTabsService.getInstance().close(project)
        dispatchEvents()

        return project
    }

    /**
     * An IdeFrameImpl: both a JFrame and the IdeFrame ProjectUtil.focusProjectWindow casts the frame to, and the only
     * kind of frame the WindowManagerEx of [fakeWindowManager] may hand out.
     */
    protected fun fakeFrame(
        state: Int = Frame.NORMAL,
        bounds: Rectangle = Rectangle(0, 0, 800, 600),
        screen: GraphicsDevice = mainScreen,
    ): JFrame {
        val frame: JFrame = mock(IdeFrameImpl::class.java)
        val configuration = mock(GraphicsConfiguration::class.java)
        `when`(configuration.device).thenReturn(screen)
        `when`(frame.graphicsConfiguration).thenReturn(configuration)
        `when`(frame.extendedState).thenReturn(state)
        `when`(frame.bounds).thenReturn(bounds)
        `when`(frame.size).thenReturn(bounds.size)

        return frame
    }

    /** Gives each of [projects] a normal fake frame; the frames exist before stubbing, which Mockito cannot nest. */
    protected fun WindowManager.withFrames(vararg projects: Project) {
        val frames = projects.map { project: Project -> project to fakeFrame() }
        frames.forEach { (project: Project, frame: JFrame) -> `when`(getFrame(project)).thenReturn(frame) }
    }

    /**
     * A WindowManagerEx, not a plain WindowManager: the progress bar of a task a project's opening started can show up
     * after the swap, and the platform casts the manager to WindowManagerEx to find a status bar for it.
     */
    protected fun fakeWindowManager(): WindowManager {
        val windowManager: WindowManager = mock(WindowManagerEx::class.java)
        val disposable = Disposer.newDisposable()
        Disposer.register(testRootDisposable, disposable)
        ApplicationManager.getApplication().replaceService(WindowManager::class.java, windowManager, disposable)

        val service = WindowTabsService.getInstance()
        val realFocus = service.focusWindow
        service.focusWindow = { project: Project -> focused.add(project) }
        Disposer.register(disposable) { service.focusWindow = realFocus }
        val realAfterPlacement = service.arranger.afterPlacement
        service.arranger.afterPlacement = { check: Runnable -> placementChecks.add(check) }
        Disposer.register(disposable) { service.arranger.afterPlacement = realAfterPlacement }

        return windowManager
    }

    protected fun recordTabsChanged(): () -> Int {
        var calls = 0
        ApplicationManager
            .getApplication()
            .messageBus
            .connect(testRootDisposable)
            .subscribe(WindowTabsListener.TOPIC, WindowTabsListener { calls++ })

        return { calls }
    }

    protected fun dispatchEvents(): Unit = PlatformTestUtil.dispatchAllEventsInIdeEventQueue()
}
