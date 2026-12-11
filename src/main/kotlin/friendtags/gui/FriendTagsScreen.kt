package friendtags.gui

import friendtags.FriendTagsMod
import friendtags.data.Friend
import friendtags.data.FriendFilter
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import kotlin.math.roundToInt
import net.minecraft.network.chat.Component

/**
 * Main screen: tags on the left, friends matching the filter on the right.
 */
class FriendTagsScreen : Screen(Component.literal("Friend Tags")) {
    private val store get() = FriendTagsMod.store

    // Filter state survives re-opening the screen within one game session.
    private companion object State {
        val selectedTags = mutableSetOf<String>()
        var untaggedSelected = false
        var query = ""

        const val PAD = 6
        const val ROW = 12
        const val LEFT_WIDTH = 140
        const val TOP = PAD + 20 + PAD
        const val BOTTOM_BAR = 14
        const val SEPARATOR = 6
    }

    private val leftBar = ScrollBar()
    private val rightBar = ScrollBar()
    private val hitBoxes = mutableListOf<HitBox>()
    private val rightHitBoxes = mutableListOf<HitBox>()
    private lateinit var search: EditBox

    private val listBottom get() = height - BOTTOM_BAR - PAD
    private val leftX0 = PAD
    private val leftX1 = LEFT_WIDTH
    private val rightX0 get() = LEFT_WIDTH + PAD
    private val rightX1 get() = width - PAD

    override fun init() {
        addRenderableWidget(
            Button.builder(Component.literal("+ Add Tag")) {
                minecraft.gui.setScreen(TagNameScreen.create(this))
            }.bounds(leftX0, PAD, leftX1 - leftX0, 20).build()
        )

        search = EditBox(font, rightX0 + 1, PAD + 1, rightX1 - rightX0 - 2, 18, Component.literal("Search"))
        search.setMaxLength(64)
        search.setValue(query)
        search.setResponder {
            query = it
            rightBar.scroll = 0
        }
        addRenderableWidget(search)
        setInitialFocus(search)
    }

    override fun extractRenderState(guiGraphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        // Drop selected tags that were deleted in the meantime.
        selectedTags.retainAll(store.allTags)
        hitBoxes.clear()
        rightHitBoxes.clear()

        drawTags(guiGraphics, mouseX, mouseY)
        drawFriends(guiGraphics, mouseX, mouseY)
        drawStatusBar(guiGraphics)

        super.extractRenderState(guiGraphics, mouseX, mouseY, deltaTicks)
        if (search.value.isEmpty()) {
            guiGraphics.text(font, "Search names, tags or notes...", rightX0 + 5, PAD + 6, Colors.DIM, false)
        }
    }

    // --- Left: tags ---

    private sealed interface TagRow {
        data object All : TagRow
        data object Untagged : TagRow
        data object Separator : TagRow
        data class Tag(val name: String) : TagRow
    }

    private fun drawTags(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val top = TOP
        g.panel(leftX0, top, leftX1, listBottom)

        val rows = buildList {
            add(TagRow.All)
            add(TagRow.Untagged)
            if (store.allTags.isNotEmpty()) add(TagRow.Separator)
            store.sortedTags().forEach { add(TagRow.Tag(it)) }
        }
        val heights = rows.map { if (it == TagRow.Separator) SEPARATOR else ROW }
        val contentHeight = heights.sum()
        val viewHeight = listBottom - top - 4
        leftBar.layout(leftX1 - 2 - ScrollBar.WIDTH, top + 2, leftX1 - 2, listBottom - 2, contentHeight, viewHeight)

        g.enableScissor(leftX0 + 1, top + 1, leftX1 - 1, listBottom - 1)
        var y = top + 2 - leftBar.scroll
        rows.forEachIndexed { index, row ->
            val h = heights[index]
            val visible = y + h > top && y < listBottom
            if (visible) drawTagRow(g, row, y, mouseX, mouseY)
            y += h
        }
        g.disableScissor()
        leftBar.draw(g, mouseX, mouseY)
    }

