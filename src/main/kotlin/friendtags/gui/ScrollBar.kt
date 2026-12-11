package friendtags.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.roundToInt

/**
 * A vertical scrollbar for a custom-drawn list. Drag the thumb, or click the track to jump
 * there and keep dragging. The owner calls [layout] every frame before drawing its rows.
 */
internal class ScrollBar {
    /** Pixels scrolled from the top of the content. */
    var scroll = 0

    private var maxScroll = 0
    private var x0 = 0
    private var y0 = 0
    private var x1 = 0
    private var y1 = 0
    private var thumbHeight = 0
    private var dragOffset = -1

    val visible: Boolean get() = maxScroll > 0
    val dragging: Boolean get() = dragOffset >= 0

    /** Sets the track rectangle and the content size, and keeps [scroll] in range. */
    fun layout(x0: Int, y0: Int, x1: Int, y1: Int, contentHeight: Int, viewHeight: Int) {
        this.x0 = x0
        this.y0 = y0
        this.x1 = x1
        this.y1 = y1
        maxScroll = maxOf(0, contentHeight - viewHeight)
        scroll = scroll.coerceIn(0, maxScroll)
        val track = y1 - y0
        thumbHeight = if (contentHeight <= 0) track else (track.toLong() * viewHeight / contentHeight).toInt()
            .coerceIn(minOf(MIN_THUMB, track), track)
    }

    private val thumbTop: Int
        get() = if (maxScroll == 0) y0 else y0 + ((y1 - y0 - thumbHeight).toLong() * scroll / maxScroll).toInt()

    fun draw(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        if (!visible) return
        g.fill(x0, y0, x1, y1, TRACK)
        val top = thumbTop
        val hovered = dragging || (mouseX in x0 until x1 && mouseY in top until top + thumbHeight)
        g.fill(x0, top, x1, top + thumbHeight, if (hovered) THUMB_HOVER else THUMB)
    }

    /** Starts a drag if ([x], [y]) is on the track. Returns true when the click was used. */
    fun press(x: Double, y: Double): Boolean {
        if (!visible || x < x0 || x >= x1 || y < y0 || y >= y1) return false
        val top = thumbTop
        dragOffset = if (y >= top && y < top + thumbHeight) {
            (y - top).toInt()
        } else {
            // Clicked the track: centre the thumb on the mouse, then drag from there.
            thumbHeight / 2
        }
        drag(y)
        return true
    }

    fun drag(y: Double) {
        if (!dragging) return
        val range = y1 - y0 - thumbHeight
        if (range <= 0) return
        val top = (y - dragOffset - y0).coerceIn(0.0, range.toDouble())
        scroll = (top / range * maxScroll).roundToInt()
    }

    fun release() {
        dragOffset = -1
    }

    companion object {
        const val WIDTH = 5
        private const val MIN_THUMB = 10
        private const val TRACK = 0x40000000
        private const val THUMB = 0xFF6A6A78.toInt()
        private const val THUMB_HOVER = 0xFF9A9AAE.toInt()
    }
}
