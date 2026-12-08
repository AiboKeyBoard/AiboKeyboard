package com.aibokey.keyboard.ui.help

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aibokey.keyboard.ui.components.AppScaffold

private val faq = listOf(
    "The keyboard doesn't appear" to "Open Home → Finish setup. Enable AIbokey Keyboard in Android settings, then choose it with \"Choose keyboard\". You can also long-press the space bar's globe key in another keyboard to switch.",
    "Translate does nothing / \"Type a message first\"" to "The keyboard translates the text in the field you're typing in, or your selection. Some apps don't share their text with keyboards; use \"Understand a message\" in the app instead.",
    "\"The message changed after translating\"" to "You kept typing after tapping Translate. To protect your newer text, AIbokey won't overwrite it. Tap \"Translate again\".",
    "Translation is greyed out" to "The Translate button is dimmed while the field is empty: type a message first. In password, PIN and private (incognito) fields translation is turned off on purpose.",
    "\"You're offline\" or \"service unavailable\"" to "Typing still works. Check your connection, or Settings → Check translation server. If \"Translate over mobile data\" is off, connect to Wi-Fi.",
    "How do I type Sinhala?" to "The bottom-row script key has three modes, on the same QWERTY keys. Each tap goes to the next: ABC (English), සිං (Sinhala letters: type \"mama\" and මම appears), and Singlish (Sinhala in English letters, as most people chat: \"mama\" stays mama). The space bar shows which mode you are in.",
    "How do I type emoji?" to "Tap the smiley key on the bottom row. Pick a category on the bar at the bottom, tap an emoji to type it, and tap ABC (or සිං) to return to the letters.",
    "Where is what I copied?" to "Tap the clipboard button on the toolbar. It lists what you copied in the last hour, newest first; tap one to paste it. Tap the pin to keep a copy until you unpin it, or × to delete it. Clear forgets the recent copies and keeps the pinned ones. Passwords and codes are never kept, and the history stays on your phone. Turn it off in Settings → Keyboard → Clipboard history (that deletes it); the button then pastes your last copy.",
    "How do I switch to another keyboard?" to "Hold the script key: a small menu opens with the other two modes and ⌨. Slide to ⌨ and let go to switch to your next keyboard, or slide to a mode to jump straight to it. You can also use the keyboard button in Android's navigation bar.",
    "What gestures does the keyboard have?" to "Move the cursor: slide your finger along the space bar, one letter at a time. Or hold the space bar for a moment: the whole keyboard becomes a trackpad (up and down move between lines).\n\nDelete whole words: hold Backspace and slide left. The words to delete are highlighted; slide back to delete fewer, and let go to delete.\n\nDelete forward: hold Shift with one finger and tap Backspace with another to delete the letter after the cursor.\n\nNumbers: hold a top-row key (q to p) for 1 to 0. The small digit in the corner shows which. Prefer a row of digits? Turn on Settings → Keyboard → Number row.",
    "How does Singlish typing work?" to "In සිං mode, type the way it sounds: \"mama\" → මම, \"kohomada\" → කොහොමද, \"shrii\" → ශ්‍රී. Each key shows its Sinhala letter (turn this off in Settings → Keyboard). The word stays underlined while you type it; Backspace undoes one key at a time, and Space finishes the word.\n\nVowels: a aa A(ae) Aa i ii u uu e ee o oo ai au (Shift also works: I U E O). After a consonant, ru → ෘ (\"kru\" → කෘ).\nt ට, th ත, d ද (dh also ද), dhh ධ, thh ථ, sh ශ, ch ච, f ෆ.\nShift for other letters: T ඨ, D ඩ, N ණ, L ළ, S ෂ, B ඹ, K ඛ, G ඝ, P ඵ, J ඣ, C ඡ, X ඞ.\nnd ඳ (\"handa\" → හඳ). Plain clusters: nnd න්ද, ng න්ග, mb ම්බ.\nz + letter for rare ones: zg ඟ, zD ඬ, zj ඦ, zn ඤ, zh ඥ.\nx ං (\"sixhala\" → සිංහල), H ඃ. A consonant before r or y joins it: \"kra\" → ක්‍ර, \"kya\" → ක්‍ය.\n\nTo keep Singlish in English letters, use Singlish mode, or just type it in English mode: see the next question.",
    "Can I type Singlish in English letters?" to "Yes. In Singlish mode the suggestions are Singlish words (\"geda\" → gedara), the last suggestion is the word in Sinhala letters (tap it to use that instead), and nothing is autocorrected, because everyone spells Singlish differently. English words you mix in get English suggestions.\n\nIn English mode the keyboard notices Singlish words too (\"ehema\", \"wadak\") and leaves them alone instead of correcting them into English.\n\nThe keyboard learns your own spellings: words you pick or type often, and the words you usually type next. They stay on your phone.",
    "What are the words above the keys?" to "Suggestions. While you type, the strip shows what you typed first, then the words you probably meant: \"wada\" offers වැඩ, \"lanka\" offers ලංකා, \"teh\" offers the. Tap one to use it. The grid button on the left brings back Translate and the language buttons. Suggestions work offline; nothing is sent. Turn them off, or turn on automatic correction (Backspace right after undoes it), in Settings → Suggestions & spelling.",
    "How do I type rare Sinhala letters?" to "In සිං mode, hold a key: \"d\" offers ද ඩ ධ ඪ ඳ ඬ, \"n\" offers න ණ ඤ ඥ ඞ ං, \"s\" offers ස ශ ෂ. Slide to the letter and let go.",
    "The translation looks wrong" to "Try Direct mode to see a closer translation, or edit it before inserting. Sinhala, Tamil and Singlish quality can be limited, so the keyboard flags them.",
    "Does AIbokey send my messages?" to "Never. Insert only places text in the field; you always press send yourself.",
)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    AppScaffold(title = "Help & troubleshooting", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState())) {
            faq.forEach { (q, a) ->
                Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(q, style = MaterialTheme.typography.titleMedium)
                        Text(a, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}
