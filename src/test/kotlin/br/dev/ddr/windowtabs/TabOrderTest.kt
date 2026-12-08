package br.dev.ddr.windowtabs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabOrderTest {
    @Test
    fun `keeps the order projects were opened in`() {
        val order = TabOrder()

        assertEquals(listOf("a", "b"), order.sync(listOf("a", "b")))
        assertEquals(listOf("a", "b", "c"), order.sync(listOf("c", "b", "a")))
    }

    @Test
    fun `drops closed projects and appends new ones at the end`() {
        val order = TabOrder()
        order.sync(listOf("a", "b", "c"))

        assertEquals(listOf("a", "c", "d"), order.sync(listOf("d", "c", "a")))
    }

    @Test
    fun `is empty when nothing is open`() {
        val order = TabOrder()
        order.sync(listOf("a"))

        assertEquals(emptyList<String>(), order.sync(emptyList()))
    }

    @Test
    fun `starts from the saved order`() {
        val order = TabOrder(listOf("b", "a", "b"))

        assertEquals(listOf("b", "a", "c"), order.sync(listOf("a", "c", "b")))
    }

    @Test
    fun `moves a tab and reports the new order`() {
        val reported = mutableListOf<List<String>>()
        val order = TabOrder { keys: List<String> -> reported.add(keys) }
        order.sync(listOf("a", "b", "c"))

        order.move("c", "a")
        order.move("a", null)

        assertEquals(listOf("c", "b", "a"), order.sync(listOf("a", "b", "c")))
        assertEquals(listOf(listOf("a", "b", "c"), listOf("c", "a", "b"), listOf("c", "b", "a")), reported)
    }

    @Test
    fun `keeps the place of projects closed one by one, as when the IDE quits`() {
        val reported = mutableListOf<List<String>>()
        val order = TabOrder(listOf("c", "a", "b")) { keys: List<String> -> reported.add(keys) }
        order.sync(listOf("a", "b", "c"))

        order.sync(listOf("a", "b"))
        order.sync(listOf("b"))
        order.sync(emptyList())

        assertEquals(emptyList<List<String>>(), reported)
        assertEquals(listOf("c", "a", "b"), TabOrder(listOf("c", "a", "b")).sync(listOf("b", "a", "c")))
    }

    @Test
    fun `moves among the open tabs around the closed ones it remembers`() {
        val reported = mutableListOf<List<String>>()
        val order = TabOrder(listOf("a", "gone", "b", "c")) { keys: List<String> -> reported.add(keys) }
        order.sync(listOf("a", "b", "c"))

        order.move("a", "c")
        assertEquals(listOf("b", "a", "c"), order.sync(listOf("a", "b", "c")))

        order.move("c", "b")
        assertEquals(listOf("c", "b", "a"), order.sync(listOf("a", "b", "c")))
        assertEquals(listOf("gone", "c", "b", "a"), reported.last())
    }

    @Test
    fun `a single open tab stays put`() {
        val order = TabOrder(listOf("gone", "a"))
        order.sync(listOf("a"))

        order.move("a", null)

        assertEquals(listOf("a"), order.sync(listOf("a")))
    }

    @Test
    fun `forgets the longest-closed projects past the limit`() {
        val closed: List<String> = (1..TabOrder.MAXIMUM_REMEMBERED).map { number: Int -> "closed$number" }
        val reported = mutableListOf<List<String>>()
        val order = TabOrder(closed) { keys: List<String> -> reported.add(keys) }

        assertEquals(listOf("a", "b"), order.sync(listOf("a", "b")))

        val kept: List<String> = reported.single()
        assertEquals(TabOrder.MAXIMUM_REMEMBERED, kept.size)
        assertEquals(listOf("closed3", "closed4"), kept.take(2))
        assertEquals(listOf("a", "b"), kept.takeLast(2))
    }

    @Test
    fun `an anchor it never heard of puts the tab last`() {
        val order = TabOrder()
        order.sync(listOf("a", "b", "c"))

        order.move("a", "unknown")

        assertEquals(listOf("b", "c", "a"), order.sync(listOf("a", "b", "c")))
    }

    @Test
    fun `a project closed during this run outlives older closed ones past the limit`() {
        val older: List<String> = (1..TabOrder.MAXIMUM_REMEMBERED - 2).map { number: Int -> "older$number" }
        val reported = mutableListOf<List<String>>()
        val order = TabOrder(older) { keys: List<String> -> reported.add(keys) }
        order.sync(listOf("a", "b"))
        order.sync(listOf("b"))

        order.sync(listOf("b", "c"))

        assertEquals(TabOrder.MAXIMUM_REMEMBERED, reported.last().size)
        assertEquals("older2", reported.last().first())
        assertTrue("a" in reported.last())
    }

    @Test
    fun `a project closed during this run is not taken for one closed before it, wherever it sits`() {
        val older: List<String> = (1 until TabOrder.MAXIMUM_REMEMBERED).map { index: Int -> "old$index" }
        val saved: List<String> = listOf("early") + older
        val order = TabOrder(saved)
        order.sync(listOf("early"))
        order.sync(emptyList())

        order.sync(listOf("new"))

        assertEquals(listOf("new"), order.sync(listOf("new")))
        assertEquals(listOf("early", "new"), order.sync(listOf("new", "early")))
    }

    @Test
    fun `reports nothing when the order stays the same`() {
        val reported = mutableListOf<List<String>>()
        val order = TabOrder(listOf("a", "b")) { keys: List<String> -> reported.add(keys) }

        order.sync(listOf("a", "b"))
        order.move("a", "b")
        order.move("a", "a")
        order.move("missing", "a")

        assertEquals(emptyList<List<String>>(), reported)
    }
}
