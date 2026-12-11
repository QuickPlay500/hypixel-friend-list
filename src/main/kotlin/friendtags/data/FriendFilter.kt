package friendtags.data

/**
 * The friend list filter shared by the GUI and `/ftag search`.
 *
 * @param tags friends with any of these tags match; empty means no tag filter.
 * @param untagged when true, friends without tags also match.
 * @param query must appear in the friend's name, one of their tags or their note.
 */
data class FriendFilter(
    val tags: Set<String> = emptySet(),
    val untagged: Boolean = false,
    val query: String = "",
) {
    val hasTagFilter: Boolean get() = tags.isNotEmpty() || untagged

    fun matches(friend: Friend): Boolean {
        if (hasTagFilter) {
            val byTag = friend.tags.any { it in tags }
            val byUntagged = untagged && friend.tags.isEmpty()
            if (!byTag && !byUntagged) return false
        }
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return q in friend.name.lowercase() || friend.tags.any { q in it } || q in friend.note.lowercase()
    }

    /** Matching friends: online best friends, online, offline best friends, offline; then by name. */
    fun apply(store: FriendStore): List<Friend> =
        store.allFriends.filter(::matches).sortedWith(
            compareBy<Friend>({ !store.isOnline(it) }, { !it.bestFriend }, { it.name.lowercase() })
        )
}
