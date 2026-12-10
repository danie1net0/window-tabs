package br.dev.ddr.windowtabs

import com.intellij.ui.DeferredIcon
import com.intellij.util.ui.JBUI
import java.awt.Color
import java.awt.Component
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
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
 * A rounded square in [color] with the project's [initials] centred on the letters' own outline, so they sit in the
 * middle whatever the font's ascent and descent. The IDE's generated project icon is not square on every platform and
 * crowds its letters against the edges, so the tabs draw their own.
 *
 * [drop] lowers the square inside a taller icon: a tab's visible area starts under the line and shadow at its top,
 * so a square centred on the tab's full height looks a little high.
 */
public class ProjectBadge(
    public val initials: String,
    public val color: Color,
    private val size: Int,
    private val drop: Int = 0,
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
            badge.color = color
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

        /**
         * The colour of the IDE's generated icon for the project at [key], worked out once: computing that icon
         * touches the disk, and every strip asks again on each refresh.
         */
        public fun colorFor(
            key: String,
            ideIcon: () -> Icon,
        ): Color = colors.getOrPut(key) { runCatching { colorOf(ideIcon()) }.getOrDefault(FALLBACK_COLOR) }

        /** The first letter of each of the first two words, as the IDE's own project icons show them. */
        public fun initialsOf(name: String): String =
            name
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { word: String -> word.isNotEmpty() }
                .take(MAXIMUM_INITIALS)
                .joinToString("") { word: String -> word.first().uppercase() }

        /**
         * The fill of the IDE's generated icon, the middle of its left-to-right gradient, so the badge keeps
         * that colour.
         * The IDE hands out a deferred icon that paints nothing until computed, so it is computed here first.
         */
        public fun colorOf(icon: Icon): Color {
            val solid: Icon = evaluated(icon)
            val image = BufferedImage(solid.iconWidth, solid.iconHeight, BufferedImage.TYPE_INT_ARGB)
            val imageGraphics: Graphics2D = image.createGraphics()
            solid.paintIcon(null, imageGraphics, 0, 0)
            imageGraphics.dispose()

            val left = Color(image.getRGB(SAMPLE_INSET, image.height / 2), true)
            val right = Color(image.getRGB(image.width - 1 - SAMPLE_INSET, image.height / 2), true)

            return Color(
                (left.red + right.red) / 2,
                (left.green + right.green) / 2,
                (left.blue + right.blue) / 2,
                minOf(left.alpha, right.alpha),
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
