package friendtags.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionProvider
import friendtags.FriendTagsMod
import friendtags.chat.FriendSuffix
import friendtags.data.Friend
import friendtags.data.FriendFilter
import friendtags.data.TagNames
import friendtags.gui.FriendTagsScreen
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.TextColor

/**
 * `/ftag` client command. Client commands are handled locally and never reach the server.
 */
object FtagCommand {
    private val store get() = FriendTagsMod.store

    private val friendSuggestions = SuggestionProvider<FabricClientCommandSource> { _, builder ->
        val prefix = builder.remainingLowerCase
        store.allFriends.map { it.name }.filter { it.lowercase().startsWith(prefix) }.sorted().forEach(builder::suggest)
        builder.buildFuture()
    }

    private val tagSuggestions = SuggestionProvider<FabricClientCommandSource> { _, builder ->
        val prefix = builder.remainingLowerCase
        store.sortedTags().filter { it.startsWith(prefix) }.forEach(builder::suggest)
        builder.buildFuture()
    }

    /** For `/ftag remove <player> <tag>`: only that friend's tags. */
    private val friendTagSuggestions = SuggestionProvider<FabricClientCommandSource> { ctx, builder ->
        val friend = store.friend(StringArgumentType.getString(ctx, "player"))
        val prefix = builder.remainingLowerCase
        friend?.let { store.tagsOf(it) }.orEmpty().filter { it.startsWith(prefix) }.forEach(builder::suggest)
        builder.buildFuture()
    }

    fun register(dispatcher: CommandDispatcher<FabricClientCommandSource>) {
        val player = { argument("player", StringArgumentType.word()).suggests(friendSuggestions) }
        // Tags may contain spaces, so a tag is always the rest of the command.
        val tag = { argument("tag", StringArgumentType.greedyString()).suggests(tagSuggestions) }

        dispatcher.register(
            literal("ftag")
                .executes { openGui() }
                .then(literal("help").executes { help(it) })
                .then(literal("add").then(player().then(tag().executes { add(it) })))
                .then(
                    literal("remove").then(
                        player().then(
                            argument("tag", StringArgumentType.greedyString()).suggests(friendTagSuggestions)
                                .executes { remove(it) })
                    )
                )
                .then(
                    literal("list")
                        .executes { listTags(it) }
                        .then(player().executes { listPlayer(it) })
                )
                .then(
                    literal("search")
                        .executes { search(it, "") }
                        .then(argument("query", StringArgumentType.greedyString())
                            .executes { search(it, StringArgumentType.getString(it, "query")) })
                )
                .then(literal("create").then(argument("tag", StringArgumentType.greedyString()).executes { create(it) }))
                .then(literal("delete").then(tag().executes { delete(it) }))
                .then(literal("confirm").executes { confirmDelete(it) })
                .then(literal("star").then(tag().executes { star(it) }))
                .then(
                    literal("note").then(
                        player()
                            .executes { showNote(it) }
                            .then(argument("text", StringArgumentType.greedyString()).executes { setNote(it) })
                    )
                )
                .then(literal("clearnote").then(player().executes { clearNote(it) }))
        )
    }

    /** A delete of a tag that friends still have, waiting for `/ftag confirm`. */
    private var pendingDelete: Pair<String, Long>? = null
    private const val CONFIRM_MILLIS = 30_000L

    private fun openGui(): Int {
        FriendTagsMod.openScreenNextTick(FriendTagsScreen())
        return 1
    }

