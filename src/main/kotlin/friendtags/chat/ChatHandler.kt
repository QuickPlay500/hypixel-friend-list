package friendtags.chat

import friendtags.data.FriendStore
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import java.util.Optional

/**
 * Reads incoming Hypixel messages, updates the friend cache and adds tags and notes
 * to join, leave and `/fl` messages. Only reads chat: it never sends anything.
 */
class ChatHandler(private val store: FriendStore) {

    /** Called for every game (system) message. Returns the message to show. */
    fun onGameMessage(message: Component, overlay: Boolean): Component {
        if (overlay) return message
        val styled = toStyledText(message)
        val parsed = FriendMessageParser.parse(styled) ?: return message

        return when (parsed) {
            is FriendMessage.ListPage -> {
                store.applyListPage(parsed.friends)
                withListSuffixes(message, styled)
            }
            is FriendMessage.Joined -> {
                store.setOnlineFromChat(parsed.name, true)
                withSuffix(message, parsed.name)
            }
            is FriendMessage.Left -> {
                store.setOnlineFromChat(parsed.name, false)
                withSuffix(message, parsed.name)
            }
            is FriendMessage.Added -> {
                store.setOnlineFromChat(parsed.name, true)
                message
            }
            is FriendMessage.Removed -> {
                store.removeFriend(parsed.name)
                message
            }
        }
    }

    /** Appends " (tag1, tag2) note" when the friend has tags or a note. */
    private fun withSuffix(message: Component, name: String): Component {
        val friend = store.friend(name) ?: return message
        val suffix = FriendSuffix.build(store, friend) ?: return message
        return Component.empty().append(message).append(suffix)
    }

    /**
     * Adds tags and notes to the end of each friend line of a `/fl` page.
     * The page is one message with "\n" between lines, so the message is rebuilt piece by
     * piece and the suffix is inserted before the line break that ends a friend line.
     * Every original piece keeps its style.
     */
    private fun withListSuffixes(message: Component, styled: StyledText): Component {
        val suffixes = styled.lines().map { line ->
            FriendMessageParser.friendNameOnLine(line)
                ?.let(store::friend)
                ?.let { FriendSuffix.build(store, it, shortNote = true) }
        }
        if (suffixes.all { it == null }) return message

        val result = Component.empty()
        var line = 0
        message.visit({ style: Style, text: String ->
            var rest = text
            var index = 0
            while (index < rest.length) {
                if (rest[index] != '\n') {
                    index++
                    continue
                }
                val suffix = suffixes.getOrNull(line++)
                if (suffix == null) {
                    index++
                    continue
                }
                val before = rest.substring(0, index)
                appendPiece(result, before, style)
                result.append(suffix)
                // Legacy codes only apply within one piece, so carry the active ones over.
                val carry = activeLegacyCodes(before)
                rest = "\n" + carry + rest.substring(index + 1)
                index = 1 + carry.length
            }
            appendPiece(result, rest, style)
            Optional.empty<Unit>()
        }, Style.EMPTY)
        suffixes.getOrNull(line)?.let(result::append)
        return result
    }

    private fun appendPiece(result: MutableComponent, text: String, style: Style) {
        if (text.isNotEmpty()) result.append(Component.literal(text).setStyle(style))
    }

    /** The colour and format codes in effect at the end of [text], e.g. "§b§l". */
    private fun activeLegacyCodes(text: String): String {
        val codes = StringBuilder()
        var i = 0
        while (i < text.length - 1) {
            if (text[i] == StyledText.SECTION) {
                val code = text[i + 1].lowercaseChar()
                when (code) {
                    'r' -> codes.setLength(0)
                    in StyledText.LEGACY_COLORS -> {
                        codes.setLength(0)
                        codes.append(StyledText.SECTION).append(code)
                    }
                    in 'k'..'o' -> codes.append(StyledText.SECTION).append(code)
                }
                i += 2
            } else {
                i++
            }
        }
        return codes.toString()
    }

    companion object {
        fun toStyledText(message: Component): StyledText {
            val builder = StyledText.Builder()
            message.visit({ style: Style, text: String ->
                builder.append(text, style.color?.value, style.isBold)
                Optional.empty<Unit>()
            }, Style.EMPTY)
            return builder.build()
        }
    }
}
