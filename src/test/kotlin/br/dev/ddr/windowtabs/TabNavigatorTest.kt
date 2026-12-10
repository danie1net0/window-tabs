package br.dev.ddr.windowtabs

class TabNavigatorTest : WindowTabsTestCase() {
    fun `test selecting a tab by index switches only to another open project`() {
        val second = openAnotherProject("second")
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))
        fakeWindowManager().withFrames(project, second)

        TabNavigator.selectTab(project, 0)
        TabNavigator.selectTab(project, 2)
        TabNavigator.selectTab(project, 7)
        TabNavigator.selectTab(project, 1)

        dispatchEvents()
        assertEquals(listOf(second), focused)
    }

    fun `test stepping needs another open project`() {
        fakeWindowManager()

        TabNavigator.stepTab(project, 1)

        dispatchEvents()
        assertEmpty(focused)
    }

    fun `test stepping wraps around the strip`() {
        val second = openAnotherProject("second")
        fakeWindowManager().withFrames(project, second)

        TabNavigator.stepTab(project, -1)
        TabNavigator.stepTab(second, 1)

        dispatchEvents()
        assertEquals(listOf(second, project), focused)
    }

    fun `test the neighbour is the next open tab, or the previous one for the last`() {
        val second = openAnotherProject("second")
        val third = openAnotherProject("third")
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))

        assertEquals(second, TabNavigator.neighbourOf(project))
        assertEquals(third, TabNavigator.neighbourOf(second))
        assertEquals(second, TabNavigator.neighbourOf(third))
    }

    fun `test the only open project has no neighbour`() {
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))

        assertNull(TabNavigator.neighbourOf(project))
    }
}
