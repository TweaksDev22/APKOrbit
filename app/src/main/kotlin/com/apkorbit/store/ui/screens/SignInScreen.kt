package com.apkorbit.store.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.microg.MicrogAccounts
import com.apkorbit.store.ui.components.GhostButton
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.errorText
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.OrbitMark
import com.apkorbit.store.ui.theme.glass
import kotlinx.coroutines.launch

class SignInViewModel(private val app: AppGraph) : ViewModel() {
    sealed interface Step {
        data object Idle : Step
        data class Working(val email: String?) : Step
        /** microG could not issue the Play token: confirm once on Google's own sign-in page. */
        data class Confirm(val email: String) : Step
        data class Failed(val error: Throwable) : Step
        data object Done : Step
    }

    var step by mutableStateOf<Step>(Step.Idle)
        private set
    var microgInstalled by mutableStateOf(app.microg.isInstalled())
        private set

    fun recheckMicrog() {
        microgInstalled = app.microg.isInstalled()
    }

    /** An account picked from microG, or one signed in to APKOrbit before. */
    fun signIn(activity: Activity, email: String) {
        if (step is Step.Working) return
        if (app.accounts.accounts.value.any { it.email == email }) {
            app.accounts.switchTo(email)
            app.refreshActiveAccount()
            step = Step.Done
            return
        }
        step = Step.Working(email)
        viewModelScope.launch {
            step = try {
                val token = app.microg.playToken(email, activity)
                app.accounts.add(app.store.signIn(email, token))
                Step.Done
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: android.accounts.OperationCanceledException) {
                Step.Idle
            } catch (e: Exception) {
                // Stock microG asks Google with APKOrbit's own signature, which Google refuses
                // (UNREGISTERED_ON_API_CONSOLE). Fall back to a one-time confirmation.
                Step.Confirm(email)
            }
        }
    }

    /** Google's sign-in page set its `oauth_token` cookie. */
    fun onGoogleCookie(pickedEmail: String, pageEmail: String?, cookie: String) {
        if (step !is Step.Confirm) return
        val email = pageEmail?.takeIf { '@' in it } ?: pickedEmail
        step = Step.Working(email)
        viewModelScope.launch {
            step = try {
                app.accounts.add(app.store.signInWithGoogleCookie(email, cookie))
                Step.Done
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Step.Failed(e)
            }
        }
    }

    /** microG's own "add Google account" screen, then sign in with the new account. */
    fun addAccount(activity: Activity) {
        if (step is Step.Working) return
        step = Step.Working(null)
        viewModelScope.launch {
            try {
                val email = app.microg.addAccount(activity)
                step = Step.Idle
                signIn(activity, email)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: android.accounts.OperationCanceledException) {
                step = Step.Idle
            } catch (e: Exception) {
                step = Step.Failed(e)
            }
        }
    }

    fun cancelConfirm() {
        step = Step.Idle
    }
}

/**
 * The first screen: APKOrbit is always signed in. The user picks a Google account that microG
 * already has, one signed in to APKOrbit before, or adds a new one in microG.
 */
