package friendtags.chat

/** One friend line from a `/fl` page. */
data class FriendEntry(
    val name: String,
    val online: Boolean,
    val bestFriend: Boolean,
    /** Rank colour of the name as RGB, or null when the line had none. */
    val color: Int?,
)

/** A Hypixel message the mod reacts to. */
sealed interface FriendMessage {
    data class ListPage(val page: Int, val totalPages: Int, val friends: List<FriendEntry>) : FriendMessage
    data class Joined(val name: String) : FriendMessage
    data class Left(val name: String) : FriendMessage
    data class Added(val name: String) : FriendMessage
    /** Either you removed the friend or they removed you. */
    data class Removed(val name: String) : FriendMessage
}

/**
 * Recognises Hypixel's friend messages. Works on [StyledText] so it needs no
 * Minecraft classes and can be tested on plain log lines.
 */
object FriendMessageParser {
    private const val NAME = "[A-Za-z0-9_]{1,16}"
    // Hypixel sometimes puts a rank such as "[MVP+] " before a name.
    private const val RANK = "(?:\\[[^\\]]+] )?"

    private val PAGE_HEADER = Regex("""^(?:<< )?Friends \(Page (\d+) of (\d+)\)(?: >>)?$""")
    private val FRIEND_LINE = Regex("""^($NAME) (is .+)$""")
    private val JOIN_LEAVE = Regex("""^Friend > ($NAME) (joined|left)\.$""")
    private val YOU_REMOVED = Regex("""^You removed $RANK($NAME) from your friends list!$""")
    private val REMOVED_YOU = Regex("""^$RANK($NAME) removed you from their friends list!$""")
    private val ADDED = Regex("""^You are now friends with $RANK($NAME)$""")

    // Chat-stacking mods append " (2)", " (3)" ... to repeated messages.
    private val STACK_SUFFIX = Regex(""" \(\d+\)$""")

    fun parse(message: StyledText): FriendMessage? {
        val lines = message.lines()
            .map { trimLine(it) }
            .filter { it.text.isNotBlank() && !isSeparator(it.text) }
        if (lines.isEmpty()) return null

        parsePage(lines)?.let { return it }

        // The other messages are a single line, with or without separators around it.
        if (lines.size != 1) return null
        val line = lines[0].text

        JOIN_LEAVE.matchEntire(line)?.let {
            val name = it.groupValues[1]
            return if (it.groupValues[2] == "joined") FriendMessage.Joined(name) else FriendMessage.Left(name)
        }
        YOU_REMOVED.matchEntire(line)?.let { return FriendMessage.Removed(it.groupValues[1]) }
        REMOVED_YOU.matchEntire(line)?.let { return FriendMessage.Removed(it.groupValues[1]) }
        ADDED.matchEntire(line)?.let { return FriendMessage.Added(it.groupValues[1]) }
        return null
    }

    private fun parsePage(lines: List<StyledText>): FriendMessage.ListPage? {
        val header = PAGE_HEADER.matchEntire(lines[0].text) ?: return null
        val page = header.groupValues[1].toInt()
        val total = header.groupValues[2].toInt()

        val friends = lines.drop(1).mapNotNull { line ->
            val match = FRIEND_LINE.matchEntire(line.text) ?: return@mapNotNull null
            val name = match.groupValues[1]
            val status = match.groupValues[2]
            FriendEntry(
                name = name,
                // Anything but offline counts as online: Busy, Away and the location lines.
                online = status != "is currently offline",
                bestFriend = line.boldAt(0),
                color = line.colorAt(0),
            )
        }
        return FriendMessage.ListPage(page, total, friends)
    }

    /** The friend's name if [line] (one raw line of a `/fl` page) is a friend line, else null. */
    fun friendNameOnLine(line: StyledText): String? = FRIEND_LINE.matchEntire(trimLine(line).text)?.groupValues?.get(1)

    /** Removes surrounding spaces and a chat-stacking counter from one line. */
    private fun trimLine(line: StyledText): StyledText {
        var text = line.text
        val stack = STACK_SUFFIX.find(text)
        val end = stack?.range?.first ?: text.length
        text = text.substring(0, end)
        val start = text.indexOfFirst { !it.isWhitespace() }.takeIf { it >= 0 } ?: return line.substring(0, 0)
        val last = text.indexOfLast { !it.isWhitespace() } + 1
        return line.substring(start, last)
    }

    private fun isSeparator(text: String) = text.length >= 10 && text.all { it == '-' }
}
