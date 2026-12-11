package friendtags.data

import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import friendtags.chat.FriendEntry
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** A cached friend. Names are matched without regard to case. */
class Friend(
    var name: String = "",
    var bestFriend: Boolean = false,
    /** Rank colour from the last `/fl` page, as RGB. */
    var color: Int? = null,
    var tags: MutableSet<String> = linkedSetOf(),
    /** Free text; empty when there is none. */
    var note: String = "",
)

/** What is written to disk. Online state is not saved: everyone starts offline. */
private class SaveData(
    var friends: MutableList<Friend> = mutableListOf(),
    var tags: MutableList<String> = mutableListOf(),
    var starredTags: MutableList<String> = mutableListOf(),
    var lastListUpdate: Long = 0,
)

/**
 * Friend cache and tags. All calls happen on the client thread.
 */
class FriendStore(private val file: Path?) {
    private val log = LoggerFactory.getLogger("friendtags")
    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val friends = linkedMapOf<String, Friend>()
    private val tags = sortedSetOf<String>()
    private val starred = mutableSetOf<String>()
    private val online = mutableSetOf<String>()

    /** When a `/fl` page was last read, in epoch millis; 0 if never. */
    var lastListUpdate: Long = 0
        private set

    /** Incremented on every change, so screens know when to refresh. */
    var revision: Int = 0
        private set

    val allFriends: Collection<Friend> get() = friends.values
    val allTags: Set<String> get() = tags
    val friendCount: Int get() = friends.size
    val onlineCount: Int get() = friends.keys.count { it in online }

    fun friend(name: String): Friend? = friends[key(name)]
    fun isOnline(friend: Friend): Boolean = key(friend.name) in online
    fun isStarred(tag: String): Boolean = tag in starred
    fun tagExists(tag: String): Boolean = tag in tags
    fun tagCount(tag: String): Int = friends.values.count { tag in it.tags }

    // --- Changes from chat ---

    fun applyListPage(entries: List<FriendEntry>, now: Long = System.currentTimeMillis()) {
        for (entry in entries) {
            val friend = upsert(entry.name)
            friend.bestFriend = entry.bestFriend
            if (entry.color != null) friend.color = entry.color
            setOnline(entry.name, entry.online)
        }
        lastListUpdate = now
        changed()
    }

    /** A join, leave or new friend message. Unknown names are added as friends. */
    fun setOnlineFromChat(name: String, isOnline: Boolean) {
        upsert(name)
        setOnline(name, isOnline)
        changed()
    }

    fun removeFriend(name: String) {
        if (friends.remove(key(name)) != null) {
            online.remove(key(name))
            changed()
        }
    }

    fun markAllOffline() {
        if (online.isEmpty()) return
        online.clear()
        revision++
    }

    // --- Tags ---

    fun createTag(tag: String): Boolean {
        if (!tags.add(tag)) return false
        changed()
        return true
    }

    /** Deletes [tag] and removes it from every friend. */
    fun deleteTag(tag: String): Boolean {
        if (!tags.remove(tag)) return false
        starred.remove(tag)
        friends.values.forEach { it.tags.remove(tag) }
        changed()
        return true
    }

    /**
     * Renames [from] to [to] for every friend. If [to] already exists the two tags are merged,
     * and the result is a favourite if either one was. False if [from] does not exist.
     */
    fun renameTag(from: String, to: String): Boolean {
        if (from !in tags) return false
        if (from == to) return true
        tags.remove(from)
        tags.add(to)
        if (starred.remove(from)) starred.add(to)
        for (friend in friends.values) {
            if (!friend.tags.remove(from)) continue
            friend.tags.add(to)
        }
        changed()
        return true
    }

    fun toggleStar(tag: String): Boolean {
        if (tag !in tags) return false
        if (!starred.add(tag)) starred.remove(tag)
        changed()
        return tag in starred
    }

    /** Gives [friend] the tag, creating the tag if needed. False if they already had it. */
    fun addTag(friend: Friend, tag: String): Boolean {
        val created = tags.add(tag)
        val added = friend.tags.add(tag)
        if (created || added) changed()
        return added
    }

    fun removeTag(friend: Friend, tag: String): Boolean {
        if (!friend.tags.remove(tag)) return false
        changed()
        return true
    }

    /** Sets the note of [friend]; blank removes it. */
    fun setNote(friend: Friend, note: String) {
        val cleaned = Notes.clean(note)
        if (cleaned == friend.note) return
        friend.note = cleaned
        changed()
    }

    /** Tags ordered for display: favourites first, then the rest, each alphabetical. */
    fun sortedTags(): List<String> = tags.sortedWith(compareBy({ it !in starred }, { it }))

    /** Tags of [friend] in display order. */
    fun tagsOf(friend: Friend): List<String> = friend.tags.sortedWith(compareBy({ it !in starred }, { it }))

    // --- Persistence ---

    fun load() {
        if (file == null || !Files.exists(file)) return
        try {
            val data = Files.newBufferedReader(file).use { gson.fromJson(it, SaveData::class.java) } ?: return
            friends.clear()
            tags.clear()
            starred.clear()
            for (friend in data.friends.orEmpty()) {
                if (friend.name.isBlank()) continue
                @Suppress("SENSELESS_COMPARISON") // Gson can leave fields null.
                if (friend.tags == null) friend.tags = linkedSetOf()
                friend.tags = friend.tags.mapNotNull { TagNames.normalize(it) }.toCollection(linkedSetOf())
                @Suppress("SENSELESS_COMPARISON")
                if (friend.note == null) friend.note = ""
                friends[key(friend.name)] = friend
                tags.addAll(friend.tags)
            }
            data.tags.orEmpty().mapNotNullTo(tags) { TagNames.normalize(it) }
            data.starredTags.orEmpty().mapNotNull { TagNames.normalize(it) }.filterTo(starred) { it in tags }
            lastListUpdate = data.lastListUpdate
            revision++
        } catch (e: Exception) {
            when (e) {
                is JsonParseException, is java.io.IOException -> log.error("Could not read {}", file, e)
                else -> throw e
            }
        }
    }

    fun save() {
        if (file == null) return
        val data = SaveData(
            friends = friends.values.toMutableList(),
            tags = tags.toMutableList(),
            starredTags = starred.sorted().toMutableList(),
            lastListUpdate = lastListUpdate,
        )
        try {
            Files.createDirectories(file.parent)
            val temp = file.resolveSibling("${file.fileName}.tmp")
            Files.newBufferedWriter(temp).use { gson.toJson(data, it) }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.io.IOException) {
            log.error("Could not write {}", file, e)
        }
    }

    private fun upsert(name: String): Friend =
        friends.getOrPut(key(name)) { Friend(name = name) }.also { it.name = name }

    private fun setOnline(name: String, isOnline: Boolean) {
        if (isOnline) online.add(key(name)) else online.remove(key(name))
    }

    private fun changed() {
        revision++
        save()
    }

    private fun key(name: String) = name.lowercase()
}