    private fun help(ctx: Ctx): Int {
        listOf(
            "/ftag" to "open the GUI",
            "/ftag add <player> <tag>" to "give a friend a tag",
            "/ftag remove <player> <tag>" to "remove a tag from a friend",
            "/ftag list [player]" to "show all tags, or one friend's tags",
            "/ftag search <query>" to "find friends by name, tag or note",
            "/ftag create <tag>" to "create an empty tag",
            "/ftag delete <tag>" to "delete a tag",
            "/ftag confirm" to "confirm deleting a tag friends still have",
            "/ftag star <tag>" to "mark or unmark a tag as favourite",
            "/ftag note <player> [text]" to "show or set a friend's note",
            "/ftag clearnote <player>" to "remove a friend's note",
        ).forEach { (usage, text) ->
            ctx.source.sendFeedback(
                Component.literal(usage).withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(" - $text").withStyle(ChatFormatting.GRAY))
            )
        }
        return 1
    }

    private fun add(ctx: Ctx): Int {
        val friend = friendArg(ctx) ?: return 0
        val tag = tagArg(ctx) ?: return 0
        if (store.addTag(friend, tag)) ok(ctx, "Tagged ${friend.name} with \"$tag\".")
        else ok(ctx, "${friend.name} already has \"$tag\".")
        return 1
    }

    private fun remove(ctx: Ctx): Int {
        val friend = friendArg(ctx) ?: return 0
        val tag = TagNames.normalize(StringArgumentType.getString(ctx, "tag")) ?: return error(ctx, TagNames.RULES)
        return if (store.removeTag(friend, tag)) {
            ok(ctx, "Removed \"$tag\" from ${friend.name}.")
            1
        } else error(ctx, "${friend.name} does not have \"$tag\".")
    }

    private fun listTags(ctx: Ctx): Int {
        val tags = store.sortedTags()
        if (tags.isEmpty()) return ok(ctx, "No tags yet. Create one with /ftag create <tag>.")
        val line = prefix().append(Component.literal("Tags: ").withStyle(ChatFormatting.GRAY))
        tags.forEachIndexed { i, tag ->
            if (i > 0) line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY))
            val star = if (store.isStarred(tag)) "★" else ""
            line.append(Component.literal("$star$tag").withStyle(ChatFormatting.WHITE))
            line.append(Component.literal(" (${store.tagCount(tag)})").withStyle(ChatFormatting.DARK_GRAY))
        }
        ctx.source.sendFeedback(line)
        return 1
    }

    private fun listPlayer(ctx: Ctx): Int {
        val friend = friendArg(ctx) ?: return 0
        val line = prefix().append(friendName(friend))
        line.append(FriendSuffix.build(store, friend) ?: Component.literal(" has no tags or note.").withStyle(ChatFormatting.GRAY))
        ctx.source.sendFeedback(line)
        return 1
    }

    private fun search(ctx: Ctx, query: String): Int {
        if (store.friendCount == 0) return error(ctx, "No friends cached yet. Run /fl to load your friend list.")
        val result = FriendFilter(query = query).apply(store)
        if (result.isEmpty()) return ok(ctx, "No friends match \"$query\".")
        ok(ctx, "${result.size} friend(s) match${if (query.isBlank()) "" else " \"$query\""}:")
        result.take(MAX_SEARCH_LINES).forEach { friend ->
            val dot = if (store.isOnline(friend)) {
                Component.literal("● ").withStyle(ChatFormatting.GREEN)
            } else {
                Component.literal("○ ").withStyle(ChatFormatting.DARK_GRAY)
            }
            ctx.source.sendFeedback(
                Component.literal("  ").append(dot).append(friendName(friend))
                    .append(FriendSuffix.build(store, friend, shortNote = true) ?: Component.empty())
            )
        }
        if (result.size > MAX_SEARCH_LINES) ok(ctx, "...and ${result.size - MAX_SEARCH_LINES} more. Open /ftag to see all.")
        return 1
    }

    private fun create(ctx: Ctx): Int {
        val tag = tagArg(ctx) ?: return 0
        return if (store.createTag(tag)) ok(ctx, "Created tag \"$tag\".") else error(ctx, "Tag \"$tag\" already exists.")
    }

    private fun delete(ctx: Ctx): Int {
        val tag = TagNames.normalize(StringArgumentType.getString(ctx, "tag")) ?: return error(ctx, TagNames.RULES)
        if (!store.tagExists(tag)) return error(ctx, "Tag \"$tag\" does not exist.")
        val count = store.tagCount(tag)
        if (count == 0) {
            store.deleteTag(tag)
            return ok(ctx, "Deleted tag \"$tag\".")
        }
        pendingDelete = tag to System.currentTimeMillis()
        return ok(ctx, "$count friend(s) have \"$tag\". Run /ftag confirm within 30 seconds to delete it from all of them.")
    }

    private fun confirmDelete(ctx: Ctx): Int {
        val (tag, time) = pendingDelete ?: return error(ctx, "Nothing to confirm.")
        pendingDelete = null
        if (System.currentTimeMillis() - time > CONFIRM_MILLIS) return error(ctx, "Too late. Run /ftag delete $tag again.")
        if (!store.deleteTag(tag)) return error(ctx, "Tag \"$tag\" does not exist anymore.")
        return ok(ctx, "Deleted tag \"$tag\".")
    }

    private fun showNote(ctx: Ctx): Int {
        val friend = friendArg(ctx) ?: return 0
        return if (friend.note.isEmpty()) ok(ctx, "${friend.name} has no note.")
        else ok(ctx, "Note for ${friend.name}: ${friend.note}")
    }

    private fun setNote(ctx: Ctx): Int {
        val friend = friendArg(ctx) ?: return 0
        store.setNote(friend, StringArgumentType.getString(ctx, "text"))
        return if (friend.note.isEmpty()) ok(ctx, "Removed the note of ${friend.name}.")
        else ok(ctx, "Saved the note for ${friend.name}.")
    }

    private fun clearNote(ctx: Ctx): Int {
        val friend = friendArg(ctx) ?: return 0
        store.setNote(friend, "")
        return ok(ctx, "Removed the note of ${friend.name}.")
    }

    private fun star(ctx: Ctx): Int {
        val tag = TagNames.normalize(StringArgumentType.getString(ctx, "tag")) ?: return error(ctx, TagNames.RULES)
        if (!store.tagExists(tag)) return error(ctx, "Tag \"$tag\" does not exist.")
        val starred = store.toggleStar(tag)
        return ok(ctx, if (starred) "\"$tag\" is now a favourite." else "\"$tag\" is no longer a favourite.")
    }

    // --- Helpers ---

    private fun friendArg(ctx: Ctx): Friend? {
        val name = StringArgumentType.getString(ctx, "player")
        val friend = store.friend(name)
        if (friend == null) {
            error(ctx, "$name is not in your cached friend list. Open /fl to refresh it.")
        }
        return friend
    }

    private fun tagArg(ctx: Ctx): String? {
        val tag = TagNames.normalize(StringArgumentType.getString(ctx, "tag"))
        if (tag == null) error(ctx, TagNames.RULES)
        return tag
    }

    private fun friendName(friend: Friend): MutableComponent {
        val name = Component.literal(friend.name)
        friend.color?.let { name.withStyle { s -> s.withColor(TextColor.fromRgb(it)) } }
        if (friend.bestFriend) name.withStyle(ChatFormatting.BOLD)
        return name
    }

    private fun prefix(): MutableComponent = Component.literal("[FriendTags] ").withStyle(ChatFormatting.AQUA)

    private fun ok(ctx: Ctx, text: String): Int {
        ctx.source.sendFeedback(prefix().append(Component.literal(text).withStyle(ChatFormatting.GRAY)))
        return 1
    }

    private fun error(ctx: Ctx, text: String): Int {
        ctx.source.sendFeedback(prefix().append(Component.literal(text).withStyle(ChatFormatting.RED)))
        return 0
    }

    private const val MAX_SEARCH_LINES = 20
}

private typealias Ctx = CommandContext<FabricClientCommandSource>
