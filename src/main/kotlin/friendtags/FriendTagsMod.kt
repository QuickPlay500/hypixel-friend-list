package friendtags

import com.mojang.blaze3d.platform.InputConstants
import friendtags.chat.ChatHandler
import friendtags.command.FtagCommand
import friendtags.data.FriendStore
import friendtags.gui.FriendTagsScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.resources.Identifier

object FriendTagsMod : ClientModInitializer {
    const val MOD_ID = "friendtags"

    val store = FriendStore(FabricLoader.getInstance().configDir.resolve("$MOD_ID.json"))

    private val category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, MOD_ID))

    // Unbound by default; set it in Options > Controls.
    private val openKey = KeyMapping("key.$MOD_ID.open", InputConstants.UNKNOWN.value, category)

    /** A screen to open on the next tick, so it is not closed by the chat screen a command ran from. */
    private var pendingScreen: Screen? = null

    override fun onInitializeClient() {
        store.load()

        val chat = ChatHandler(store)
        ClientReceiveMessageEvents.MODIFY_GAME.register(chat::onGameMessage)

        // The mod cannot see join and leave messages while you are away, so start over.
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> store.markAllOffline() }

        KeyMappingHelper.registerKeyMapping(openKey)
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            pendingScreen?.let {
                pendingScreen = null
                client.gui.setScreen(it)
            }
            while (openKey.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(FriendTagsScreen())
            }
        }

        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ -> FtagCommand.register(dispatcher) }
    }

    fun openScreenNextTick(screen: Screen) {
        pendingScreen = screen
    }

    val client: Minecraft get() = Minecraft.getInstance()
}
