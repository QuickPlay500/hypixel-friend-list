package friendtags.chat

/**
 * Plain text with the colour and bold state of every character.
 *
 * Hypixel mixes component styles with legacy section-sign codes inside the text,
 * so both are flattened into this one form before parsing.
 */
class StyledText(val text: String, private val colors: IntArray, private val bold: BooleanArray) {
    /** RGB colour of the character at [index], or null when it has no colour. */
    fun colorAt(index: Int): Int? = colors.getOrNull(index)?.takeIf { it != NO_COLOR }

    fun boldAt(index: Int): Boolean = bold.getOrElse(index) { false }

    fun substring(start: Int, end: Int = text.length): StyledText =
        StyledText(text.substring(start, end), colors.copyOfRange(start, end), bold.copyOfRange(start, end))

    fun lines(): List<StyledText> {
        val result = mutableListOf<StyledText>()
        var start = 0
        text.forEachIndexed { index, char ->
            if (char == '\n') {
                result += substring(start, index)
                start = index + 1
            }
        }
        result += substring(start)
        return result
    }

    override fun toString(): String = text

    class Builder {
        private val text = StringBuilder()
        private val colors = ArrayList<Int>()
        private val bold = ArrayList<Boolean>()

        /**
         * Appends [segment] drawn with [baseColor] and [baseBold], applying any legacy
         * formatting codes inside it. Codes are removed from the resulting text.
         */
        fun append(segment: String, baseColor: Int?, baseBold: Boolean): Builder {
            var color = baseColor ?: NO_COLOR
            var isBold = baseBold
            var index = 0
            while (index < segment.length) {
                val char = segment[index]
                if (char == SECTION && index + 1 < segment.length) {
                    val code = segment[index + 1].lowercaseChar()
                    when {
                        code in LEGACY_COLORS -> {
                            // A colour code resets formatting, as in vanilla.
                            color = LEGACY_COLORS.getValue(code)
                            isBold = false
                        }
                        code == 'l' -> isBold = true
                        code == 'r' -> {
                            color = baseColor ?: NO_COLOR
                            isBold = baseBold
                        }
                    }
                    index += 2
                    continue
                }
                text.append(char)
                colors += color
                bold += isBold
                index++
            }
            return this
        }

        fun build() = StyledText(text.toString(), colors.toIntArray(), bold.toBooleanArray())
    }

    companion object {
        const val SECTION = '§'
        private const val NO_COLOR = -1

        val LEGACY_COLORS: Map<Char, Int> = mapOf(
            '0' to 0x000000, '1' to 0x0000AA, '2' to 0x00AA00, '3' to 0x00AAAA,
            '4' to 0xAA0000, '5' to 0xAA00AA, '6' to 0xFFAA00, '7' to 0xAAAAAA,
            '8' to 0x555555, '9' to 0x5555FF, 'a' to 0x55FF55, 'b' to 0x55FFFF,
            'c' to 0xFF5555, 'd' to 0xFF55FF, 'e' to 0xFFFF55, 'f' to 0xFFFFFF,
        )

        /** Parses a string that only uses legacy formatting codes. */
        fun fromLegacy(text: String): StyledText = Builder().append(text, null, false).build()
    }
}
