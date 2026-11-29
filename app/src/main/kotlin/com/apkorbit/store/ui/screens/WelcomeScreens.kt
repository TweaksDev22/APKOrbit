package com.apkorbit.store.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.apkorbit.store.R
import com.apkorbit.store.ui.components.GhostButton
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.ThemeState
import com.apkorbit.store.ui.theme.glass
import kotlinx.coroutines.launch

/** First run, right after sign-in: theme, notifications and background, payments. */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val g = graph
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
    val askNotifications = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    val finish = {
        g.settings.onboardingDone = true
        g.settings.lastSeenVersion = g.selfUpdate.currentVersion
        onDone()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = finish) { Text(stringResource(R.string.welcome_skip), color = OrbitColors.TextDim) }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                when (page) {
                    0 -> {
                        Step(Icons.Rounded.Palette, R.string.welcome_theme_title, R.string.welcome_theme_body)
                        ThemePickerPublic(ThemeState.choice) { choice ->
                            ThemeState.choice = choice
                            g.settings.theme = choice
                            if (g.settings.themedIcon && activity != null) com.apkorbit.store.system.IconSwitcher.request(activity, choice)
                        }
                    }
                    1 -> {
                        Step(Icons.Rounded.NotificationsActive, R.string.welcome_notif_title, R.string.welcome_notif_body)
                        GlowButton(stringResource(R.string.welcome_notif_allow), {
                            if (android.os.Build.VERSION.SDK_INT >= 33) askNotifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(24.dp))
                        Step(Icons.Rounded.BatteryChargingFull, R.string.background_title, R.string.background_off)
                        GhostButton(stringResource(R.string.welcome_background_allow), {
                            runCatching {
                                @android.annotation.SuppressLint("BatteryLife")
                                val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + context.packageName))
                                context.startActivity(intent)
                            }
                        }, Modifier.fillMaxWidth())
                    }
                    else -> {
                        Step(Icons.Rounded.Payments, R.string.payments_inapp_title, R.string.payments_steps)
                        GhostButton(stringResource(R.string.payments_open_companion), {
                            g.microg.companionSettingsIntent()?.let { runCatching { context.startActivity(it) } }
                        }, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 22.dp else 8.dp, 8.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) OrbitColors.Teal else OrbitColors.Stroke))
                }
            }
            GlowButton(
                stringResource(if (pager.currentPage == 2) R.string.welcome_start else R.string.welcome_next),
                { if (pager.currentPage == 2) finish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            )
        }
    }
}

@Composable
private fun Step(icon: ImageVector, title: Int, body: Int) {
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp).glass(MaterialTheme.shapes.large).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = OrbitColors.OnAccent)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = OrbitColors.TextDim, textAlign = TextAlign.Center)
    }
}

/**
 * "What's new" after APKOrbit updated: the release notes of this version from GitHub, or a short
 * built-in note when offline. Shown once per version.
 */
@Composable
fun WhatsNewSheet(onDismiss: () -> Unit) {
    val g = graph
    val version = g.selfUpdate.currentVersion
    var notes by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(version) { notes = runCatching { g.selfUpdate.notesFor(version) }.getOrNull() }
    GlassSheet(onDismiss = onDismiss, title = stringResource(R.string.whats_new_title, version)) {
        Text(
            notes?.ifBlank { null } ?: stringResource(R.string.whats_new_fallback),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        GlowButton(stringResource(R.string.whats_new_ok), onDismiss, Modifier.padding(horizontal = 20.dp).fillMaxWidth())
    }
}
