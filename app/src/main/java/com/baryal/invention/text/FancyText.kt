package com.baryal.invention.text

/** Turns normal text into Unicode font styles that paste anywhere (Insta, TikTok, Discord, bios...). */
object FancyText {

    data class Style(val name: String, val convert: (String) -> String)

    private fun cp(c: Int) = String(Character.toChars(c))

    private fun alpha(
        upper: Int, lower: Int, digit: Int? = null,
        exceptions: Map<Char, Int> = emptyMap(),
    ): (String) -> String = { s ->
        buildString {
            for (ch in s) {
                val ex = exceptions[ch]
                when {
                    ex != null -> append(cp(ex))
                    ch in 'A'..'Z' -> append(cp(upper + (ch - 'A')))
                    ch in 'a'..'z' -> append(cp(lower + (ch - 'a')))
                    digit != null && ch in '0'..'9' -> append(cp(digit + (ch - '0')))
                    else -> append(ch)
                }
            }
        }
    }

    private const val SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ"
    private const val FLIP_FROM = "abcdefghijklmnopqrstuvwxyz?!.,'_&()[]{}<>"
    private const val FLIP_TO = "ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz¿¡˙',‾⅋)(][}{><"

    val styles: List<Style> = listOf(
        Style("Bold", alpha(0x1D400, 0x1D41A, 0x1D7CE)),
        Style("Italic", alpha(0x1D434, 0x1D44E, exceptions = mapOf('h' to 0x210E))),
        Style("Bold Italic", alpha(0x1D468, 0x1D482)),
        Style("Script", alpha(0x1D4D0, 0x1D4EA)),
        Style("Gothic", alpha(0x1D56C, 0x1D586)),
        Style("Outline", alpha(
            0x1D538, 0x1D552, 0x1D7D8,
            mapOf('C' to 0x2102, 'H' to 0x210D, 'N' to 0x2115, 'P' to 0x2119, 'Q' to 0x211A, 'R' to 0x211D, 'Z' to 0x2124),
        )),
        Style("Clean Bold", alpha(0x1D5D4, 0x1D5EE, 0x1D7EC)),
        Style("Clean Italic", alpha(0x1D608, 0x1D622)),
        Style("Typewriter", alpha(0x1D670, 0x1D68A, 0x1D7F6)),
        Style("Bubble") { s ->
            buildString {
                for (ch in s) when (ch) {
                    in 'A'..'Z' -> append(cp(0x24B6 + (ch - 'A')))
                    in 'a'..'z' -> append(cp(0x24D0 + (ch - 'a')))
                    '0' -> append(cp(0x24EA))
                    in '1'..'9' -> append(cp(0x2460 + (ch - '1')))
                    else -> append(ch)
                }
            }
        },
        Style("Squares") { s ->
            buildString {
                for (ch in s) when (ch) {
                    in 'A'..'Z' -> append(cp(0x1F130 + (ch - 'A')))
                    in 'a'..'z' -> append(cp(0x1F130 + (ch - 'a')))
                    else -> append(ch)
                }
            }
        },
        Style("Wide") { s ->
            buildString {
                for (ch in s) when (ch) {
                    ' ' -> append('\u3000')
                    in '!'..'~' -> append((ch.code + 0xFEE0).toChar())
                    else -> append(ch)
                }
            }
        },
        Style("Small Caps") { s ->
            buildString {
                for (ch in s) {
                    val lc = ch.lowercaseChar()
                    if (lc in 'a'..'z') append(SMALL_CAPS[lc - 'a']) else append(ch)
                }
            }
        },
        Style("Upside Down") { s ->
            buildString {
                for (ch in s.reversed()) {
                    val i = FLIP_FROM.indexOf(ch.lowercaseChar())
                    if (i >= 0) append(FLIP_TO[i]) else append(ch)
                }
            }
        },
        Style("Strike") { s -> s.map { if (it == ' ') " " else "$it\u0336" }.joinToString("") },
        Style("Underline") { s -> s.map { "$it\u0332" }.joinToString("") },
    )
}
