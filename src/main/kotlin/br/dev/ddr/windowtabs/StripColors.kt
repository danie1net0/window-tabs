package br.dev.ddr.windowtabs

import com.intellij.openapi.util.IconLoader
import com.intellij.ui.ColorUtil
import java.awt.Color
import javax.swing.Icon
import kotlin.math.pow

/**
 * Colours of the strip worked out from the toolbar it hangs under. A toolbar's lightness need not match the theme's:
 * the new UI's light theme keeps a dark toolbar by default, and the theme's own text and icons vanish on it.
 */
public object StripColors {
    private const val RED_WEIGHT: Double = 0.2126
    private const val GREEN_WEIGHT: Double = 0.7152
    private const val BLUE_WEIGHT: Double = 0.0722
    private const val MAX_CHANNEL: Double = 255.0

    /** WCAG's linear stretch ends at 0.03928 of the channel, which on a 0 to 255 channel means up to 10. */
    private const val LINEAR_LIMIT: Int = 10
    private const val LINEAR_DIVISOR: Double = 12.92
    private const val GAMMA_OFFSET: Double = 0.055
    private const val GAMMA: Double = 2.4

    /** Stand-in text colours by whether the toolbar is dark and whether the text is dimmed. */
    private val STAND_INS: Map<Pair<Boolean, Boolean>, Color> =
        mapOf(
            (true to false) to Color(0xDFE1E5),
            (true to true) to Color(0x9DA0A8),
            (false to false) to Color(0x1E1F22),
            (false to true) to Color(0x6C707E),
        )

    /** Below this contrast with the toolbar the theme's colour gives way to a stand-in, as dark on dark would. */
    private const val MIN_CONTRAST: Double = 2.0

    private const val LUMINANCE_OFFSET: Double = 0.05

    /** The theme's own colour while it reads on the toolbar, and a stand-in in the toolbar's lightness otherwise. */
    public fun title(
        themed: Color,
        toolbar: Color,
        dim: Boolean,
    ): Color {
        if (readable(contrast(themed, toolbar))) {
            return themed
        }

        return STAND_INS.getValue(ColorUtil.isDark(toolbar) to dim)
    }

    /** Whether text at this contrast with the toolbar can still be read. */
    internal fun readable(contrast: Double): Boolean = contrast >= MIN_CONTRAST

    /** The WCAG contrast ratio, from 1 for the same colour up to 21 for black on white. */
    public fun contrast(
        first: Color,
        second: Color,
    ): Double {
        val firstLuminance: Double = luminance(first) + LUMINANCE_OFFSET
        val secondLuminance: Double = luminance(second) + LUMINANCE_OFFSET

        return maxOf(firstLuminance, secondLuminance) / minOf(firstLuminance, secondLuminance)
    }

    private fun luminance(color: Color): Double =
        RED_WEIGHT * channel(color.red) + GREEN_WEIGHT * channel(color.green) + BLUE_WEIGHT * channel(color.blue)

    private fun channel(value: Int): Double {
        val share: Double = value / MAX_CHANNEL

        if (value <= LINEAR_LIMIT) {
            return share / LINEAR_DIVISOR
        }

        return ((share + GAMMA_OFFSET) / (1 + GAMMA_OFFSET)).pow(GAMMA)
    }

    /** Black at the strength that shows on the toolbar: a dark one needs more of it than a light one. */
    public fun shade(
        toolbar: Color,
        lightAlpha: Int,
        darkAlpha: Int,
    ): Color {
        if (ColorUtil.isDark(toolbar)) {
            return Color(0, 0, 0, darkAlpha)
        }

        return Color(0, 0, 0, lightAlpha)
    }

    public fun icon(
        icon: Icon,
        toolbar: Color,
    ): Icon = IconLoader.getDarkIcon(icon, ColorUtil.isDark(toolbar))
}
