package br.dev.ddr.windowtabs

import com.intellij.ui.DeferredIcon
import com.intellij.util.ui.JBUI
import java.awt.Color
import java.awt.Component
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Point
import java.awt.RenderingHints
import java.awt.font.GlyphVector
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import javax.swing.Icon

/**
 * A rounded square with the project's [initials] centred on the letters' own outline, so they sit in the
 * middle whatever the font's ascent and descent. The IDE's generated project icon is not square on every platform and
 * crowds its letters against the edges, so the tabs draw their own.
 *
 * [drop] lowers the square inside a taller icon: a tab's visible area starts under the line and shadow at its top,
 * so a square centred on the tab's full height looks a little high.
 *
 * [colorOn] gives the square's colour each time it is painted, from the component and the corner it is painted at,
 * as the IDE may still be working that colour out when the tab is built.
 */
public class ProjectBadge(
    public val initials: String,
    private val size: Int,
    private val drop: Int = 0,
    private val colorOn: (Component?, Point) -> Color,
) : Icon {
    override fun getIconWidth(): Int = size

    override fun getIconHeight(): Int = size + 2 * drop

    override fun paintIcon(
        component: Component?,
        graphics: Graphics,
        left: Int,
        top: Int,
    ) {
        Painting.onCopy(graphics) { badge: Graphics2D ->
            badge.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            badge.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            badge.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
            badge.translate(left, top + 2 * drop)

            val side: Float = size.toFloat()
            val arc: Float = side * ARC_RATIO
            badge.color = colorOn(component, Point(left, top))
            badge.fill(RoundRectangle2D.Float(0f, 0f, side, side, arc, arc))

            val font: Font = JBUI.Fonts.label().deriveFont(Font.BOLD, side * FONT_RATIO)
            val glyphs: GlyphVector = font.createGlyphVector(badge.fontRenderContext, initials)
            val outline: Rectangle2D = glyphs.visualBounds
            val glyphsLeft: Float = (side / 2 - outline.centerX).toFloat()
            val baseline: Float = (side / 2 - outline.centerY).toFloat()
            badge.color = Color.WHITE
            badge.drawGlyphVector(glyphs, glyphsLeft, baseline)
        }
    }

    public companion object {
        private const val ARC_RATIO: Float = 0.45f
        private const val FONT_RATIO: Float = 0.5f
        private const val MAXIMUM_INITIALS: Int = 2
        private const val IDEA_FOLDER: String = ".idea"
        private val ICON_FILES: List<String> = listOf("icon.svg", "icon.png")

        private val colors: MutableMap<String, Color> = ConcurrentHashMap()
        private val ownIcons: MutableMap<String, Boolean> = ConcurrentHashMap()

        /** Whether the project at [key] has its own icon, looked up on disk once rather than on every refresh. */
        public fun hasOwnIcon(
            key: String,
            lookUp: () -> Boolean,
        ): Boolean = ownIcons.getOrPut(key, lookUp)

        /** Whether the project at [projectPath] has its own icon.svg or icon.png where the IDE looks for one. */
        public fun hasIconFile(projectPath: String): Boolean {
            val ideaFolder: Path = ideaFolderOf(Path.of(projectPath))

            return ICON_FILES.firstOrNull { name: String -> Files.isRegularFile(ideaFolder.resolve(name)) } != null
        }

        /**
         * The IDE's own rule: a project folder keeps .idea inside it, while a project opened from a file, such as an
         * .ipr or a Rider solution, keeps it at .idea/.idea.<name>/.idea beside that file.
         */
        private fun ideaFolderOf(project: Path): Path {
            val parent: Path? = project.parent

            if (Files.isDirectory(project) || parent == null) {
                return project.resolve(IDEA_FOLDER)
            }

            val name: String = project.fileName.toString().substringBeforeLast('.')

            return parent.resolve("$IDEA_FOLDER/$IDEA_FOLDER.$name/$IDEA_FOLDER")
        }

        /** Drops what was worked out for [key], so a project opening or closing picks up a changed icon or colour. */
        public fun forget(key: String) {
            colors.remove(key)
            ownIcons.remove(key)
        }

        /** Stands in when the IDE's icon cannot be read, so one bad project icon does not break the strip. */
        public val FALLBACK_COLOR: Color = Color.GRAY

        /** The colour of the IDE's generated icon for the project at [key], for a badge to paint itself with. */
        public fun ideColor(
            key: String,
            ideIcon: () -> Icon,
        ): (Component?, Point) -> Color =
            { component: Component?, corner: Point -> colorFor(key) { colorOf(ideIcon(), component, corner) } }

        /**
         * The colour of the project at [key], worked out once: computing the IDE's icon touches the disk, and every
         * strip asks again on each repaint. While [read] has no colour yet, the fallback shows and is not kept.
         */
        public fun colorFor(
            key: String,
            read: () -> Color?,
        ): Color = colors[key] ?: readColor(key, read)

        private fun readColor(
            key: String,
            read: () -> Color?,
        ): Color {
            val color: Color = runCatching(read).getOrDefault(FALLBACK_COLOR) ?: return FALLBACK_COLOR
            colors[key] = color

            return color
        }

        /** The first letter of each of the first two words, as the IDE's own project icons show them. */
        public fun initialsOf(name: String): String =
            name
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { word: String -> word.isNotEmpty() }
                .take(MAXIMUM_INITIALS)
                .joinToString("") { word: String -> word.first().uppercase() }

        /**
         * The fill of the IDE's generated icon, the middle of its left-to-right gradient, so the badge keeps
         * that colour, or null while the IDE has not worked the icon out.
         *
         * The IDE hands out a deferred icon that paints nothing until computed. Up to 2025.2 it can be computed on the
         * spot. From 2025.3 that gives an empty icon: painting the deferred one is what starts the work, and the IDE
         * then repaints [component] at [corner], where the icon has its colour.
         */
        public fun colorOf(
            icon: Icon,
            component: Component?,
            corner: Point,
        ): Color? = sampled(evaluated(icon), component, corner) ?: sampled(icon, component, corner)

        private fun sampled(
            icon: Icon,
            component: Component?,
            corner: Point,
        ): Color? {
            val image = BufferedImage(icon.iconWidth, icon.iconHeight, BufferedImage.TYPE_INT_ARGB)
            val imageGraphics: Graphics2D = image.createGraphics()
            imageGraphics.translate(-corner.x, -corner.y)
            icon.paintIcon(component, imageGraphics, corner.x, corner.y)
            imageGraphics.dispose()

            val left = Color(image.getRGB(SAMPLE_INSET, image.height / 2), true)
            val right = Color(image.getRGB(image.width - 1 - SAMPLE_INSET, image.height / 2), true)
            val alpha: Int = minOf(left.alpha, right.alpha)

            if (alpha == 0) {
                return null
            }

            return Color(
                (left.red + right.red) / 2,
                (left.green + right.green) / 2,
                (left.blue + right.blue) / 2,
                alpha,
            )
        }

        private fun evaluated(icon: Icon): Icon {
            if (icon is DeferredIcon) {
                return icon.evaluate()
            }

            return icon
        }

        /** One pixel in, past any antialiased rim. */
        private const val SAMPLE_INSET: Int = 1
    }
}