@Composable
fun SignInScreen(onDone: () -> Unit, onCancel: (() -> Unit)? = null) {
    val g = graph
    val vm = viewModel { SignInViewModel(g) }
    val activity = LocalActivity.current
    val context = LocalContext.current
    val saved by g.accounts.accounts.collectAsState()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && email != null && activity != null) vm.signIn(activity, email)
    }

    if (vm.step == SignInViewModel.Step.Done) LaunchedEffect(Unit) { onDone() }

    (vm.step as? SignInViewModel.Step.Confirm)?.let { confirm ->
        ConfirmWithGoogle(
            email = confirm.email,
            onCookie = { pageEmail, cookie -> vm.onGoogleCookie(confirm.email, pageEmail, cookie) },
            onCancel = vm::cancelConfirm,
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (onCancel != null) {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.details_cancel),
                        color = OrbitColors.TextDim,
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onCancel).padding(8.dp),
                    )
                }
            }
            Spacer(Modifier.height(48.dp))
            OrbitLogo()
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.sign_in_tagline), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Teal)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.sign_in_body),
                style = MaterialTheme.typography.bodyLarge,
                color = OrbitColors.TextDim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))

            when (val step = vm.step) {
                is SignInViewModel.Step.Working -> {
                    Loading(Modifier.height(80.dp))
                    Text(
                        if (step.email != null) stringResource(R.string.sign_in_working_as, step.email) else stringResource(R.string.sign_in_working),
                        color = OrbitColors.TextDim,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> if (!vm.microgInstalled) {
                    MicrogMissing(
                        onDownload = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MicrogAccounts.DOWNLOAD_URL)))
                        },
                        onRetry = vm::recheckMicrog,
                    )
                } else {
                    if (step is SignInViewModel.Step.Failed) {
                        Text(
                            stringResource(R.string.sign_in_failed, errorText(step.error)),
                            color = OrbitColors.Danger,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                    if (saved.isNotEmpty()) {
                        Text(
                            stringResource(R.string.sign_in_saved),
                            style = MaterialTheme.typography.labelLarge,
                            color = OrbitColors.Teal,
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            saved.forEach { account ->
                                SavedAccount(account) { activity?.let { vm.signIn(it, account.email) } }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                    GlowButton(
                        stringResource(R.string.sign_in_choose),
                        { picker.launch(g.microg.chooseAccountIntent()) },
                        Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    GhostButton(
                        stringResource(R.string.sign_in_add),
                        { activity?.let(vm::addAccount) },
                        Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        stringResource(R.string.sign_in_privacy),
                        style = MaterialTheme.typography.labelMedium,
                        color = OrbitColors.TextDim,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun OrbitLogo() {
    Box(Modifier.size(150.dp).glass(CircleShape, strong = true), contentAlignment = Alignment.Center) {
        OrbitMark(Modifier.size(150.dp))
    }
}

@Composable
private fun SavedAccount(account: StoredAccount, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
            Text(account.displayName.take(1).uppercase(), color = OrbitColors.Night, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(account.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(account.email, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronLeft, null, tint = OrbitColors.TextDim)
    }
}

@Composable
private fun MicrogMissing(onDownload: () -> Unit, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.microg_missing_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.microg_missing_body), color = OrbitColors.TextDim, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        GlowButton(stringResource(R.string.microg_download), onDownload, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        GhostButton(stringResource(R.string.microg_retry), onRetry, Modifier.fillMaxWidth())
    }
}

/**
 * Google's EmbeddedSetup page, the same sign-in Android shows when adding an account. The password
 * goes to Google only; APKOrbit just reads the `oauth_token` cookie the page sets at the end.
 */
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ConfirmWithGoogle(email: String, onCookie: (pageEmail: String?, cookie: String) -> Unit, onCancel: () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp).glass(MaterialTheme.shapes.medium).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.confirm_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.confirm_body, email), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            }
            Text(
                stringResource(R.string.details_cancel),
                color = OrbitColors.Teal,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onCancel).padding(8.dp),
            )
        }
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp).clip(MaterialTheme.shapes.large),
            factory = { ctx ->
                val cookies = android.webkit.CookieManager.getInstance()
                cookies.removeAllCookies(null)
                android.webkit.WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    var delivered = false
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun onPageFinished(view: android.webkit.WebView, url: String) {
                            if (delivered) return
                            val cookie = cookies.getCookie("https://accounts.google.com")
                                ?.split(';')?.map { it.trim() }
                                ?.firstOrNull { it.startsWith("oauth_token=") }
                                ?.substringAfter('=')
                                ?: return
                            delivered = true
                            view.evaluateJavascript(EMAIL_JS) { raw -> onCookie(raw?.trim('"')?.takeIf { it != "null" }, cookie) }
                        }
                    }
                    loadUrl("https://accounts.google.com/EmbeddedSetup")
                }
            },
        )
    }
}

/** Best effort: the address of the account that just signed in, if the page shows it. */
private const val EMAIL_JS = """
(function() {
  var el = document.querySelector('[data-email]');
  if (el) return el.getAttribute('data-email');
  el = document.getElementById('profileIdentifier');
  if (el) return el.textContent;
  return null;
})();
"""
