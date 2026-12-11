package friendtags

import friendtags.chat.ChatHandler
import friendtags.data.FriendFilter
import friendtags.data.FriendStore
import friendtags.data.TagNames
import net.minecraft.network.chat.Component
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatRewriteTest {
    private val sep = "-----------------------------------------------------"
    private val page4 = "$sep\n                       << §6Friends (Page 4 of 25) >>\n" +
        "§b§lMrBigWallet §cis currently offline\n§b§lQ3ol §cis currently offline\n" +
        "§b§lStropendous §cis currently offline\n§7§lWheatWizard500 §cis currently offline\n" +
        "§b42Pixel §cis currently offline\n§b5h1h §cis currently offline\n" +
        "§b___Konoe___ §cis currently offline\n§a_blopp §cis currently offline\n$sep"

    @Test
    fun `tag names allow spaces and colons`() {
        assertEquals("f7 carry", TagNames.normalize("  F7   Carry "))
        assertEquals("m7: s+", TagNames.normalize("M7: S+"))
        assertEquals("über", TagNames.normalize("Über"))
        assertNull(TagNames.normalize("a, b"))
        assertNull(TagNames.normalize("   "))
    }

    @Test
    fun `fl page gets tags and notes on each line`() {
        val store = FriendStore(null)
        val handler = ChatHandler(store)
        handler.onGameMessage(Component.literal(page4), false) // fill the cache
        store.addTag(store.friend("Q3ol")!!, "f7")
        store.addTag(store.friend("Q3ol")!!, "kuudra t5")
        store.setNote(store.friend("_blopp")!!, "random nice dude i met on jerry island and some more text here")

        val result = handler.onGameMessage(Component.literal(page4), false).string.split("\n")
        val original = page4.split("\n")
        assertEquals(original.size, result.size, "each friend must stay on its own line")
        assertEquals("§b§lQ3ol §cis currently offline (f7, kuudra t5)", result[3])
        assertTrue(result[9].startsWith("§a_blopp §cis currently offline random nice dude"))
        assertTrue(result[9].endsWith("..."))
        // Lines without tags or notes are unchanged.
        assertEquals(original[2], result[2])
        assertEquals(original[8], result[8])
        assertEquals(sep, result.last().replace(Regex("§."), ""))
    }

    @Test
    fun `split pieces keep their colour codes`() {
        val store = FriendStore(null)
        val handler = ChatHandler(store)
        handler.onGameMessage(Component.literal(page4), false)
        store.addTag(store.friend("MrBigWallet")!!, "f7")

        val pieces = mutableListOf<String>()
        handler.onGameMessage(Component.literal(page4), false).visit({ text -> pieces += text; java.util.Optional.empty<Unit>() })
        // The piece after the inserted suffix starts the next line with the red code still active.
        val after = pieces[pieces.indexOf(" (f7)") + 1]
        assertTrue(after.startsWith("\n§c§b§lQ3ol"), after)
    }

    @Test
    fun `join message gets tags and note`() {
        val store = FriendStore(null)
        val handler = ChatHandler(store)
        handler.onGameMessage(Component.literal("Friend > Intel4 joined."), false)
        store.addTag(store.friend("Intel4")!!, "f7")
        store.setNote(store.friend("Intel4")!!, "carries")
        assertEquals("Friend > Intel4 left. (f7) carries", handler.onGameMessage(Component.literal("Friend > Intel4 left."), false).string)
    }

    @Test
    fun `rename moves tag and merges`() {
        val store = FriendStore(null)
        ChatHandler(store).onGameMessage(Component.literal(page4), false)
        store.addTag(store.friend("Q3ol")!!, "f7")
        store.addTag(store.friend("5h1h")!!, "f7")
        store.addTag(store.friend("5h1h")!!, "floor 7")
        store.toggleStar("f7")
        store.renameTag("f7", "floor 7")
        assertEquals(setOf("floor 7"), store.allTags)
        assertTrue(store.isStarred("floor 7"))
        assertEquals(setOf("floor 7"), store.friend("Q3ol")!!.tags)
        assertEquals(setOf("floor 7"), store.friend("5h1h")!!.tags)
        assertEquals(2, store.tagCount("floor 7"))
    }

    @Test
    fun `search finds notes but notes are not tags`() {
        val store = FriendStore(null)
        val handler = ChatHandler(store)
        handler.onGameMessage(Component.literal(page4), false)
        store.setNote(store.friend("Q3ol")!!, "random nice dude i met on jerry island")
        assertEquals(listOf("Q3ol"), FriendFilter(query = "Jerry").apply(store).map { it.name })
        assertTrue(store.allTags.isEmpty())
    }
}
