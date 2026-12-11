package friendtags.gui

import friendtags.FriendTagsMod
import friendtags.data.TagNames
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.KeyEvent
import net.minecraft.network.chat.Component

/** Small dialog that creates an empty tag. */
class AddTagScreen(private val parent: Screen) : Screen(Component.literal("Add Tag")) {
    private lateinit var input: EditBox
    private var error: String? = null

    private val boxWidth = 220
    private val boxHeight = 84
    private val x0 get() = (width - boxWidth) / 2
    private val y0 get() = (height - boxHeight) / 2

    override fun init() {
        input = EditBox(font, x0 + 8, y0 + 22, boxWidth - 16, 18, Component.literal("Tag name"))
        input.setMaxLength(TagNames.MAX_LENGTH)
        input.setResponder { error = null }
        addRenderableWidget(input)
        addRenderableWidget(
            Button.builder(Component.literal("Create")) { create() }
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
        guiGraphics.text(font, "New tag", x0 + 8, y0 + 8, Colors.TEXT, false)
        error?.let { guiGraphics.text(font, font.ellipsize(it, boxWidth - 16), x0 + 8, y0 + 43, Colors.DELETE, false) }
        super.extractRenderState(guiGraphics, mouseX, mouseY, deltaTicks)
    }

    private fun create() {
        val tag = TagNames.normalize(input.value)
        when {
            tag == null -> error = TagNames.SHORT_RULES
            !FriendTagsMod.store.createTag(tag) -> error = "Tag \"$tag\" already exists."
            else -> onClose()
        }
    }

    override fun keyPressed(event: KeyEvent): Boolean {
        if (event.isConfirmation) {
            create()
            return true
        }
        return super.keyPressed(event)
    }

    override fun onClose() {
        minecraft.gui.setScreen(parent)
    }

    override fun isPauseScreen() = false
}
