package com.baryal.invention.keyboard

import android.content.ClipboardManager
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import com.baryal.invention.core.Prefs

/** iPhone-style keyboard. Enable it in Tools → iPhone Keyboard. */
class IosKeyboardService : InputMethodService(), IosKeyboardView.Listener {

    private var kbView: IosKeyboardView? = null
    private var autoCapAllowed = true

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
    }

    override fun onCreateInputView(): View {
        val v = IosKeyboardView(this)
        v.listener = this
        kbView = v
        return v
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val v = kbView ?: return
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        v.setDarkTheme(
            when (Prefs.kbTheme.value) {
                1 -> false
                2 -> true
                else -> night
            }
        )
        v.hapticsOn = Prefs.kbHaptics.value

        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        v.setMode(if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) KbMode.NUM else KbMode.ABC)

        autoCapAllowed = cls == InputType.TYPE_CLASS_TEXT &&
            variation != InputType.TYPE_TEXT_VARIATION_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD &&
            variation != InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS &&
            variation != InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS &&
            variation != InputType.TYPE_TEXT_VARIATION_URI

        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val (label, isAction) = when {
            noEnterAction -> "return" to false
            action == EditorInfo.IME_ACTION_GO -> "go" to true
            action == EditorInfo.IME_ACTION_SEARCH -> "search" to true
            action == EditorInfo.IME_ACTION_SEND -> "send" to true
            action == EditorInfo.IME_ACTION_DONE -> "done" to true
            action == EditorInfo.IME_ACTION_NEXT -> "next" to false
            else -> "return" to false
        }
        v.returnLabel = label
        v.returnIsAction = isAction
        updateAutoShift()
        refreshSuggestions()
        v.invalidate()
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        refreshSuggestions()
    }

    /** The word right before the cursor. */
    private fun currentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString() ?: return ""
        return before.takeLastWhile { it.isLetterOrDigit() || it == '\'' }
    }

    private var slotWords: List<String> = listOf("", "", "")

    private fun refreshSuggestions() {
        val v = kbView ?: return
        if (!Prefs.kbSuggest.value || !autoCapAllowed) {
            slotWords = listOf("", "", "")
            v.suggestions = slotWords
            return
        }
        val word = currentWord()
        slotWords = if (word.isEmpty()) {
            val cm = getSystemService(ClipboardManager::class.java)
            val hasClip = try { cm?.hasPrimaryClip() == true } catch (_: Exception) { false }
            listOf("", if (hasClip) "Paste" else "", "")
        } else {
            val s = WordList.suggest(word)
            listOf("\u201C$word\u201D", s.getOrElse(0) { "" }, s.getOrElse(1) { "" })
        }
        v.highlightSlot = 1
        v.suggestions = slotWords
    }

    override fun onSuggestion(index: Int) {
        val ic = currentInputConnection ?: return
        val word = currentWord()
        val label = slotWords.getOrElse(index) { "" }
        if (word.isEmpty()) {
            if (label == "Paste") onPaste()
            return
        }
        if (index == 0) {
            ic.commitText(" ", 1)
        } else if (label.isNotEmpty()) {
            ic.deleteSurroundingText(word.length, 0)
            ic.commitText("$label ", 1)
        }
        updateAutoShift()
        refreshSuggestions()
    }

    override fun onHide() {
        requestHideSelf(0)
    }

    private fun updateAutoShift() {
        val v = kbView ?: return
        if (!Prefs.kbAutoCap.value || !autoCapAllowed || v.mode != KbMode.ABC) {
            v.setAutoShift(false)
            return
        }
        val before = currentInputConnection?.getTextBeforeCursor(3, 0)?.toString() ?: ""
        val trimmed = before.trimEnd(' ')
        val cap = before.isEmpty() || trimmed.isEmpty() || trimmed.endsWith("\n") ||
            ((trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")) && before.endsWith(" "))
        v.setAutoShift(cap)
    }

    override fun onText(text: String) {
        currentInputConnection?.commitText(text, 1)
        updateAutoShift()
        refreshSuggestions()
    }

    override fun onDelete() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val before = ic.getTextBeforeCursor(2, 0)
            if (before != null && before.length == 2 && Character.isSurrogatePair(before[0], before[1])) {
                ic.deleteSurroundingText(2, 0)
            } else {
                ic.deleteSurroundingText(1, 0)
            }
        }
        updateAutoShift()
        refreshSuggestions()
    }

    override fun onSpace() {
        val ic = currentInputConnection ?: return
        if (Prefs.kbAutoCorrect.value && autoCapAllowed) {
            val w = currentWord()
            val fix = WordList.autocorrect[w.lowercase()]
            if (fix != null && fix != w) {
                ic.deleteSurroundingText(w.length, 0)
                ic.commitText("$fix ", 1)
                updateAutoShift()
                refreshSuggestions()
                return
            }
        }
        if (Prefs.kbDoubleSpace.value && autoCapAllowed) {
            val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
            if (before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                updateAutoShift()
                return
            }
        }
        ic.commitText(" ", 1)
        updateAutoShift()
        refreshSuggestions()
    }

    override fun onReturn() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnter = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val multiLine = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (!noEnter && !multiLine && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else if (!multiLine && action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        } else {
            ic.commitText("\n", 1)
        }
        updateAutoShift()
    }

    override fun onGlobe() {
        val switched = if (Build.VERSION.SDK_INT >= 28) switchToNextInputMethod(false) else false
        if (!switched) getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
    }

    override fun onPaste() {
        val cm = getSystemService(ClipboardManager::class.java) ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount == 0) return
        val t = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
        currentInputConnection?.commitText(t, 1)
        updateAutoShift()
    }

    override fun onCursor(right: Boolean) {
        sendDownUpKeyEvents(if (right) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
    }

    override fun onKeyFeedback(type: KeyType) {
        if (!Prefs.kbSound.value) return
        val am = getSystemService(AudioManager::class.java) ?: return
        val fx = when (type) {
            KeyType.DELETE -> AudioManager.FX_KEYPRESS_DELETE
            KeyType.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            KeyType.RETURN -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        am.playSoundEffect(fx, -1f)
    }
}
