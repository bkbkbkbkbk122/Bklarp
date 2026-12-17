package com.baryal.invention.code

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

enum class CodeLang(val label: String, val ext: String, val mime: String) {
    KOTLIN("Kotlin", "kt", "text/x-kotlin"),
    JAVA("Java", "java", "text/x-java"),
    PYTHON("Python", "py", "text/x-python"),
    JS("JavaScript", "js", "text/javascript"),
    HTML("HTML", "html", "text/html"),
}

object SyntaxHighlighter {
    private val keyword = SpanStyle(color = Color(0xFFFF7AB2), fontWeight = FontWeight.SemiBold)
    private val type = SpanStyle(color = Color(0xFF5DD8FF))
    private val string = SpanStyle(color = Color(0xFFFF8170))
    private val number = SpanStyle(color = Color(0xFFD9C97C))
    private val comment = SpanStyle(color = Color(0xFF7F8C98), fontStyle = FontStyle.Italic)
    private val tag = SpanStyle(color = Color(0xFF5DD8FF))
    private val attr = SpanStyle(color = Color(0xFFD9C97C))
    private val call = SpanStyle(color = Color(0xFF67B7A4))

    private fun words(vararg w: String) = Regex("\\b(" + w.joinToString("|") + ")\\b")

    private val kotlinKw = words(
        "fun", "val", "var", "class", "object", "interface", "if", "else", "when", "for", "while", "do", "return",
        "import", "package", "private", "public", "internal", "protected", "override", "open", "data", "sealed",
        "enum", "companion", "suspend", "in", "is", "as", "null", "true", "false", "this", "super", "try", "catch",
        "finally", "throw", "break", "continue", "lateinit", "const", "inline", "init", "by", "typealias"
    )
    private val javaKw = words(
        "public", "private", "protected", "class", "interface", "extends", "implements", "static", "final", "void",
        "int", "long", "double", "float", "boolean", "char", "byte", "short", "new", "return", "if", "else", "for",
        "while", "do", "switch", "case", "break", "continue", "try", "catch", "finally", "throw", "throws", "import",
        "package", "null", "true", "false", "this", "super", "abstract", "enum", "var", "record"
    )
    private val pythonKw = words(
        "def", "class", "if", "elif", "else", "for", "while", "return", "import", "from", "as", "in", "is", "not",
        "and", "or", "None", "True", "False", "try", "except", "finally", "raise", "with", "lambda", "yield",
        "pass", "break", "continue", "global", "nonlocal", "async", "await", "self", "print"
    )
    private val jsKw = words(
        "function", "const", "let", "var", "if", "else", "for", "while", "do", "return", "class", "extends", "new",
        "this", "null", "undefined", "true", "false", "import", "export", "from", "default", "async", "await",
        "try", "catch", "finally", "throw", "switch", "case", "break", "continue", "typeof", "of", "in"
    )
    private val typeRegex = Regex("\\b[A-Z][A-Za-z0-9_]*\\b")
    private val numberRegex = Regex("\\b\\d+(\\.\\d+)?[fFLd]?\\b")
    private val callRegex = Regex("\\b([a-z_][A-Za-z0-9_]*)(?=\\()")
    private val dq = Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"")
    private val sq = Regex("'(?:\\\\.|[^'\\\\\\n])*'")
    private val bt = Regex("`(?:\\\\.|[^`\\\\])*`")
    private val tripleQuote = Regex("\"\"\"[\\s\\S]*?\"\"\"")
    private val lineComment = Regex("//[^\\n]*")
    private val blockComment = Regex("/\\*[\\s\\S]*?\\*/")
    private val hashComment = Regex("#[^\\n]*")
    private val htmlComment = Regex("<!--[\\s\\S]*?-->")
    private val htmlTag = Regex("</?[A-Za-z][A-Za-z0-9-]*|/?>")
    private val htmlAttr = Regex("\\s([A-Za-z-:]+)(?==)")

    fun highlight(code: String, lang: CodeLang): AnnotatedString = buildAnnotatedString {
        append(code)
        if (code.length > 60_000) return@buildAnnotatedString // keep typing smooth on huge files
        fun paint(regex: Regex, style: SpanStyle, group: Int = 0) {
            regex.findAll(code).forEach { m ->
                val r = m.groups[group]?.range ?: return@forEach
                addStyle(style, r.first, r.last + 1)
            }
        }
        when (lang) {
            CodeLang.HTML -> {
                paint(htmlTag, tag)
                paint(htmlAttr, attr, 1)
                paint(dq, string)
                paint(sq, string)
                paint(htmlComment, comment)
            }
            else -> {
                paint(typeRegex, type)
                paint(callRegex, call, 1)
                paint(numberRegex, number)
                paint(
                    when (lang) {
                        CodeLang.KOTLIN -> kotlinKw
                        CodeLang.JAVA -> javaKw
                        CodeLang.PYTHON -> pythonKw
                        else -> jsKw
                    }, keyword
                )
                paint(dq, string)
                paint(sq, string)
                if (lang == CodeLang.JS) paint(bt, string)
                if (lang == CodeLang.KOTLIN || lang == CodeLang.PYTHON) paint(tripleQuote, string)
                if (lang == CodeLang.PYTHON) {
                    paint(hashComment, comment)
                } else {
                    paint(lineComment, comment)
                    paint(blockComment, comment)
                }
            }
        }
    }

    fun transformation(lang: CodeLang) = VisualTransformation { text ->
        TransformedText(highlight(text.text, lang), OffsetMapping.Identity)
    }

    fun sample(lang: CodeLang): String = when (lang) {
        CodeLang.KOTLIN -> """
            |// Kotlin
            |fun main() {
            |    val name = "Baryal"
            |    println("Hello, ${'$'}name!")
            |}
        """.trimMargin()
        CodeLang.JAVA -> """
            |// Java
            |public class Main {
            |    public static void main(String[] args) {
            |        System.out.println("Hello from Baryals Invention");
            |    }
            |}
        """.trimMargin()
        CodeLang.PYTHON -> """
            |# Python
            |def greet(name):
            |    return f"Hello, {name}!"
            |
            |print(greet("Baryal"))
        """.trimMargin()
        CodeLang.JS -> """
            |// JavaScript: tap Run to execute it right here
            |const nums = [1, 2, 3, 4, 5];
            |const total = nums.reduce((a, b) => a + b, 0);
            |console.log("Total:", total);
            |console.log({ app: "Baryals Invention", fast: true });
        """.trimMargin()
        CodeLang.HTML -> """
            |<!-- HTML: tap Run to preview -->
            |<html>
            |<body style="font-family:sans-serif;background:#111;color:#fff">
            |  <h1>Hello from Baryals Invention</h1>
            |  <button onclick="this.innerText='Clicked!'">Tap me</button>
            |</body>
            |</html>
        """.trimMargin()
    }
}
