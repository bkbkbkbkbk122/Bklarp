package com.baryal.invention.keyboard

enum class KeyType { CHAR, SHIFT, DELETE, TO_NUM, TO_SYM, TO_ABC, GLOBE, SPACE, RETURN, SPACER, PASTE, LEFT, RIGHT, EMOJI }

data class Key(
    val label: String,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
)

enum class KbMode { ABC, NUM, SYM }

object KeyLayouts {
    private fun chars(s: String, w: Float = 1f) = s.map { Key(it.toString(), KeyType.CHAR, w) }
    private fun gap(w: Float) = Key("", KeyType.SPACER, w)

    private val bottomAbc = listOf(
        Key("123", KeyType.TO_NUM, 1.25f), Key("globe", KeyType.GLOBE, 1.25f),
        Key("space", KeyType.SPACE, 5f), Key("return", KeyType.RETURN, 2.5f),
    )
    private val bottomSym = listOf(
        Key("ABC", KeyType.TO_ABC, 1.25f), Key("globe", KeyType.GLOBE, 1.25f),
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

    val toolbar: List<Key> = listOf(
        Key("Paste", KeyType.PASTE, 1.6f),
        Key("😂", KeyType.EMOJI), Key("❤️", KeyType.EMOJI), Key("🔥", KeyType.EMOJI),
        Key("😭", KeyType.EMOJI), Key("👍", KeyType.EMOJI), Key("🙏", KeyType.EMOJI),
        Key("◀", KeyType.LEFT, 0.9f), Key("▶", KeyType.RIGHT, 0.9f),
    )

    fun rows(mode: KbMode) = when (mode) {
        KbMode.ABC -> abc
        KbMode.NUM -> num
        KbMode.SYM -> sym
    }
}
