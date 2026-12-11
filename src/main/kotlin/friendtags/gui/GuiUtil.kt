package friendtags.gui

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

internal object Colors {
    const val TEXT = 0xFFFFFFFF.toInt()
    const val MUTED = 0xFFAAAAAA.toInt()
    const val DIM = 0xFF707070.toInt()
    const val ONLINE = 0xFF55FF55.toInt()
    const val OFFLINE = 0xFF707070.toInt()
    const val STAR = 0xFFFFD84A.toInt()
    const val DELETE = 0xFFFF6B6B.toInt()
    const val SELECTED = 0xFF55FFFF.toInt()
    const val NOTE = 0xFF4FA8A8.toInt()
    const val PANEL = 0xB0101014.toInt()
    const val PANEL_BORDER = 0xFF3A3A44.toInt()
    const val HOVER = 0x30FFFFFF
    const val SELECTED_BG = 0x3055FFFF
    const val CHIP = 0xFF2C2C36.toInt()
    const val CHIP_HOVER = 0xFF44445A.toInt()

    /** Adds full alpha to an RGB colour. */
    fun opaque(rgb: Int): Int = rgb or (0xFF shl 24)
}

/** A clickable rectangle and what clicking it does. */
internal class HitBox(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val action: () -> Unit) {
    fun contains(x: Double, y: Double) = x >= x0 && x < x1 && y >= y0 && y < y1
}

internal fun Font.ellipsize(text: String, maxWidth: Int): String {
    if (width(text) <= maxWidth) return text
    val dots = "..."
    var end = text.length
    while (end > 0 && width(text.substring(0, end) + dots) > maxWidth) end--
    return text.substring(0, end) + dots
}

internal fun GuiGraphicsExtractor.panel(x0: Int, y0: Int, x1: Int, y1: Int) {
    fill(x0, y0, x1, y1, Colors.PANEL)
    outline(x0, y0, x1 - x0, y1 - y0, Colors.PANEL_BORDER)
}

/** SDL mouse buttons; Minecraft 26.3 passes SDL button numbers. */
internal const val LEFT_BUTTON = 1
internal const val RIGHT_BUTTON = 3
