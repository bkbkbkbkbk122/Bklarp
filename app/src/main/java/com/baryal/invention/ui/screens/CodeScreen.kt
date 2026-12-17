package com.baryal.invention.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.baryal.invention.code.CodeLang
import com.baryal.invention.code.SyntaxHighlighter
import com.baryal.invention.core.Prefs
import com.baryal.invention.ui.components.GlassCard
import com.baryal.invention.ui.components.LargeTitle
import com.baryal.invention.ui.theme.IOS
import com.baryal.invention.ui.theme.LocalGlass
import kotlinx.coroutines.delay

private val codeStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 20.sp,
    color = Color(0xFFE6E6F0),
)

private val editorBg = Color(0xFF0E0E18)

@Composable
fun CodeScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    var lang by remember { mutableStateOf(CodeLang.entries.getOrElse(Prefs.codeLang.value) { CodeLang.JS }) }
    var value by remember {
        val saved = Prefs.codeText.value
        mutableStateOf(TextFieldValue(saved.ifEmpty { SyntaxHighlighter.sample(lang) }))
    }
    var fileUri by remember { mutableStateOf<Uri?>(null) }
    var runOutput by remember { mutableStateOf<String?>(null) }
    var runId by remember { mutableIntStateOf(0) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // autosave a moment after you stop typing
    LaunchedEffect(value.text) {
        delay(600)
        Prefs.codeText.value = value.text
    }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                value = TextFieldValue(text)
                fileUri = uri
                val name = uri.lastPathSegment?.lowercase() ?: ""
                CodeLang.entries.firstOrNull { name.endsWith("." + it.ext) }?.let {
                    lang = it
                    Prefs.codeLang.value = it.ordinal
                }
            } catch (e: Exception) {
                Toast.makeText(ctx, "Couldn't open: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(value.text) }
                fileUri = uri
                Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Couldn't save: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun save() {
        val uri = fileUri
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(value.text) }
                Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
                return
            } catch (_: Exception) {
            }
        }
        saveLauncher.launch("main.${lang.ext}")
    }

    fun insert(s: String, cursorBack: Int = 0) {
        val sel = value.selection
        val start = minOf(sel.start, sel.end)
        val end = maxOf(sel.start, sel.end)
        val t = value.text.replaceRange(start, end, s)
        value = TextFieldValue(t, TextRange(start + s.length - cursorBack))
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackHeader("Code", null, onBack) }
            ToolIcon(Icons.Rounded.FolderOpen, "Open") { openLauncher.launch(arrayOf("text/*", "application/*")) }
            ToolIcon(Icons.Rounded.Save, "Save") { save() }
            ToolIcon(Icons.Rounded.Restore, "Sample") { value = TextFieldValue(SyntaxHighlighter.sample(lang)); fileUri = null }
            val canRun = lang == CodeLang.JS || lang == CodeLang.HTML
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (canRun) IOS.Green else g.chip)
                    .clickable {
                        if (canRun) {
                            runOutput = value.text
                            runId++
                        } else {
                            Toast.makeText(ctx, "${lang.label} needs a compiler. JavaScript and HTML run right here.", Toast.LENGTH_LONG).show()
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.padding(end = 2.dp))
                    Text("Run", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // language chips
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CodeLang.entries.forEach { l ->
                val sel = l == lang
                Text(
                    l.label,
                    color = if (sel) Color.White else g.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) IOS.Blue else g.chip)
                        .clickable {
                            lang = l
                            Prefs.codeLang.value = l.ordinal
                        }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        // editor
        GlassCard(Modifier.fillMaxWidth().weight(1f), corner = 22.dp, contentPadding = 0.dp) {
            val vScroll = rememberScrollState()
            Row(
                Modifier
                    .fillMaxSize()
                    .background(editorBg.copy(alpha = 0.85f))
                    .verticalScroll(vScroll)
                    .padding(vertical = 12.dp)
            ) {
                LineNumbers(value.text, layout)
                BasicTextField(
                    value = value,
                    onValueChange = { new -> value = autoIndent(value, new) },
                    textStyle = codeStyle,
                    cursorBrush = SolidColor(IOS.Blue),
                    visualTransformation = SyntaxHighlighter.transformation(lang),
                    onTextLayout = { layout = it },
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                )
            }
        }

        // coding key bar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("⇥" to "    ", "{}" to "{}", "()" to "()", "[]" to "[]", "\"\"" to "\"\"", ";" to ";", "=" to "=", "<" to "<", ">" to ">", "/" to "/", ":" to ":", "." to ".").forEach { (label, text) ->
                Text(
                    label,
                    color = g.text,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(g.chip)
                        .clickable { insert(text, if (text.length == 2 && label.length == 2) 1 else 0) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }

        AnimatedVisibility(runOutput != null) {
            GlassCard(Modifier.fillMaxWidth().padding(top = 10.dp).height(220.dp), corner = 22.dp, contentPadding = 0.dp) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (lang == CodeLang.HTML) "Preview" else "Console", color = g.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { runOutput = null }) { Icon(Icons.Rounded.Close, "Close", tint = g.subtext) }
                }
                val code = runOutput ?: ""
                RunView(code, lang, runId)
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    IconButton(onClick = onClick) { Icon(icon, label, tint = g.text) }
}

/** Line numbers that stay lined up with wrapped lines. */
@Composable
private fun LineNumbers(text: String, layout: TextLayoutResult?) {
    val density = LocalDensity.current
    val starts = remember(text) {
        val list = mutableListOf(0)
        text.forEachIndexed { i, c -> if (c == '\n') list += i + 1 }
        list
    }
    val heightPx = layout?.size?.height ?: 0
    Box(Modifier.width(44.dp).height(with(density) { heightPx.toDp() }.coerceAtLeast(20.dp))) {
        starts.forEachIndexed { i, offset ->
            val top = layout?.let { l ->
                if (offset <= l.layoutInput.text.length) l.getLineTop(l.getLineForOffset(offset)) else null
            } ?: (i * with(density) { 20.sp.toPx() })
            Text(
                "${i + 1}",
                style = codeStyle.copy(color = Color(0xFF5C6070)),
                modifier = Modifier.offset { IntOffset(with(density) { 8.dp.roundToPx() }, top.toInt()) },
            )
        }
    }
}

/** Keeps indentation when you press Enter, and indents after { or :. */
private fun autoIndent(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val t = new.text
    val pos = new.selection.start
    if (t.length != old.text.length + 1 || !new.selection.collapsed || pos <= 0 || t[pos - 1] != '\n') return new
    val lineStart = t.lastIndexOf('\n', pos - 2).let { if (it < 0) 0 else it + 1 }
    val prevLine = t.substring(lineStart, pos - 1)
    var indent = prevLine.takeWhile { it == ' ' || it == '\t' }
    val trimmed = prevLine.trimEnd()
    if (trimmed.endsWith("{") || trimmed.endsWith(":") || trimmed.endsWith("(") || trimmed.endsWith("[")) indent += "    "
    if (indent.isEmpty()) return new
    val out = t.substring(0, pos) + indent + t.substring(pos)
    return new.copy(text = out, selection = TextRange(pos + indent.length))
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RunView(code: String, lang: CodeLang, runId: Int) {
    val html = remember(code, lang, runId) {
        if (lang == CodeLang.HTML) code
        else """
            <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{background:#0e0e18;color:#e6e6f0;font:13px monospace;padding:10px;margin:0}
            div{padding:3px 0;border-bottom:1px solid #ffffff10;white-space:pre-wrap}.err{color:#ff6b6b}.ok{color:#30d158}</style></head>
            <body><div id="o"></div><script>
            var o=document.getElementById('o');
            function w(c,a){var d=document.createElement('div');if(c)d.className=c;
              d.textContent=Array.prototype.map.call(a,function(x){try{return typeof x==='object'?JSON.stringify(x):String(x)}catch(e){return String(x)}}).join(' ');o.appendChild(d);}
            console.log=function(){w('',arguments)};console.info=console.log;
            console.warn=function(){w('',arguments)};console.error=function(){w('err',arguments)};
            window.onerror=function(m,s,l){w('err',['Error: '+m+' (line '+l+')']);return true;};
            </script><script>
            ${code.replace("</script", "<\\/script")}
            </script><script>if(!o.children.length)w('ok',['Ran with no output']);</script></body></html>
        """.trimIndent()
    }
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                setBackgroundColor(android.graphics.Color.parseColor("#0E0E18"))
            }
        },
        update = { wv -> wv.loadDataWithBaseURL(null, html, "text/html", "utf-8", null) },
        modifier = Modifier.fillMaxSize(),
    )
}
