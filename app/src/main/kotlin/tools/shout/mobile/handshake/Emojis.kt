package tools.shout.mobile.handshake


object EmojiSet {

    fun getEmojiForInt(n: Int): String {
        if (n !in 0..63) { throw Exception("Invalid int for emoji") }
        return getEmojis()[n]
    }

    private fun getEmojis(): List<String> {
        return listOf(
            "😀",
            "😢",
            "✋",
            "👍",
            "👎",
            "👁️",
            "👀",
            "🌎",
            "🔑",
            "❤️",
            "✂️",
            "⚽️",
            "🔔",
            "😺",
            "🐶",
            "🐯",
            "🦁",
            "🐔",
            "🐦",
            "🦆",
            "🦇",
            "🐝",
            "🐛",
            "🦋",
            "🦟",
            "🪰",
            "🐌",
            "🐜",
            "🐢",
            "🐍",
            "🐟",
            "🐳",
            "🐊",
            "🐘",
            "🐫",
            "🐾",
            "⭐",
            "☀️",
            "🌈",
            "🍎",
            "🍌",
            "🌻",
            "☕",
            "👟",
            "🧦",
            "👖",
            "🩲",
            "👚",
            "🎒",
            "🩴",
            "👓",
            "🕶️",
            "🧵",
            "🎲",
            "🚌",
            "🛻",
            "🚗",
            "🚲",
            "🛫",
            "⌚",
            "🌊",
            "📷",
            "🔓",
            "🔒"
        )
    }
}
