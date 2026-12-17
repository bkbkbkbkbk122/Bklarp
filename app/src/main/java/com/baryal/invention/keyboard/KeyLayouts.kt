package com.baryal.invention.keyboard

enum class KeyType {
    CHAR, SHIFT, DELETE, TO_NUM, TO_SYM, TO_ABC, TO_EMOJI, GLOBE, HIDE, SPACE, RETURN, SPACER,
    EMOJI, PAGE_PREV, PAGE_NEXT, SUGGEST, PASTE, LEFT, RIGHT,
}

data class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val index: Int = 0,
)

enum class KbMode { ABC, NUM, SYM, EMOJI }

object KeyLayouts {
    private fun chars(s: String, w: Float = 1f) = s.map { Key(it.toString(), KeyType.CHAR, w) }
    private fun gap(w: Float) = Key("", KeyType.SPACER, w)

    private val bottomAbc = listOf(
        Key("123", KeyType.TO_NUM, 1.25f), Key("emoji", KeyType.TO_EMOJI, 1.25f),
        Key("space", KeyType.SPACE, 5f), Key("return", KeyType.RETURN, 2.5f),
    )
    private val bottomSym = listOf(
        Key("ABC", KeyType.TO_ABC, 1.25f), Key("emoji", KeyType.TO_EMOJI, 1.25f),
        Key("space", KeyType.SPACE, 5f), Key("return", KeyType.RETURN, 2.5f),
    )

    val abc: List<List<Key>> = listOf(
        chars("qwertyuiop"),
        listOf(gap(0.5f)) + chars("asdfghjkl") + listOf(gap(0.5f)),
        listOf(Key("shift", KeyType.SHIFT, 1.3f), gap(0.2f)) + chars("zxcvbnm") + listOf(gap(0.2f), Key("delete", KeyType.DELETE, 1.3f)),
        bottomAbc,
    )

    val num: List<List<Key>> = listOf(
        chars("1234567890"),
        chars("-/:;()\$&@\""),
        listOf(Key("#+=", KeyType.TO_SYM, 1.3f), gap(0.2f)) + chars(".,?!'", 1.4f) + listOf(gap(0.2f), Key("delete", KeyType.DELETE, 1.3f)),
        bottomSym,
    )

    val sym: List<List<Key>> = listOf(
        chars("[]{}#%^*+="),
        chars("_\\|~<>€£¥•"),
        listOf(Key("123", KeyType.TO_NUM, 1.3f), gap(0.2f)) + chars(".,?!'", 1.4f) + listOf(gap(0.2f), Key("delete", KeyType.DELETE, 1.3f)),
        bottomSym,
    )

    private val EMOJI_RAW = listOf(
        "😀 😃 😄 😁 😆 😅 😂 🤣 🥲 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝",
        "😜 🤪 🤨 🧐 🤓 😎 🥸 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤",
        "😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🫡 🤭 🫢 🤫 🤥 😶 😐 😑 😬 🙄",
        "😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👿 💀 👻",
        "👍 👎 👌 🤌 ✌️ 🤞 🫶 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ ✋ 👋 👏 🙌 🙏 💪 🫵 🤝 ✍️",
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 🔥 ✨ ⭐ 🌟 💯 ✅",
        "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🦅 🦉 🐺 🐴 🦄 🐝",
        "🍎 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥑 🍔 🍟 🍕 🌭 🥪 🌮 🌯 🍣 🍜 🍩 🍪 🎂 ☕",
        "⚽ 🏀 🏈 ⚾ 🎾 🏐 🎮 🕹️ 🎧 🎤 🎸 🎹 🎬 📱 💻 ⌚ 📷 💡 🔑 🎁 🎉 🎈 🚗 ✈️",
    )
    val emojis: List<String> by lazy { EMOJI_RAW.flatMap { it.split(' ') }.filter { it.isNotBlank() } }
    const val EMOJIS_PER_PAGE = 24
    val emojiPages: Int get() = (emojis.size + EMOJIS_PER_PAGE - 1) / EMOJIS_PER_PAGE

    fun emojiRows(page: Int): List<List<Key>> {
        val slice = emojis.drop(page * EMOJIS_PER_PAGE).take(EMOJIS_PER_PAGE)
        val rows = (0 until 3).map { r ->
            val items = slice.drop(r * 8).take(8)
            items.map { Key(it, KeyType.EMOJI, 1.25f) } + List(8 - items.size) { gap(1.25f) }
        }
        return rows + listOf(
            listOf(
                Key("ABC", KeyType.TO_ABC, 1.5f), Key("‹", KeyType.PAGE_PREV, 1.5f),
                Key("space", KeyType.SPACE, 4f), Key("›", KeyType.PAGE_NEXT, 1.5f),
                Key("delete", KeyType.DELETE, 1.5f),
            )
        )
    }

    fun rows(mode: KbMode, emojiPage: Int = 0) = when (mode) {
        KbMode.ABC -> abc
        KbMode.NUM -> num
        KbMode.SYM -> sym
        KbMode.EMOJI -> emojiRows(emojiPage)
    }
}
