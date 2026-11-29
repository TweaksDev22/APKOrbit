package app.sahab.store.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sahab.store.AppGraph
import app.sahab.store.R
import app.sahab.store.ui.components.Loading
import app.sahab.store.ui.components.Message
import app.sahab.store.ui.components.errorText
import app.sahab.store.ui.graph
import app.sahab.store.ui.theme.SahabColors
import kotlinx.coroutines.launch

class SignInViewModel(private val app: AppGraph) : ViewModel() {
    sealed interface Step {
        data object Web : Step
        data class AskEmail(val token: String) : Step
        data object Working : Step
        data class Failed(val error: Throwable) : Step
        data object Done : Step
    }

    var step by mutableStateOf<Step>(Step.Web)
        private set

    fun onToken(token: String, email: String?) {
        if (step != Step.Web) return
        if (email.isNullOrBlank() || '@' !in email) step = Step.AskEmail(token) else finish(email, token)
    }

    fun finish(email: String, token: String) {
        step = Step.Working
        viewModelScope.launch {
            step = try {
                val account = app.store.signIn(email.trim(), token)
                app.accounts.add(account)
                app.accounts.onboarded = true
                Step.Done
            } catch (e: Exception) {
                Step.Failed(e)
            }
        }
    }

    fun retry() {
        step = Step.Web
    }
}

/**
 * Google's EmbeddedSetup page, the same sign-in Android shows when adding an account. When it
 * sets the `oauth_token` cookie we hand that token to [SignInViewModel]; the password never
 * passes through Sahab.
 */
@Composable
fun SignInScreen(onDone: () -> Unit, onCancel: () -> Unit) {
    val g = graph
    val vm = viewModel { SignInViewModel(g) }

    Column(Modifier.fillMaxSize().background(SahabColors.Night).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, null) }
            Text(stringResource(R.string.sign_in_title), style = MaterialTheme.typography.titleMedium)
        }
        when (val step = vm.step) {
            SignInViewModel.Step.Web, is SignInViewModel.Step.AskEmail -> {
                GoogleSignInWebView(onToken = vm::onToken)
                if (step is SignInViewModel.Step.AskEmail) EmailDialog(onConfirm = { vm.finish(it, step.token) }, onDismiss = onCancel)
            }
            SignInViewModel.Step.Working -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Loading(Modifier)
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.sign_in_working), color = SahabColors.TextDim)
                }
            }
            is SignInViewModel.Step.Failed -> Message(stringResource(R.string.sign_in_failed, errorText(step.error))) {
                TextButton(onClick = vm::retry) { Text(stringResource(R.string.sign_in_retry), color = SahabColors.Teal) }
            }
            SignInViewModel.Step.Done -> LaunchedEffect(Unit) { onDone() }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun GoogleSignInWebView(onToken: (token: String, email: String?) -> Unit) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            val cookies = CookieManager.getInstance()
            cookies.removeAllCookies(null) // A fresh page each time, so "add account" really adds one.
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        val token = cookies.getCookie(ACCOUNTS_URL)
                            ?.split(';')
                            ?.map { it.trim() }
                            ?.firstOrNull { it.startsWith("oauth_token=") }
                            ?.substringAfter('=')
                            ?: return
                        view.evaluateJavascript(EMAIL_JS) { raw ->
                            val email = raw?.trim('"')?.takeIf { it != "null" }
                            onToken(token, email)
                        }
                    }
                }
                loadUrl(EMBEDDED_SETUP)
            }
        },
    )
}

@Composable
private fun EmailDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var email by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sign_in_email_title)) },
        text = {
            Column {
                Text(stringResource(R.string.sign_in_email_body))
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = email, onValueChange = { email = it }, singleLine = true, modifier = Modifier.padding(top = 4.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(email) }, enabled = '@' in email) { Text(stringResource(R.string.sign_in)) }
        },
    )
}

private const val ACCOUNTS_URL = "https://accounts.google.com"
private const val EMBEDDED_SETUP = "https://accounts.google.com/EmbeddedSetup"

/** Best effort: the page shows the account's address in one of these places after sign-in. */
private const val EMAIL_JS = """
(function() {
  var el = document.querySelector('[data-email]');
  if (el) return el.getAttribute('data-email');
  el = document.getElementById('profileIdentifier');
  if (el) return el.textContent;
  var m = document.body && document.body.innerText.match(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/);
  return m ? m[0] : null;
})();
"""
