package com.aibokey.keyboard.ui.subscription

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.auth.AuthState
import com.aibokey.keyboard.billing.BillingManager
import com.aibokey.keyboard.ui.components.AppScaffold
import com.aibokey.keyboard.ui.components.SectionTitle
import kotlinx.coroutines.launch

@Composable
fun PaywallScreen(onBack: () -> Unit, onNeedSignIn: () -> Unit) {
    val context = LocalContext.current
    val container = context.appContainer
    val authState by container.authRepository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        container.authRepository.restoreSession()
        container.billingManager.startConnection {
            scope.launch { container.billingManager.queryProductDetails() }
        }
    }

    val me = (authState as? AuthState.SignedIn)?.me
    val details by container.billingManager.productDetails.collectAsStateWithLifecycle()

    AppScaffold(title = "Plan & quota", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (me == null) {
                Text("Sign in to see your plan and remaining translations.")
                Button(onClick = onNeedSignIn, modifier = Modifier.fillMaxWidth()) { Text("Sign in") }
                return@Column
            }

            SectionTitle("Current plan")
            Text(me.plan.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.headlineSmall)
            me.email.takeIf { it.isNotBlank() }?.let { Text(it) }

            val chat = me.quota["chat"]
            val screen = me.quota["screen"]
            if (chat != null) {
                SectionTitle("Chat translations")
                Text("${chat.remaining} of ${chat.limit} remaining")
                if (chat.limit > 0) {
                    LinearProgressIndicator(
                        progress = { (chat.used.toFloat() / chat.limit).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Resets ${chat.resetsAt}", style = MaterialTheme.typography.bodySmall)
            }
            if (screen != null) {
                SectionTitle("Screen translations")
                if (screen.limit <= 0) {
                    Text("Included with Plus")
                } else {
                    Text("${screen.remaining} of ${screen.limit} remaining")
                    LinearProgressIndicator(
                        progress = { (screen.used.toFloat() / screen.limit).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (me.plan != "plus") {
                SectionTitle("Upgrade to Plus")
                Text("Higher monthly chat quota and screen translation.")
                val offers = details?.subscriptionOfferDetails.orEmpty()
                offers.forEach { offer ->
                    val price = offer.pricingPhases.pricingPhaseList.firstOrNull()?.formattedPrice ?: ""
                    val label = when (offer.basePlanId) {
                        BillingManager.BASE_PLAN_MONTHLY -> "Monthly $price"
                        BillingManager.BASE_PLAN_YEARLY -> "Yearly $price"
                        else -> "${offer.basePlanId} $price"
                    }
                    Button(
                        onClick = {
                            val activity = context as? Activity ?: return@Button
                            busy = true
                            scope.launch {
                                val result = container.billingManager.launchSubscription(activity, offer.basePlanId)
                                message = result.fold(
                                    onSuccess = { "You're on Plus." },
                                    onFailure = { it.message },
                                )
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(label) }
                }
                if (offers.isEmpty()) {
                    Text("Loading Play Store prices…", style = MaterialTheme.typography.bodyMedium)
                }
            }

            OutlinedButton(
                onClick = {
                    busy = true
                    scope.launch {
                        message = container.billingManager.restorePurchases().fold(
                            onSuccess = { if (it == null) "No active subscription found." else "Purchases restored." },
                            onFailure = { it.message },
                        )
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
            ) { Text("Restore purchases") }

            TextButtonLink("Manage subscription") {
                context.startActivity(
                    Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://play.google.com/store/account/subscriptions"),
                    ),
                )
            }

            message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
private fun TextButtonLink(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label)
    }
}