    private fun drawTagRow(g: GuiGraphicsExtractor, row: TagRow, y: Int, mouseX: Int, mouseY: Int) {
        val x0 = leftX0 + 2
        // Leave room for the scrollbar when it is shown.
        val x1 = leftX1 - 2 - if (leftBar.visible) ScrollBar.WIDTH + 2 else 0
        val hovered = mouseX in x0 until x1 && mouseY in y until y + ROW && mouseY in TOP until listBottom
        val textY = y + 2

        when (row) {
            TagRow.Separator -> g.horizontalLine(x0 + 2, x1 - 2, y + SEPARATOR / 2, Colors.PANEL_BORDER)

            TagRow.All -> {
                val active = selectedTags.isEmpty() && !untaggedSelected
                rowBackground(g, x0, y, x1, active, hovered)
                g.text(font, "all", x0 + 26, textY, if (active) Colors.SELECTED else Colors.TEXT, false)
                drawCount(g, store.friendCount, x1 - 4, textY)
                clickable(x0, y, x1) {
                    selectedTags.clear()
                    untaggedSelected = false
                    rightBar.scroll = 0
                }
            }

            TagRow.Untagged -> {
                rowBackground(g, x0, y, x1, untaggedSelected, hovered)
                g.text(font, if (untaggedSelected) "■" else "□", x0 + 14, textY, Colors.MUTED, false)
                g.text(font, "untagged", x0 + 26, textY, if (untaggedSelected) Colors.SELECTED else Colors.TEXT, false)
                drawCount(g, store.allFriends.count { it.tags.isEmpty() }, x1 - 4, textY)
                clickable(x0, y, x1) {
                    untaggedSelected = !untaggedSelected
                    rightBar.scroll = 0
                }
            }

            is TagRow.Tag -> {
                val tag = row.name
                val selected = tag in selectedTags
                val starred = store.isStarred(tag)
                rowBackground(g, x0, y, x1, selected, hovered)

                // Star toggle.
                val starHovered = hovered && mouseX < x0 + 12
                g.text(font, if (starred) "★" else "☆", x0 + 2, textY,
                    if (starred || starHovered) Colors.STAR else Colors.DIM, false)
                clickable(x0, y, x0 + 12) { store.toggleStar(tag) }

                // Delete button.
                val deleteX = x1 - 10
                val deleteHovered = hovered && mouseX >= deleteX
                g.text(font, "✕", deleteX + 1, textY, if (deleteHovered) Colors.DELETE else Colors.DIM, false)
                clickable(deleteX, y, x1) { confirmDelete(tag) }

                g.text(font, if (selected) "■" else "□", x0 + 14, textY, Colors.MUTED, false)
                val count = store.tagCount(tag)
                val countText = "($count)"
                val nameWidth = deleteX - 4 - font.width(countText) - (x0 + 26) - 4
                g.text(font, font.ellipsize(tag, nameWidth), x0 + 26, textY,
                    if (selected) Colors.SELECTED else Colors.TEXT, false)
                drawCount(g, count, deleteX - 4, textY)

                rightClickable(x0, y, x1) { renameTag(tag) }
                clickable(x0 + 12, y, deleteX) {
                    if (!selectedTags.add(tag)) selectedTags.remove(tag)
                    rightBar.scroll = 0
                }
            }
        }
    }

    private fun drawCount(g: GuiGraphicsExtractor, count: Int, right: Int, y: Int) {
        val text = "($count)"
        g.text(font, text, right - font.width(text), y, Colors.DIM, false)
    }

    private fun rowBackground(g: GuiGraphicsExtractor, x0: Int, y: Int, x1: Int, selected: Boolean, hovered: Boolean) {
        if (selected) g.fill(x0, y, x1, y + ROW, Colors.SELECTED_BG)
        if (hovered) g.fill(x0, y, x1, y + ROW, Colors.HOVER)
    }

    /** Registers a click area for a row, clipped to the visible part of the tag list. */
    private fun clickable(x0: Int, y: Int, x1: Int, action: () -> Unit) {
        val y0 = maxOf(y, TOP + 1)
        val y1 = minOf(y + ROW, listBottom - 1)
        if (y1 > y0) hitBoxes += HitBox(x0, y0, x1, y1, action)
    }

    /** Like [clickable], for the right mouse button. */
    private fun rightClickable(x0: Int, y: Int, x1: Int, action: () -> Unit) {
        val y0 = maxOf(y, TOP + 1)
        val y1 = minOf(y + ROW, listBottom - 1)
        if (y1 > y0) rightHitBoxes += HitBox(x0, y0, x1, y1, action)
    }

    /** Opens the rename dialog. A selected tag stays selected under its new name. */
    private fun renameTag(tag: String) {
        minecraft.gui.setScreen(TagNameScreen(this, "Rename \"$tag\"", "Rename", tag) { newTag ->
            store.renameTag(tag, newTag)
            if (selectedTags.remove(tag)) selectedTags.add(newTag)
            null
        })
    }

    private fun confirmDelete(tag: String) {
        val count = store.tagCount(tag)
        if (count == 0) {
            store.deleteTag(tag)
            return
        }
        val friends = if (count == 1) "1 friend has" else "$count friends have"
        minecraft.gui.setScreen(
            ConfirmScreen(
                { confirmed ->
                    if (confirmed) store.deleteTag(tag)
                    minecraft.gui.setScreen(this)
                },
                Component.literal("Delete tag \"$tag\"?"),
                Component.literal("$friends this tag. It will be removed from all of them."),
                Component.literal("Delete").withStyle(ChatFormatting.RED),
                Component.literal("Cancel"),
            )
        )
    }

    // --- Right: friends ---

    private fun currentFilter() = FriendFilter(selectedTags.toSet(), untaggedSelected, query)

