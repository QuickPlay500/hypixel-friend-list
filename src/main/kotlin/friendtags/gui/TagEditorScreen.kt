package friendtags.gui

import friendtags.FriendTagsMod
import friendtags.data.Friend
import friendtags.data.Notes
import friendtags.data.TagNames
import net.minecraft.ChatFormatting
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/**
 * Edits one friend's tags and note. Tags: remove with the chip's ✕, add by typing or by
 * clicking an existing tag. The note is saved when the screen closes or on Enter.
 */
class TagEditorScreen(private val parent: Screen, private val friend: Friend) :
    Screen(Component.literal("Tags of ${friend.name}")) {

    private val store get() = FriendTagsMod.store
    private lateinit var input: EditBox
    private lateinit var noteBox: EditBox
    private val hitBoxes = mutableListOf<HitBox>()
    private var error: String? = null

    private val boxWidth = 280
    private val boxX0 get() = (width - boxWidth) / 2
    private val boxX1 get() = boxX0 + boxWidth
    private var boxY0 = 0
    private var boxY1 = 0

    private companion object {
        const val PAD = 8
        const val CHIP_HEIGHT = 12
        const val CHIP_GAP = 4
        const val MAX_SUGGESTIONS = 40
        const val NOTE_Y = 102
    }

    override fun init() {
        boxY0 = maxOf(10, height / 2 - 120)
        boxY1 = minOf(height - 10, height / 2 + 120)

        val inputY = boxY0 + 66
        input = EditBox(font, boxX0 + PAD + 30, inputY, boxWidth - PAD * 2 - 30 - 26, 18, Component.literal("Tag"))
        input.setMaxLength(TagNames.MAX_LENGTH)
        input.setResponder { error = null }
        addRenderableWidget(input)
        addRenderableWidget(
            Button.builder(Component.literal("+")) { addFromInput() }
                .bounds(boxX1 - PAD - 22, inputY - 1, 22, 20).build()
        )
        addRenderableWidget(
            Button.builder(Component.literal("Done")) { onClose() }
                .bounds(boxX1 - PAD - 60, boxY1 - PAD - 20, 60, 20).build()
        )
        // Keep unsaved text when the window is resized, which runs init() again.
        val noteText = if (::noteBox.isInitialized) noteBox.value else friend.note
        noteBox = EditBox(font, boxX0 + PAD + 30, boxY0 + NOTE_Y, boxWidth - PAD * 2 - 30, 18, Component.literal("Note"))
        noteBox.setMaxLength(Notes.MAX_LENGTH)
        noteBox.setValue(noteText)
        noteBox.moveCursorToStart(false)
        addRenderableWidget(noteBox)

        setInitialFocus(input)
    }

    override fun extractRenderState(guiGraphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        val g = guiGraphics
        hitBoxes.clear()
        g.panel(boxX0, boxY0, boxX1, boxY1)

        // Header: name and online state.
        val online = store.isOnline(friend)
        var name = Component.literal(friend.name)
        if (friend.bestFriend) name = name.withStyle(ChatFormatting.BOLD)
        g.text(font, name, boxX0 + PAD, boxY0 + PAD, friend.color?.let(Colors::opaque) ?: Colors.TEXT, false)
        val status = if (online) "● Online" else "○ Offline"
        g.text(font, status, boxX1 - PAD - font.width(status), boxY0 + PAD,
            if (online) Colors.ONLINE else Colors.OFFLINE, false)
        g.horizontalLine(boxX0 + 1, boxX1 - 2, boxY0 + PAD + 12, Colors.PANEL_BORDER)

        // Current tags.
        g.text(font, "Tags:", boxX0 + PAD, boxY0 + 30, Colors.MUTED, false)
        val tags = store.tagsOf(friend)
        if (tags.isEmpty()) {
            g.text(font, "none yet", boxX0 + PAD + 30, boxY0 + 30, Colors.DIM, false)
        } else {
            drawChips(g, tags, boxY0 + 28, boxY0 + 28 + 2 * (CHIP_HEIGHT + CHIP_GAP), mouseX, mouseY, "✕") {
                store.removeTag(friend, it)
            }
        }

        // Input row label and error.
        g.text(font, "Add:", boxX0 + PAD, boxY0 + 71, Colors.MUTED, false)
        error?.let { g.text(font, it, boxX0 + PAD, boxY0 + 88, Colors.DELETE, false) }

        // Note.
        g.text(font, "Note:", boxX0 + PAD, boxY0 + NOTE_Y + 5, Colors.MUTED, false)

        // Existing tags this friend does not have, filtered by what is typed.
        val typed = input.value.trim().lowercase()
        val suggestions = store.sortedTags()
            .filter { it !in friend.tags && (typed.isEmpty() || typed in it) }
            .take(MAX_SUGGESTIONS)
        val listTop = boxY0 + 128
        g.text(font, "Existing tags:", boxX0 + PAD, listTop, Colors.MUTED, false)
        if (suggestions.isEmpty()) {
            val hint = if (typed.isEmpty()) "no other tags yet" else "press Enter to create \"$typed\""
            g.text(font, hint, boxX0 + PAD, listTop + 14, Colors.DIM, false)
        } else {
            drawChips(g, suggestions, listTop + 12, boxY1 - PAD - 24, mouseX, mouseY, "+", prefix = true) {
                store.addTag(friend, it)
            }
        }

        super.extractRenderState(g, mouseX, mouseY, deltaTicks)
        // Placeholder, drawn after the text box so the box does not cover it.
        if (noteBox.value.isEmpty() && !noteBox.isFocused) {
            g.text(font, "e.g. met on jerry island", noteBox.x + 5, boxY0 + NOTE_Y + 5, Colors.DIM, false)
        }
    }

    /**
     * Draws tags as wrapped chips between [top] and [bottom]. Clicking a chip calls [onClick].
     * Chips that do not fit are left out.
     */
    private fun drawChips(
        g: GuiGraphicsExtractor,
        tags: List<String>,
        top: Int,
        bottom: Int,
        mouseX: Int,
        mouseY: Int,
        icon: String,
        prefix: Boolean = false,
        onClick: (String) -> Unit,
    ) {
        val left = boxX0 + PAD + if (prefix) 0 else 30
        val right = boxX1 - PAD
        var x = left
        var y = top
        for (tag in tags) {
            val label = if (prefix) "$icon $tag" else "$tag $icon"
            val w = minOf(font.width(label) + 8, right - left)
            if (x + w > right) {
                x = left
                y += CHIP_HEIGHT + CHIP_GAP
            }
            if (y + CHIP_HEIGHT > bottom) break
            val hovered = mouseX in x until x + w && mouseY in y until y + CHIP_HEIGHT
            g.fill(x, y, x + w, y + CHIP_HEIGHT, if (hovered) Colors.CHIP_HOVER else Colors.CHIP)
            val color = when {
                hovered && !prefix -> Colors.DELETE
                hovered -> Colors.ONLINE
                else -> Colors.TEXT
            }
            g.text(font, font.ellipsize(label, w - 8), x + 4, y + 2, color, false)
            hitBoxes += HitBox(x, y, x + w, y + CHIP_HEIGHT) { onClick(tag) }
            x += w + CHIP_GAP
        }
    }

    private fun addFromInput() {
        val raw = input.value
        if (raw.isBlank()) return
        val tag = TagNames.normalize(raw)
        if (tag == null) {
            error = TagNames.SHORT_RULES
            return
        }
        store.addTag(friend, tag)
        input.setValue("")
        error = null
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isConfirmation && input.isFocused) {
            addFromInput()
            return true
        }
        if (event.isConfirmation && noteBox.isFocused) {
            saveNote()
            noteBox.isFocused = false
            return true
        }
        return super.keyPressed(event)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (super.mouseClicked(event, doubleClick)) return true
        if (event.button() != LEFT_BUTTON) return false
        val hit = hitBoxes.firstOrNull { it.contains(event.x(), event.y()) } ?: return false
        hit.action()
        return true
    }

    private fun saveNote() = store.setNote(friend, noteBox.value)

    /** Called whenever this screen is left, whether by Done, Esc or opening another screen. */
    override fun removed() {
        saveNote()
        super.removed()
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun isPauseScreen() = false
}
