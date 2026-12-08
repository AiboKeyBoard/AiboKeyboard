package com.aibokey.keyboard.ui.privacy

import androidx.compose.foundation.layout.Arrangement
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
import com.aibokey.keyboard.ui.components.SectionTitle

@Composable
fun PrivacyScreen(onBack: () -> Unit, onOpenSettings: () -> Unit) {
    AppScaffold(title = "Privacy", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionTitle("What leaves your phone")
            Bullet("Only the text you choose to translate, when you tap Translate, Retry or a mode switch.")
            Bullet("In the keyboard that is the selected text, or the text in the current field (up to 2,000 characters).")
            Bullet("For screen translation: only text recognised on your device. Screenshots are never uploaded.")
            SectionTitle("Where it goes")
            Bullet("To the AIbokey translation server over HTTPS, which forwards it to an AI translation provider (DeepSeek or OpenRouter).")
            Bullet("Our server does not log or store your message text. Providers have their own retention policies.")
            SectionTitle("Account data we store")
            Bullet("If you sign in with Google: your Google account id, email, subscription status, purchase tokens (encrypted), and translation quota counts.")
            Bullet("You can delete your account any time from Settings → Account. That removes your account, email, sign-in sessions and subscription records from our servers.")
            Bullet("To stop free-quota abuse, an anonymous usage counter for the current quota period (no email or account id) is kept until that period ends, at most to the end of the month, and is then deleted automatically.")
            SectionTitle("What never leaves your phone")
            Bullet("Ordinary typing, password and PIN fields, and private (incognito) fields.")
            Bullet("Your clipboard, unless you tap Paste, or a message you just copied while \"Translate copied messages\" is on. Passwords, codes, links and text marked sensitive are never sent.")
            Bullet("Contacts and other apps' conversation history.")
            SectionTitle("Stored on this phone")
            Bullet("Your preferences (languages, favorites, recents, theme), a cached language list, and encrypted sign-in tokens. No translation history.")
            Bullet("On-device OCR (ML Kit) may send Google diagnostics/usage analytics as described in Google's ML Kit data disclosure.")
            Card(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                Text(
                    "You can clear cached data and reset preferences in Settings → Data, or delete your account from Account.",
                    Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            androidx.compose.material3.TextButton(onClick = onOpenSettings) { Text("Open data settings") }
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Text("•  $text", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 2.dp))
}
