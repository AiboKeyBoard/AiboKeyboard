package com.aibokey.keyboard.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.auth.AuthState
import com.aibokey.keyboard.ui.components.AppScaffold
import kotlinx.coroutines.launch

@Composable
fun SignInScreen(onBack: () -> Unit, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val auth = context.appContainer.authRepository
    val state by auth.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    AppScaffold(title = "Sign in", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Sign in with Google to translate with your free daily quota, or upgrade to Plus.",
                style = MaterialTheme.typography.bodyLarge,
            )
            when (val s = state) {
                is AuthState.Loading -> CircularProgressIndicator()
                is AuthState.SignedIn -> {
                    Text("Signed in as ${s.me.email}")
                    Button(onClick = onSignedIn, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
                }
                is AuthState.Error -> Text(s.message, color = MaterialTheme.colorScheme.error)
                AuthState.SignedOut -> Unit
            }
            Button(
                onClick = {
                    scope.launch {
                        auth.signInWithGoogle().onSuccess { onSignedIn() }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = state !is AuthState.Loading,
            ) { Text("Continue with Google") }
            TextButton(onClick = onBack) { Text("Not now") }
        }
    }
}
