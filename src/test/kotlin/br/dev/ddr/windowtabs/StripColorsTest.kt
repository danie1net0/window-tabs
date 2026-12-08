package br.dev.ddr.windowtabs

import com.intellij.icons.AllIcons
import com.intellij.openapi.util.IconLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import javax.swing.Icon

class StripColorsTest {
    private val darkToolbar: Color = Color(0x27282E)
    private val lightToolbar: Color = Color(0xF7F8FA)
    private val darkText: Color = Color(0x000000)
    private val lightText: Color = Color(0xDFE1E5)

    @Test
    fun `the theme's colour stays while it reads on the toolbar`() {
        assertEquals(darkText, StripColors.title(darkText, lightToolbar, false))
        assertEquals(lightText, StripColors.title(lightText, darkToolbar, true))
    }

    @Test
    fun `dark text on a dark toolbar turns light`() {
        assertEquals(Color(0xDFE1E5), StripColors.title(darkText, darkToolbar, false))
        assertEquals(Color(0x9DA0A8), StripColors.title(darkText, darkToolbar, true))
    }

    @Test
    fun `light text on a light toolbar turns dark`() {
        assertEquals(Color(0x1E1F22), StripColors.title(lightText, lightToolbar, false))
        assertEquals(Color(0x6C707E), StripColors.title(lightText, lightToolbar, true))
    }

    @Test
    fun `a grey that still reads on the toolbar stays`() {
        val grey: Color = Color(0x787878)

        assertEquals(grey, StripColors.title(grey, lightToolbar, true))
        assertEquals(grey, StripColors.title(grey, darkToolbar, true))
    }

    @Test
    fun `contrast runs from the same colour to black on white`() {
        assertEquals(1.0, StripColors.contrast(darkToolbar, darkToolbar), 0.001)
        assertEquals(21.0, StripColors.contrast(Color.BLACK, Color.WHITE), 0.001)
        assertEquals(21.0, StripColors.contrast(Color.WHITE, Color.BLACK), 0.001)
        assertEquals(1.006, StripColors.contrast(Color(0x010101), Color.BLACK), 0.001)
    }

    @Test
    fun `shades are stronger on a dark toolbar`() {
        assertEquals(Color(0, 0, 0, 80), StripColors.shade(darkToolbar, 30, 80))
        assertEquals(Color(0, 0, 0, 30), StripColors.shade(lightToolbar, 30, 80))
    }

    @Test
    fun `icons follow the toolbar's lightness`() {
        val icon: Icon = AllIcons.Actions.Close

        assertEquals(IconLoader.getDarkIcon(icon, true), StripColors.icon(icon, darkToolbar))
        assertEquals(IconLoader.getDarkIcon(icon, false), StripColors.icon(icon, lightToolbar))
    }

    @Test
    fun `text reads from a contrast of 2 up`() {
        assertTrue(StripColors.readable(2.0))
        assertFalse(StripColors.readable(1.999))
    }

    @Test
    fun `channels up to 10 count as linear and brighter ones as gamma`() {
        assertEquals(1.0607054, StripColors.contrast(Color(10, 10, 10), Color.BLACK), 0.000001)
        assertEquals(1.0669307, StripColors.contrast(Color(11, 11, 11), Color.BLACK), 0.000001)
    }
}
