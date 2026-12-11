package friendtags.data

object Notes {
    const val MAX_LENGTH = 120

    /** Length after which a note is shortened in `/fl` lines; the full note shows on hover. */
    const val LIST_PREVIEW_LENGTH = 40

    private val SPACES = Regex("\\s+")

    /** Single line, trimmed, at most [MAX_LENGTH] characters, without formatting codes. */
    fun clean(note: String): String =
        note.replace('§', ' ').replace(SPACES, " ").trim().take(MAX_LENGTH).trim()

    fun preview(note: String, max: Int = LIST_PREVIEW_LENGTH): String =
        if (note.length <= max) note else note.take(max - 3).trimEnd() + "..."
}