    private fun drawFriends(g: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val top = TOP
        g.panel(rightX0, top, rightX1, listBottom)

        if (store.friendCount == 0) {
            val cx = (rightX0 + rightX1) / 2
            val cy = (top + listBottom) / 2
            g.centeredText(font, "Run /fl to load your friend list", cx, cy - 4, Colors.MUTED)
            return
        }

        val friends = currentFilter().apply(store)
        val viewHeight = listBottom - top - 4
        rightBar.layout(rightX1 - 2 - ScrollBar.WIDTH, top + 2, rightX1 - 2, listBottom - 2, friends.size * ROW, viewHeight)
        if (friends.isEmpty()) {
            g.centeredText(font, "No friends match this filter", (rightX0 + rightX1) / 2, (top + listBottom) / 2 - 4, Colors.MUTED)
            return
        }

        val x0 = rightX0 + 2
        val x1 = rightX1 - 2 - if (rightBar.visible) ScrollBar.WIDTH + 2 else 0
        val nameX = x0 + 12
        val statusX = nameX + 110
        val tagsX = statusX + 46

        g.enableScissor(rightX0 + 1, top + 1, rightX1 - 1, listBottom - 1)
        var y = top + 2 - rightBar.scroll
        for (friend in friends) {
            if (y + ROW > top && y < listBottom) {
                val online = store.isOnline(friend)
                val hovered = mouseX in x0 until x1 && mouseY in y until y + ROW && mouseY in top until listBottom
                if (hovered) g.fill(x0, y, x1, y + ROW, Colors.HOVER)

                g.text(font, if (online) "●" else "○", x0 + 2, y + 2, if (online) Colors.ONLINE else Colors.OFFLINE, false)
                drawName(g, friend, nameX, y + 2, statusX - nameX - 4)
                g.text(font, if (online) "Online" else "Offline", statusX, y + 2, if (online) Colors.ONLINE else Colors.OFFLINE, false)
                var textX = tagsX
                if (friend.tags.isNotEmpty()) {
                    val tags = font.ellipsize(store.tagsOf(friend).joinToString(", ", "(", ")"), x1 - textX - 2)
                    g.text(font, tags, textX, y + 2, Colors.MUTED, false)
                    textX += font.width(tags) + 6
                }
                if (friend.note.isNotEmpty() && x1 - textX > 20) {
                    g.text(font, font.ellipsize(friend.note, x1 - textX - 2), textX, y + 2, Colors.NOTE, false)
                }

                val y0 = maxOf(y, top + 1)
                val y1 = minOf(y + ROW, listBottom - 1)
                if (y1 > y0) hitBoxes += HitBox(x0, y0, x1, y1) {
                    minecraft.gui.setScreen(TagEditorScreen(this, friend))
                }
            }
            y += ROW
        }
        g.disableScissor()
        rightBar.draw(g, mouseX, mouseY)
    }

    private fun drawName(g: GuiGraphicsExtractor, friend: Friend, x: Int, y: Int, maxWidth: Int) {
        val color = friend.color?.let(Colors::opaque) ?: Colors.TEXT
        var name = Component.literal(font.ellipsize(friend.name, maxWidth))
        if (friend.bestFriend) name = name.withStyle(ChatFormatting.BOLD)
        g.text(font, name, x, y, color, false)
    }

    private fun drawStatusBar(g: GuiGraphicsExtractor) {
        val shown = if (store.friendCount == 0) 0 else currentFilter().apply(store).size
        val updated = when (val last = store.lastListUpdate) {
            0L -> "never"
            else -> ago(System.currentTimeMillis() - last)
        }
        val text = "${store.onlineCount} online · $shown shown · cache updated $updated"
        g.text(font, text, PAD, height - BOTTOM_BAR + 2, Colors.MUTED, false)
    }

    private fun ago(millis: Long): String {
        val minutes = millis / 60_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 48 * 60 -> "${minutes / 60} h ago"
            else -> "${minutes / (24 * 60)} days ago"
        }
    }

    // --- Input ---

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        if (event.button() == RIGHT_BUTTON) {
            val hit = rightHitBoxes.lastOrNull { it.contains(event.x(), event.y()) } ?: return false
            hit.action()
            return true
        }
        if (event.button() != LEFT_BUTTON) return false
        if (leftBar.press(event.x(), event.y()) || rightBar.press(event.x(), event.y())) {
            search.isFocused = false
            return true
        }
        // Later boxes are drawn on top (star and delete over the row), so check them first.
        val hit = hitBoxes.lastOrNull { it.contains(event.x(), event.y()) } ?: return false
        search.isFocused = false
        hit.action()
        return true
    }

    override fun mouseDragged(event: MouseButtonEvent, dragX: Double, dragY: Double): Boolean {
        if (leftBar.dragging || rightBar.dragging) {
            leftBar.drag(event.y())
            rightBar.drag(event.y())
            return true
        }
        return super.mouseDragged(event, dragX, dragY)
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        leftBar.release()
        rightBar.release()
        return super.mouseReleased(event)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val step = (scrollY * ROW * 3).roundToInt()
        when {
            mouseY < TOP || mouseY > listBottom -> return false
            mouseX < leftX1 -> leftBar.scroll -= step
            mouseX >= rightX0 -> rightBar.scroll -= step
            else -> return false
        }
        return true
    }

    override fun isPauseScreen() = false
}
