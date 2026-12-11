package friendtags

import friendtags.chat.FriendEntry
import friendtags.chat.FriendMessage
import friendtags.chat.FriendMessageParser
import friendtags.chat.StyledText
import friendtags.data.FriendFilter
import friendtags.data.FriendStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Messages copied from a real latest.log; "\n" separates lines within one chat message. */
class FriendMessageParserTest {
    private fun parse(text: String) = FriendMessageParser.parse(StyledText.fromLegacy(text))

    private val sep = "-----------------------------------------------------"

    private val page1 = "$sep\n                          §6Friends (Page 1 of 25) >>\n" +
        "§b§lPAS0V §eis currently §5Busy\n§6_CoolHoney_ §eis in SkyBlock - Dungeon Hub\n" +
        "§6Axdra §eis in SkyBlock - Private Island\n§bCaeer §eis in SkyBlock - Hub\n" +
        "§bDarkesnis §eis in SkyBlock - Private Island\n§bDerLiebeSandmann §eis in SkyBlock - The End\n" +
        "§bFawnelle §eis in SkyBlock - Golemforge\n§6Intel4 §eis in SkyBlock - Dungeon\n$sep"

    private val page3 = "$sep\n                       << §6Friends (Page 3 of 25) >>\n" +
        "§aUncMaxxing §eis in SkyBlock - Private Island\n§bunoriginalnames §eis in SkyBlock - Crystal Hollows\n" +
        "§6vai5k §eis currently §5Busy\n§bxeodox §eis in SkyBlock - Crimson Isle\n" +
        "§a§lAffencyber §cis currently offline\n§b§lalexg1002 §cis currently offline\n" +
        "§a§lcane_nuker §cis currently offline\n§b§lFradeadi §cis currently offline\n$sep"

    private val lastPage = "$sep\n                       << §6Friends (Page 25 of 25) \n" +
        "§aYonitizm §cis currently offline\n§bYSBM §cis currently offline\n§bYSoToxic §cis currently offline\n" +
        "§bZombigriefer §cis currently offline\n\n\n\n\n$sep"

    @Test
    fun `first page with best friend and busy`() {
        val page = assertIs<FriendMessage.ListPage>(parse(page1))
        assertEquals(1, page.page)
        assertEquals(25, page.totalPages)
        assertEquals(8, page.friends.size)
        assertEquals(FriendEntry("PAS0V", online = true, bestFriend = true, color = 0x55FFFF), page.friends[0])
        assertEquals(FriendEntry("_CoolHoney_", online = true, bestFriend = false, color = 0xFFAA00), page.friends[1])
        assertTrue(page.friends.all { it.online })
    }

    @Test
    fun `page with offline best friends`() {
        val page = assertIs<FriendMessage.ListPage>(parse(page3))
        assertEquals(3, page.page)
        assertEquals(listOf(true, true, true, true, false, false, false, false), page.friends.map { it.online })
        assertEquals(listOf(false, false, false, false, true, true, true, true), page.friends.map { it.bestFriend })
        assertEquals("cane_nuker", page.friends[6].name)
    }

    @Test
    fun `last page with padding`() {
        val page = assertIs<FriendMessage.ListPage>(parse(lastPage))
        assertEquals(25, page.page)
        assertEquals(listOf("Yonitizm", "YSBM", "YSoToxic", "Zombigriefer"), page.friends.map { it.name })
    }

    @Test
    fun `stacked duplicate page`() {
        val page = assertIs<FriendMessage.ListPage>(parse("$page3 (2)"))
        assertEquals(8, page.friends.size)
    }

    @Test
    fun `join and leave`() {
        assertEquals(FriendMessage.Joined("WheatWizard500"), parse("Friend > WheatWizard500 joined."))
        assertEquals(FriendMessage.Left("Intel4"), parse("Friend > Intel4 left."))
        assertEquals(FriendMessage.Joined("NicosGR"), parse("§aFriend > §r§bNicosGR §r§ejoined.§r"))
    }

    @Test
    fun `added and removed`() {
        assertEquals(FriendMessage.Removed("WheatWizard500"), parse("$sep\nYou removed WheatWizard500 from your friends list!\n$sep"))
        assertEquals(FriendMessage.Removed("WheatWizard500"), parse("$sep\nWheatWizard500 removed you from their friends list!\n$sep"))
        assertEquals(FriendMessage.Added("WheatWizard500"), parse("You are now friends with WheatWizard500"))
        assertEquals(FriendMessage.Added("WheatWizard500"), parse("You are now friends with WheatWizard500 (2)"))
        assertEquals(FriendMessage.Removed("Someone"), parse("You removed [MVP+] Someone from your friends list!"))
    }

    @Test
    fun `unrelated messages are ignored`() {
        assertNull(parse("You sent a friend request to WheatWizard500! They have 5 minutes to accept it!"))
        assertNull(parse("§m$sep\nFriend request from WheatWizard500\n[ACCEPT] - [DENY] - [BLOCK]\n§m$sep"))
        assertNull(parse("WheatWizard500 is now a best friend!"))
        assertNull(parse("[MVP+] Someone: Friend > Fake joined."))
        assertNull(parse("§b[MVP§a+§b] ReverbElite§f §6slid into the lobby!"))
        assertNull(parse(sep))
    }

    @Test
    fun `store sorts and filters`() {
        val store = FriendStore(null)
        store.applyListPage((assertIs<FriendMessage.ListPage>(parse(page3))).friends)
        store.applyListPage((assertIs<FriendMessage.ListPage>(parse(page1))).friends)
        store.setOnlineFromChat("Affencyber", true) // best friend comes online
        store.addTag(store.friend("axdra")!!, "f7")
        store.addTag(store.friend("Fradeadi")!!, "f7")
        store.addTag(store.friend("Caeer")!!, "kuudra")

        val all = FriendFilter().apply(store).map { it.name }
        // Online best friends, online, offline best friends, offline.
        assertEquals(listOf("Affencyber", "PAS0V"), all.take(2))
        assertEquals("Fradeadi", all.last())

        assertEquals(listOf("Axdra", "Fradeadi"), FriendFilter(tags = setOf("f7")).apply(store).map { it.name })
        assertEquals(listOf("Axdra", "Caeer", "Fradeadi"), FriendFilter(tags = setOf("f7", "kuudra")).apply(store).map { it.name })
        assertEquals(listOf("Fradeadi"), FriendFilter(tags = setOf("f7"), query = "fra").apply(store).map { it.name })
        assertEquals(listOf("Axdra", "Fradeadi"), FriendFilter(query = "f7").apply(store).map { it.name })

        store.removeFriend("FRADEADI")
        assertNull(store.friend("Fradeadi"))
        assertEquals(1, store.tagCount("f7"))
        store.deleteTag("f7")
        assertTrue(store.friend("Axdra")!!.tags.isEmpty())
    }
}
