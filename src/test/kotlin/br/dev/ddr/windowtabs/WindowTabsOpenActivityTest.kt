package br.dev.ddr.windowtabs

import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import kotlinx.coroutines.runBlocking
import java.lang.reflect.Method
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Future
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext

class WindowTabsOpenActivityTest : WindowTabsTestCase() {
    private val scheduled = mutableListOf<Runnable>()
    private val futures = mutableListOf<Future<*>>()

    override fun setUp() {
        super.setUp()
        val service = WindowTabsService.getInstance()
        val realSchedule = service.scheduleReopenEnd
        service.scheduleReopenEnd = { runnable: Runnable ->
            scheduled.add(runnable)
            CompletableFuture<Unit>().also { future: CompletableFuture<Unit> -> futures.add(future) }
        }
        Disposer.register(testRootDisposable) { service.scheduleReopenEnd = realSchedule }
    }

    fun `test opening a project refreshes the tabs`() {
        val calls = recordTabsChanged()

        runBlocking { WindowTabsOpenActivity().execute(project) }
        dispatchEvents()

        assertEquals(1, calls())
    }

    /** On the JVM the activity returns its result to the platform's coroutine, which must get Unit and not null. */
    fun `test the activity finishes at once and hands Unit back to the platform`() {
        val execute: Method =
            WindowTabsOpenActivity::class.java.getMethod("execute", Project::class.java, Continuation::class.java)
        val continuation: Continuation<Unit> =
            Continuation(EmptyCoroutineContext) { result: Result<Unit> -> result.getOrThrow() }

        val returned: Any? = execute.invoke(WindowTabsOpenActivity(), project, continuation)

        assertSame(Unit, returned)
    }

    fun `test the reopen ends once no project has opened for a while`() {
        val own = WindowTab.Reopening(keyOf(project), "own")
        val waiting = listOf(own, WindowTab.Reopening("/work/missing", "missing"))
        WindowTabsService.getInstance().expectReopening(waiting)

        runBlocking { WindowTabsOpenActivity().execute(project) }
        dispatchEvents()
        assertEquals(2, WindowTabsService.getInstance().tabs(project).size)

        scheduled.single().run()
        dispatchEvents()

        assertEquals(1, WindowTabsService.getInstance().tabs(project).size)
    }

    fun `test each new window pushes the end of the reopen back`() {
        runBlocking { WindowTabsOpenActivity().execute(project) }
        runBlocking { WindowTabsOpenActivity().execute(project) }
        assertEquals(0, scheduled.size)

        dispatchEvents()

        assertEquals(2, scheduled.size)
        assertTrue(futures.first().isCancelled)
        assertFalse(futures.last().isCancelled)
    }
}
