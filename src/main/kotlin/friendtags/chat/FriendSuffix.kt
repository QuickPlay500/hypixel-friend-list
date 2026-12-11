package friendtags.chat

import friendtags.data.Friend
import friendtags.data.FriendStore
import friendtags.data.Notes
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.HoverEvent
import net.minecraft.network.chat.MutableComponent

/** Builds the " (tag1, tag2) note" text shown after a friend's name in chat. */
object FriendSuffix {
    /**
     * @param shortNote shorten long notes and show the full note on hover, to keep a line short.
     * @return null when the friend has neither tags nor a note.
     */
    fun build(store: FriendStore, friend: Friend, shortNote: Boolean = false): MutableComponent? {
        if (friend.tags.isEmpty() && friend.note.isEmpty()) return null
        val suffix = Component.empty()
        if (friend.tags.isNotEmpty()) {
            val tags = store.tagsOf(friend).joinToString(", ", prefix = " (", postfix = ")")
            suffix.append(Component.literal(tags).withStyle(ChatFormatting.GRAY))
        }
        if (friend.note.isNotEmpty()) {
            val shown = if (shortNote) Notes.preview(friend.note) else friend.note
            val note = Component.literal(" $shown").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC)
            if (shown != friend.note) {
                note.withStyle { it.withHoverEvent(HoverEvent.ShowText(Component.literal(friend.note))) }
            }
            suffix.append(note)
        }
        return suffix
    }
}
