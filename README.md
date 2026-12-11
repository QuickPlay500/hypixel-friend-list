# Hypixel Friendlist

A client-side Fabric mod for Minecraft 26.3 that lets you tag your Hypixel friends, give them notes and filter your friend list.

## Requirements

- Minecraft 26.3 with Fabric Loader
- [Fabric API](https://modrinth.com/mod/fabric-api) 0.165.0 or newer
- [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) 1.14.2 or newer

## Features

### Tags

- Give a friend any number of tags, e.g. `f7`, `kuudra t5` or `m7 3:50`.
- Tags are lowercase and may contain letters, digits, spaces and `_ . + - :` (up to 32 characters). Commas are not allowed.
- Star a tag to mark it as a favourite. Favourites are listed first.
- Rename a tag by right-clicking it. Renaming to an existing tag merges the two.
- Delete a tag. If friends still have it, you are asked to confirm first.

### Notes

- Each friend can have one note, e.g. `random nice dude i met on jerry island` (up to 120 characters).
- Notes are not tags and do not appear in the tag list.

### Chat reformat

The mod adds a friend's tags and note to Hypixel's friend messages:

```
Friend > Friend1 joined. (f7, m7) random nice dude i met on jerry island
Friend > Friend2 left. (kuudra)
Friend > Friend9 joined.
```

- Join and leave messages show the full note.
- `/fl` pages show the tags and note at the end of each friend line, and every friend stays on their own line. Notes longer than 40 characters are shortened there; hover over the note to see all of it.
- Friends with no tags and no note are left unchanged.

### Custom GUI

Open it with `/ftag` or a keybind. The keybind is unbound by default; set "Open Friend Tags" under Options → Controls.

- **Sorting:** online best friends, online friends, offline best friends, offline friends, then by name. Names keep their rank colour, and best friends are shown in bold.
- **Bottom bar:** online count, shown count and how old the cached list is.

## Friend cache

The mod never asks Hypixel for your friend list. It learns it from chat:

| Chat message | Effect |
|---|---|
| A `/fl` page you open yourself | Adds or updates every friend on that page, including online status and best friend (bold name) |
| `Friend > X joined.` / `left.` | Marks X online or offline (and adds X if unknown) |
| `You are now friends with X` | Adds X as online |
| `You removed X from your friends list!` / `X removed you from their friends list!` | Removes X and their tags and note |

- Everyone starts offline when the game launches and when you disconnect.
- Busy, Away and any status other than "offline" count as online.
- Friends missing from a `/fl` page are **not** removed, since they may have been renamed.
- Only friends in the cache can be tagged. To fill the cache, page through `/fl` once.

## Commands

| Command | Does |
|---|---|
| `/ftag` | Open the GUI |
| `/ftag help` | List all commands |
| `/ftag add <player> <tag>` | Give a friend a tag (creates the tag if needed) |
| `/ftag remove <player> <tag>` | Remove a tag from a friend |
| `/ftag list [player]` | Show all tags, or one friend's tags and note |
| `/ftag search <query>` | Print friends matching a name, tag or note |
| `/ftag create <tag>` | Create an empty tag |
| `/ftag delete <tag>` | Delete a tag |
| `/ftag confirm` | Confirm deleting a tag that friends still have (within 30 seconds) |
| `/ftag star <tag>` | Mark or unmark a tag as favourite |
| `/ftag note <player> [text]` | Show or set a friend's note |
| `/ftag clearnote <player>` | Remove a friend's note |

Tags may contain spaces, so a tag is always the rest of the command, e.g. `/ftag add Friend1 kuudra t5`. Player and tag names tab-complete.

## Data

Everything is saved to `config/friendtags.json`: friends, tags, favourites, notes and when the cache was last updated. Online status is not saved.

## Building

```bash
./gradlew build
```

The jar is written to `build/libs/`. Building needs JDK 25.
