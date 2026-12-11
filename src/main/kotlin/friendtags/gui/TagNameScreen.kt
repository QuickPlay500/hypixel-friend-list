package friendtags.gui

import friendtags.FriendTagsMod
import friendtags.data.TagNames
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component

/**
 * Small dialog asking for a tag name, used to create and to rename tags.
 *
 * @param onSubmit receives the normalized tag name; returns an error to show, or null when done.
 */
class TagNameScreen(
    private val parent: Screen,
    private val heading: String,
    private val confirmLabel: String,
    private val initial: String = "",
    private val onSubmit: (String) -> String?,
) : Screen(Component.literal(heading)) {
    private lateinit var input: EditBox
    private var error: String? = null

    private val boxWidth = 220
    private val boxHeight = 84
    private val x0 get() = (width - boxWidth) / 2
    private val y0 get() = (height - boxHeight) / 2

    override fun init() {
        val text = if (::input.isInitialized) input.value else initial
        input = EditBox(font, x0 + 8, y0 + 22, boxWidth - 16, 18, Component.literal("Tag name"))
        input.setMaxLength(TagNames.MAX_LENGTH)
        input.setValue(text)
        input.setResponder { error = null }
        addRenderableWidget(input)
        addRenderableWidget(
            Button.builder(Component.literal(confirmLabel)) { submit() }
                .bounds(x0 + 8, y0 + boxHeight - 28, (boxWidth - 20) / 2, 20).build()
        )
        addRenderableWidget(
            Button.builder(Component.literal("Cancel")) { onClose() }
                .bounds(x0 + boxWidth / 2 + 2, y0 + boxHeight - 28, (boxWidth - 20) / 2, 20).build()
        )
        setInitialFocus(input)
    }

    override fun extractRenderState(guiGraphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, deltaTicks: Float) {
        guiGraphics.panel(x0, y0, x0 + boxWidth, y0 + boxHeight)
        guiGraphics.text(font, font.ellipsize(heading, boxWidth - 16), x0 + 8, y0 + 8, Colors.TEXT, false)
        error?.let { guiGraphics.text(font, font.ellipsize(it, boxWidth - 16), x0 + 8, y0 + 43, Colors.DELETE, false) }
        super.extractRenderState(guiGraphics, mouseX, mouseY, deltaTicks)
    }

    private fun submit() {
        val tag = TagNames.normalize(input.value)
        if (tag == null) {
            error = TagNames.SHORT_RULES
            return
        }
        error = onSubmit(tag)
        if (error == null) onClose()
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isConfirmation) {
            submit()
            return true
        }
        return super.keyPressed(event)
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun isPauseScreen() = false

    companion object {
        private val store get() = FriendTagsMod.store

        fun create(parent: Screen) = TagNameScreen(parent, "New tag", "Create") { tag ->
            if (store.createTag(tag)) null else "Tag \"$tag\" already exists."
        }
    }
}
