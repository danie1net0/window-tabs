package br.dev.ddr.windowtabs

import com.intellij.ide.RecentProjectsManagerBase
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Point
import java.awt.event.MouseEvent
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.swing.Box
import javax.swing.Icon
import javax.swing.JPanel
import javax.swing.JScrollPane

/** How the strip looks: what it paints, how its tabs and plus button are styled and which icons the tabs carry. */
class WindowTabsBarLookTest : WindowTabsBarTestCase() {
    fun `test paints selected, hovered, plain and reopening tabs`() {
        openAnotherProject("hovered")
        openAnotherProject("plain")
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))
        val bar = WindowTabsBar(project)
        bar.setSize(600, 30)
        bar.doLayout()
        bar.tabs().forEachIndexed { index: Int, tab: JPanel ->
            tab.setBounds(index * 200, 0, 200, 30)
            tab.doLayout()
        }
        mouse(bar.tabs()[0], MouseEvent.MOUSE_ENTERED, 10, 10)
        mouse(bar.tabs()[1], MouseEvent.MOUSE_ENTERED, 10, 10)

        val image = BufferedImage(600, 30, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        bar.paint(graphics.create())
        bar.tabs().forEach { tab: JPanel -> tab.paint(graphics.create()) }
        graphics.dispose()

        val toolbar = JBUI.CurrentTheme.CustomFrameDecorations.mainToolbarBackground(true)
        val selected = painted(bar.tabs()[0])
        val plain = painted(bar.tabs()[2])
        assertEquals(toolbar, bar.tabs()[0].background)
        assertFalse(bar.background == toolbar)
        assertEquals(bar.background, bar.tabs()[2].background)
        assertFalse(bar.tabs()[1].background in listOf(toolbar, bar.background))
        assertEquals(Color(selected.getRGB(4, 15), true), toolbar)
        assertEquals(Color(selected.getRGB(100, 0), true), toolbar)
        val plainFill = Color(plain.getRGB(4, 15), true)
        assertEquals(plainFill, bar.background)
        assertTrue(Color(plain.getRGB(100, 0), true).green < plainFill.green)
        assertTrue(Color(plain.getRGB(100, 2), true).green < plainFill.green)
        assertTrue(Color(plain.getRGB(199, 15), true).green < plainFill.green)
        assertEquals(over(edge(), toolbar), Color(selected.getRGB(199, 15), true))
    }

    fun `test a reopening tab is styled and painted like a recessed tab`() {
        WindowTabsService.getInstance().expectReopening(listOf(WindowTab.Reopening("/work/later", "later")))
        val bar = WindowTabsBar(project)
        val placeholder = bar.tabs()[1]
        placeholder.setBounds(0, 0, 200, 30)
        placeholder.doLayout()

        val image = painted(placeholder)

        assertFalse(placeholder.isOpaque)
        assertEquals(JBUI.insets(6, 8), placeholder.insets)
        assertEquals(JBUI.Fonts.label().asPlain(), placeholder.title().font)
        assertTrue(placeholder.components.last() is Box.Filler)
        assertEquals(bar.background, Color(image.getRGB(100, 15), true))
        assertEquals(over(edge(), bar.background), Color(image.getRGB(100, 0), true))
        assertEquals(over(edge(), bar.background), Color(image.getRGB(199, 15), true))
    }

    /** The colour of the lines the strip draws, as the bar works it out from the toolbar. */
    private fun edge(): Color {
        val toolbar: Color = JBUI.CurrentTheme.CustomFrameDecorations.mainToolbarBackground(true)

        return StripColors.shade(toolbar, 48, 150)
    }

    /** [color] painted over [background], as a translucent line lands on the strip. */
    private fun over(
        color: Color,
        background: Color,
    ): Color {
        val image = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.color = background
        graphics.fillRect(0, 0, 1, 1)
        graphics.color = color
        graphics.fillRect(0, 0, 1, 1)
        graphics.dispose()

        return Color(image.getRGB(0, 0), true)
    }

    private fun painted(tab: JPanel): BufferedImage {
        val image = BufferedImage(tab.width, tab.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        tab.paint(graphics)
        graphics.dispose()

        return image
    }

    fun `test tabs carry the project icon unless turned off`() {
        assertTrue(WindowTabsBar(project).tabs()[0].title().icon is ProjectBadge)

        WindowTabsSettings.getInstance().state.showProjectIcons = false
        assertNull(WindowTabsBar(project).tabs()[0].title().icon)
    }

    fun `test a project's own icon shows as drawn instead of a badge`() {
        val directory = Files.createTempDirectory("custom")
        Files.createDirectories(directory.resolve(".idea"))
        Files.writeString(
            directory.resolve(".idea/icon.svg"),
            """<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16"><circle cx="8" cy="8" r="4"/></svg>""",
        )
        val custom = PlatformTestUtil.loadAndOpenProject(directory, testRootDisposable)

        val icon =
            WindowTabsBar(custom)
                .tabs()
                .last()
                .title()
                .icon

        assertNotNull(icon)
        assertFalse(icon is ProjectBadge)
        assertEquals(JBUI.scale(16), icon.iconWidth)
    }

    fun `test the scrolling area draws no border of its own`() {
        val scrollPane = WindowTabsBar(project).getComponent(0) as JScrollPane

        assertEquals(JBUI.emptyInsets(), scrollPane.insets)
    }

    /** The bar paints the strip's background itself, which an opaque scrolling area or viewport would paint over. */
    fun `test the bar is opaque and shows through its scrolling area and viewport`() {
        val bar = WindowTabsBar(project)
        val scrollPane = bar.getComponent(0) as JScrollPane

        assertTrue(bar.isOpaque)
        assertFalse(scrollPane.isOpaque)
        assertFalse(scrollPane.viewport.isOpaque)
    }

    fun `test plus button shows a hand cursor`() {
        val button: JBLabel = WindowTabsBar(project).plusButton()

        assertEquals(Cursor.HAND_CURSOR, button.cursor.type)
    }

    fun `test plus button says what it opens and keeps its distance from the tabs and the window's edge`() {
        val button: JBLabel = WindowTabsBar(project).plusButton()

        assertEquals("Open project", button.toolTipText)
        assertEquals(JBUI.insets(0, 10), button.insets)
    }

    fun `test a tab's title, close button and spacer start out styled and hidden`() {
        openAnotherProject("other")
        val tab = WindowTabsBar(project).tabs()[1]
        val spacer: Component = tab.components.single { component: Component -> component is Box.Filler }

        assertFalse(tab.isOpaque)
        assertEquals(JBUI.Fonts.label().asPlain(), tab.title().font)
        assertEquals(JBUI.scale(6), tab.title().iconTextGap)
        assertEquals("Close project", tab.closeButton().toolTipText)
        assertFalse(tab.closeButton().isVisible)
        assertFalse(spacer.isVisible)
    }

    fun `test the badge takes the colour of the IDE's own project icon`() {
        ProjectBadge.forget(keyOf(project))
        val badge: Icon = WindowTabsBar(project).tabs()[0].title().icon
        val image = BufferedImage(badge.iconWidth, badge.iconHeight, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()

        badge.paintIcon(null, graphics, 0, 0)
        graphics.dispose()

        val ideIcon: Icon = RecentProjectsManagerBase.getInstanceEx().getProjectIcon(keyOf(project), true)
        val expected: Color? = ProjectBadge.colorOf(ideIcon, null, Point())
        assertNotNull(expected)
        assertFalse(expected == ProjectBadge.FALLBACK_COLOR)
        assertEquals(expected, Color(image.getRGB(1, badge.iconHeight / 2), true))
    }

    fun `test paints its own background, the toolbar's edge and shadow, and the line under the strip`() {
        openAnotherProject("other")
        val bar = laidOut(WindowTabsBar(project))
        val image = BufferedImage(600, 30, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        bar.paint(graphics)
        graphics.dispose()

        val column: Int = bar.plusButton().x + 1
        val green = { row: Int -> Color(image.getRGB(column, row), true).green }
        assertEquals(bar.background, Color(image.getRGB(column, 15), true))
        assertEquals(over(edge(), bar.background), Color(image.getRGB(column, 29), true))
        assertTrue(green(0) < green(1))
        assertTrue(green(1) < green(JBUI.scale(4)))
        assertTrue(green(JBUI.scale(4)) < green(15))
    }
}
