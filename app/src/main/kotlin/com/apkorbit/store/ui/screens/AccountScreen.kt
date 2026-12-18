package com.apkorbit.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apkorbit.store.R
import com.apkorbit.store.data.settings.AppLanguage
import com.apkorbit.store.ui.theme.ThemeChoice
import com.apkorbit.store.ui.theme.ThemeState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import java.io.File
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.BugReport
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.Vibration
import com.apkorbit.store.ui.components.bouncyClick
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.ViewCompact
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.PhoneAndroid
import com.aurora.gplayapi.device.DeviceProfile
import com.aurora.gplayapi.device.DeviceRegistry
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import coil3.compose.AsyncImage

@Composable
fun AccountScreen(
    onAddAccount: () -> Unit,
    contentPadding: PaddingValues,
    onHistory: () -> Unit = {},
    onSettings: () -> Unit = {},
    onPrivacy: () -> Unit = {},
) {
    val g = graph
    val accounts by g.accounts.accounts.collectAsState()
    val active by g.accounts.active.collectAsState()

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.account_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Box(Modifier.size(44.dp).glass(CircleShape).bouncyClick(onClick = onSettings), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Settings, null)
            }
        }

        // Hero card for the active identity
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large, strong = true).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val a = active
            if (a != null) {
                Avatar(a, 72)
                Spacer(Modifier.height(10.dp))
                Text(a.displayName, style = MaterialTheme.typography.titleMedium)
                Text(a.email, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.account_via_microg), style = MaterialTheme.typography.labelMedium, color = OrbitColors.Teal)
            }
        }

        SectionTitle(stringResource(R.string.account_accounts))
        accounts.forEach { account ->
            AccountRow(
                account = account,
                isActive = account.email == active?.email,
                onClick = { g.accounts.switchTo(account.email) },
                onRemove = { g.accounts.remove(account.email) },
            )
        }
        ActionRow(Icons.Rounded.Add, stringResource(R.string.account_add), onAddAccount)

        Spacer(Modifier.height(12.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large)) {
            NavRow(Icons.Rounded.Settings, stringResource(R.string.account_settings), stringResource(R.string.settings_subtitle), onSettings)
            Divider()
            NavRow(Icons.Rounded.History, stringResource(R.string.history_title), null, onHistory)
            Divider()
            NavRow(Icons.Rounded.Shield, stringResource(R.string.privacy_dash_title), stringResource(R.string.privacy_dash_subtitle), onPrivacy)
        }
    }
}

/** Every setting in one tidy place, grouped like a phone's own Settings. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val g = graph
    val activity = androidx.activity.compose.LocalActivity.current
    val companionInstalled = remember { g.microg.isCompanionInstalled() }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var largeWarnMb by remember { mutableStateOf(g.settings.largeDownloadWarnMb) }
    var speedKbps by remember { mutableStateOf(g.settings.speedLimitKbps) }
    val deviceProfile = remember { g.settings.deviceProfileId?.let { id -> runCatching { DeviceRegistry.byId(id) }.getOrNull() } }

    Column(Modifier.fillMaxSize()) {
        BackBar(stringResource(R.string.account_settings), onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {

            // ---- Appearance
            SectionTitle(stringResource(R.string.account_appearance))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingButton(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.settings_theme),
                    value = stringResource(themeName(ThemeState.choice)),
                    modifier = Modifier.weight(1f),
                ) { sheet = Sheet.THEME }
                SettingButton(
                    icon = Icons.Rounded.Translate,
                    title = stringResource(R.string.account_language),
                    value = g.settings.language.nativeName,
                    modifier = Modifier.weight(1f),
                ) { sheet = Sheet.LANGUAGE }
            }
            Spacer(Modifier.height(12.dp))
            DisplayCard(
                textScale = com.apkorbit.store.ui.theme.DisplayState.textScale,
                compact = com.apkorbit.store.ui.theme.DisplayState.compact,
                onText = { g.settings.textScale = it; com.apkorbit.store.ui.theme.DisplayState.textScale = it },
                onCompact = { g.settings.compact = it; com.apkorbit.store.ui.theme.DisplayState.compact = it },
            )

            // ---- Updates & downloads
            SectionTitle(stringResource(R.string.settings_section_updates))
            var auto by remember { mutableStateOf(g.settings.autoUpdate) }
            var wifiOnly by remember { mutableStateOf(g.settings.autoUpdateWifiOnly) }
            var smallest by remember { mutableStateOf(g.settings.smallestFirst) }
            val reschedule = { activity?.let { com.apkorbit.store.notify.UpdateCheckWorker.schedule(it) } }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large)) {
                ToggleRow(Icons.Rounded.Autorenew, stringResource(R.string.settings_auto_update), stringResource(R.string.settings_auto_update_body), auto) {
                    auto = it; g.settings.autoUpdate = it; reschedule()
                }
                androidx.compose.animation.AnimatedVisibility(auto) {
                    ToggleRow(Icons.Rounded.Wifi, stringResource(R.string.settings_wifi_only), null, wifiOnly, indent = true) {
                        wifiOnly = it; g.settings.autoUpdateWifiOnly = it; reschedule()
                    }
                }
                Divider()
                var prefetch by remember { mutableStateOf(g.settings.prefetchUpdates) }
                ToggleRow(Icons.Rounded.CloudDownload, stringResource(R.string.settings_prefetch), stringResource(R.string.settings_prefetch_body), prefetch) {
                    prefetch = it; g.settings.prefetchUpdates = it; reschedule()
                }
                Divider()
                ToggleRow(Icons.Rounded.Sort, stringResource(R.string.settings_smallest_first), stringResource(R.string.settings_smallest_first_body), smallest) {
                    smallest = it; g.settings.smallestFirst = it
                }
                Divider()
                var askTrackers by remember { mutableStateOf(g.settings.askOnTrackers) }
                ToggleRow(Icons.Rounded.Shield, stringResource(R.string.settings_ask_trackers), stringResource(R.string.settings_ask_trackers_body), askTrackers) {
                    askTrackers = it; g.settings.askOnTrackers = it
                }
                Divider()
                var downloadWifiOnly by remember { mutableStateOf(g.settings.downloadWifiOnly) }
                ToggleRow(Icons.Rounded.WifiOff, stringResource(R.string.settings_download_wifi_only), stringResource(R.string.settings_download_wifi_only_body), downloadWifiOnly) {
                    downloadWifiOnly = it; g.settings.downloadWifiOnly = it
                    // On: a download running on mobile data stops and waits for Wi-Fi. Off: the
                    // queue decides at once whether it may continue. Either way the pending
                    // wake-up is re-armed so its network constraint follows the new setting.
                    if (it) g.installs.holdForWifiOnly() else g.installs.resumeWaitingForNetwork()
                    com.apkorbit.store.install.ResumeDownloadsWorker.schedule(activity ?: g.appContext)
                }
                Divider()
                ValueRow(
                    Icons.Rounded.DataUsage,
                    stringResource(R.string.settings_large_download),
                    if (largeWarnMb <= 0) stringResource(R.string.settings_large_download_body_off)
                    else stringResource(R.string.settings_large_download_body, largeDownloadLabel(largeWarnMb)),
                    largeDownloadLabel(largeWarnMb),
                ) { sheet = Sheet.LARGE_DOWNLOAD }
                Divider()
                ValueRow(Icons.Rounded.Speed, stringResource(R.string.settings_speed_limit), stringResource(R.string.settings_speed_limit_body), speedLabel(speedKbps)) {
                    sheet = Sheet.SPEED_LIMIT
                }
                Divider()
                ValueRow(
                    Icons.Rounded.PhoneAndroid,
                    stringResource(R.string.settings_device_profile),
                    stringResource(R.string.settings_device_profile_body),
                    deviceProfile?.name ?: stringResource(R.string.device_profile_this_short),
                ) { sheet = Sheet.DEVICE_PROFILE }
                Divider()
                PreviousVersionsRow()
                BackgroundRow()
                CacheRow()
            }

            // ---- Notifications & feel
            SectionTitle(stringResource(R.string.settings_section_notifications))
            var alerts by remember { mutableStateOf(g.settings.updateAlerts) }
            var sound by remember { mutableStateOf(g.settings.installSound) }
            var haptics by remember { mutableStateOf(g.settings.haptics) }
            var badge by remember { mutableStateOf(g.settings.iconBadge) }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large)) {
                ToggleRow(Icons.Rounded.NotificationsActive, stringResource(R.string.settings_notifications), stringResource(R.string.settings_update_alerts), alerts) {
                    alerts = it; g.settings.updateAlerts = it; reschedule()
                }
                Divider()
                ToggleRow(Icons.Rounded.MusicNote, stringResource(R.string.settings_sound), stringResource(R.string.settings_sound_body), sound) {
                    sound = it; g.settings.installSound = it
                    if (it) com.apkorbit.store.system.Feedback.chime(g.appContext)
                }
                Divider()
                ToggleRow(Icons.Rounded.Vibration, stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_body), haptics) {
                    haptics = it; g.settings.haptics = it; com.apkorbit.store.system.Feedback.hapticsOn = it
                }
                Divider()
                ToggleRow(Icons.Rounded.LooksOne, stringResource(R.string.settings_icon_badge), stringResource(R.string.settings_icon_badge_body), badge) {
                    badge = it; g.settings.iconBadge = it; com.apkorbit.store.system.LauncherBadge.refresh(g.appContext)
                }
            }

            // ---- Payments
            SectionTitle(stringResource(R.string.account_payments))
            PaymentsCard(
                companionInstalled = companionInstalled,
                onOpenCompanion = { g.microg.companionSettingsIntent()?.let { activity?.startActivity(it) } },
            )

            // ---- About
            SectionTitle(stringResource(R.string.account_about))
            SelfUpdateCard()
            Spacer(Modifier.height(12.dp))
            CreditsCard()
        }
    }

    when (sheet) {
        Sheet.THEME -> GlassSheet(onDismiss = { sheet = null }, title = stringResource(R.string.settings_theme)) {
            ThemePicker(selected = ThemeState.choice) { choice ->
                ThemeState.choice = choice
                g.settings.theme = choice
                if (g.settings.themedIcon && activity != null) com.apkorbit.store.system.IconSwitcher.request(activity, choice)
            }
            var themedIcon by remember { mutableStateOf(g.settings.themedIcon) }
            ToggleRow(Icons.Rounded.Palette, stringResource(R.string.settings_themed_icon), stringResource(R.string.settings_themed_icon_body), themedIcon) {
                themedIcon = it
                g.settings.themedIcon = it
                activity?.let { a -> com.apkorbit.store.system.IconSwitcher.request(a, if (it) ThemeState.choice else ThemeChoice.ORBIT) }
            }
            // Material You: colors from the device wallpaper (Android 12+ only).
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                var dynamic by remember { mutableStateOf(g.settings.dynamicColor) }
                ToggleRow(Icons.Rounded.Palette, stringResource(R.string.settings_dynamic_color), stringResource(R.string.settings_dynamic_color_body), dynamic) {
                    dynamic = it
                    g.settings.dynamicColor = it
                    ThemeState.dynamic = if (it) com.apkorbit.store.ui.theme.dynamicPalette(g.appContext) else null
                }
            }
        }
        Sheet.LANGUAGE -> GlassSheet(onDismiss = { sheet = null }, title = stringResource(R.string.account_language)) {
            AppLanguage.entries.forEach { language ->
                LanguageRow(language, selected = g.settings.language == language) {
                    sheet = null
                    if (g.settings.language != language) {
                        g.settings.language = language
                        // Re-mint the Play session in the new language, silently, via microG.
                        g.refreshActiveAccount()
                        // Drop screens' cached lists so everything reloads in the new language.
                        (activity as? androidx.activity.ComponentActivity)?.viewModelStore?.clear()
                        activity?.recreate()
                    }
                }
            }
        }
        Sheet.LARGE_DOWNLOAD -> GlassSheet(onDismiss = { sheet = null }, title = stringResource(R.string.settings_large_download)) {
            LARGE_DOWNLOAD_OPTIONS_MB.forEach { mb ->
                OptionRow(largeDownloadLabel(mb), selected = largeWarnMb == mb) {
                    largeWarnMb = mb; g.settings.largeDownloadWarnMb = mb; sheet = null
                }
            }
        }
        Sheet.SPEED_LIMIT -> GlassSheet(onDismiss = { sheet = null }, title = stringResource(R.string.settings_speed_limit)) {
            SPEED_LIMIT_OPTIONS_KBPS.forEach { kbps ->
                OptionRow(speedLabel(kbps), selected = speedKbps == kbps) {
                    speedKbps = kbps; g.settings.speedLimitKbps = kbps; sheet = null
                }
            }
        }
        Sheet.DEVICE_PROFILE -> GlassSheet(onDismiss = { sheet = null }, title = stringResource(R.string.settings_device_profile)) {
            val profiles = remember { runCatching { DeviceRegistry.available() }.getOrDefault(emptyList()).sortedBy { it.name.lowercase() } }
            val current = g.settings.deviceProfileId
            val choose: (String?) -> Unit = { id ->
                sheet = null
                if (id != current) {
                    g.settings.deviceProfileId = id
                    // Play answers per device: drop what was fetched as the old one, re-mint the
                    // session as the new one and reload every screen, like a language change.
                    // The disk cache goes off the main thread; the memory map clears at once.
                    g.scope.launch(kotlinx.coroutines.Dispatchers.IO) { g.store.clearCaches() }
                    g.refreshActiveAccount()
                    (activity as? androidx.activity.ComponentActivity)?.viewModelStore?.clear()
                    activity?.recreate()
                }
            }
            Text(
                stringResource(R.string.device_profile_warning),
                style = MaterialTheme.typography.bodyMedium,
                color = OrbitColors.TextDim,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            OptionRow(stringResource(R.string.device_profile_this), selected = current == null) { choose(null) }
            profiles.forEach { p ->
                OptionRow(deviceProfileLabel(p), selected = current == p.id) { choose(p.id) }
            }
        }
        null -> Unit
    }
}

/** The profile's name, with its model when that adds something short and different. */
private fun deviceProfileLabel(p: DeviceProfile): String {
    val model = runCatching { p.property("Build.MODEL") }.getOrNull()?.trim().orEmpty()
    val show = model.isNotEmpty() && model.length <= 24 && !p.name.contains(model, ignoreCase = true)
    return if (show) "${p.name} \u00b7 \u2066$model\u2069" else p.name
}

/** Off / 50 MB / 100 MB / 200 MB / 500 MB. */
private val LARGE_DOWNLOAD_OPTIONS_MB = listOf(0, 50, 100, 200, 500)

/** Unlimited / 512 KB/s / 1 MB/s / 2 MB/s / 5 MB/s / 10 MB/s. */
private val SPEED_LIMIT_OPTIONS_KBPS = listOf(0, 512, 1024, 2048, 5120, 10240)

@Composable
private fun largeDownloadLabel(mb: Int): String =
    if (mb <= 0) stringResource(R.string.large_download_off) else "\u2066$mb MB\u2069"

@Composable
private fun speedLabel(kbps: Int): String = when {
    kbps <= 0 -> stringResource(R.string.speed_unlimited)
    kbps >= 1024 -> "\u2066${kbps / 1024} MB/s\u2069"
    else -> "\u2066$kbps KB/s\u2069"
}

/** A setting with a current value on the right; tapping opens its picker. */
@Composable
private fun ValueRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String?, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = OrbitColors.Teal)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
        }
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = OrbitColors.Teal)
    }
}

/** One choice in a picker sheet. */
@Composable
private fun OptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        androidx.compose.material3.RadioButton(
            selected = selected,
            onClick = onClick,
            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = OrbitColors.Teal, unselectedColor = OrbitColors.TextDim),
        )
    }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(OrbitColors.Stroke))

/** A row that opens another page. */
@Composable
private fun NavRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = OrbitColors.OnAccent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = OrbitColors.TextDim)
    }
}

private enum class Sheet { THEME, LANGUAGE, LARGE_DOWNLOAD, SPEED_LIMIT, DEVICE_PROFILE }

/** Keep the version each update replaces (to go back to it), with the space it takes and a way to free it. */
@Composable
private fun PreviousVersionsRow() {
    val g = graph
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var keep by remember { mutableStateOf(g.settings.keepPreviousVersion) }
    var size by remember { mutableStateOf<Long?>(null) }
    fun measure() = scope.launch { size = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { g.rollback.totalBytes() } }
    LaunchedEffect(Unit) { measure() }
    ToggleRow(
        Icons.Rounded.History,
        stringResource(R.string.settings_keep_previous),
        stringResource(R.string.settings_keep_previous_body, size?.let { com.apkorbit.store.ui.components.formatBytes(it) } ?: "…"),
        keep,
    ) { keep = it; g.settings.keepPreviousVersion = it }
    if ((size ?: 0) > 0) {
        Text(
            stringResource(R.string.settings_keep_previous_clear),
            style = MaterialTheme.typography.labelLarge, color = OrbitColors.Teal,
            modifier = Modifier.padding(start = 54.dp, bottom = 10.dp).clickable {
                scope.launch {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { g.rollback.deleteAll() }
                    measure()
                }
            }.padding(vertical = 4.dp),
        )
    }
}

/** What the temporary files are made of, measured off the main thread. */
private data class StorageBreakdown(val downloads: Long, val images: Long, val offline: Long, val previous: Long, val other: Long) {
    /** What one tap on "Clear temporary files" removes (previous versions have their own button). */
    val clearable: Long get() = downloads + images + offline + other
    val total: Long get() = clearable + previous
}

private fun File.sizeOnDisk(): Long = if (exists()) walkBottomUp().filter { it.isFile }.sumOf { it.length() } else 0L

/**
 * Temporary files with their size, a breakdown by kind (tap the chevron) and a button to clear them.
 * Clearing keeps running downloads and never touches previous versions.
 */
@Composable
private fun CacheRow() {
    val g = graph
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var breakdown by remember { mutableStateOf<StorageBreakdown?>(null) }
    var freed by remember { mutableStateOf<Long?>(null) }
    var expanded by remember { mutableStateOf(false) }
    fun measure() = scope.launch {
        breakdown = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val cache = context.cacheDir
            val downloads = File(cache, "downloads").sizeOnDisk()
            val images = File(cache, "images").sizeOnDisk()
            val all = cache.sizeOnDisk()
            StorageBreakdown(
                downloads = downloads,
                images = images,
                offline = g.store.diskCacheSize(),
                previous = g.rollback.totalBytes(),
                other = (all - downloads - images).coerceAtLeast(0),
            )
        }
    }
    LaunchedEffect(Unit) { measure() }
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(OrbitColors.Stroke))
    Row(
        Modifier.fillMaxWidth().clickable {
            scope.launch {
                val before = breakdown?.clearable ?: 0
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val busy = g.installs.queue.value.isNotEmpty()
                    context.cacheDir.listFiles()?.forEach { f ->
                        // Keep running downloads.
                        if (!(busy && f.name == "downloads")) f.deleteRecursively()
                    }
                    g.store.clearCaches()
                }
                coil3.SingletonImageLoader.get(context).let { it.memoryCache?.clear(); it.diskCache?.clear() }
                measure().join()
                freed = (before - (breakdown?.clearable ?: 0)).coerceAtLeast(0)
            }
        }.padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.CleaningServices, null, tint = OrbitColors.Teal)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.cache_title), style = MaterialTheme.typography.titleMedium)
            Text(
                freed?.let { stringResource(R.string.cache_freed, com.apkorbit.store.ui.components.formatBytes(it)) }
                    ?: stringResource(R.string.cache_body, breakdown?.let { com.apkorbit.store.ui.components.formatBytes(it.total) } ?: "…"),
                style = MaterialTheme.typography.bodyMedium, color = if (freed != null) OrbitColors.Teal else OrbitColors.TextDim,
            )
        }
        androidx.compose.material3.IconButton(onClick = { expanded = !expanded }) {
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = OrbitColors.TextDim)
        }
    }
    androidx.compose.animation.AnimatedVisibility(expanded && breakdown != null) {
        val b = breakdown ?: return@AnimatedVisibility
        Column(Modifier.padding(start = 54.dp, end = 18.dp, bottom = 10.dp)) {
            StorageLine(stringResource(R.string.storage_downloads), b.downloads)
            StorageLine(stringResource(R.string.storage_images), b.images)
            StorageLine(stringResource(R.string.storage_offline), b.offline)
            StorageLine(stringResource(R.string.storage_previous), b.previous)
            StorageLine(stringResource(R.string.storage_other), b.other)
        }
    }
}

@Composable
private fun StorageLine(label: String, bytes: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, modifier = Modifier.weight(1f))
        Text(com.apkorbit.store.ui.components.formatBytes(bytes), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Text)
    }
}

/** APKOrbit's own updates (from GitHub releases) and a "report a problem" link. */
@Composable
private fun SelfUpdateCard() {
    val g = graph
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val available by g.selfUpdate.available.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var upToDate by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large).padding(vertical = 6.dp)) {
        val release = available
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SystemUpdate, null, tint = if (release != null) OrbitColors.Star else OrbitColors.Teal)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (release != null) stringResource(R.string.self_update_title, release.version) else stringResource(R.string.self_update_check),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        error != null -> error!!
                        release != null -> stringResource(R.string.self_update_current, g.selfUpdate.currentVersion)
                        upToDate -> stringResource(R.string.self_update_latest, g.selfUpdate.currentVersion)
                        else -> stringResource(R.string.self_update_current, g.selfUpdate.currentVersion)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) OrbitColors.Danger else OrbitColors.TextDim,
                )
            }
        }
        if (release != null && release.notes.isNotBlank()) {
            Text(release.notes.take(600), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
                modifier = Modifier.padding(horizontal = 18.dp).fillMaxWidth())
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            when {
                progress != null -> com.apkorbit.store.ui.components.OrbitProgressBar(progress, stringResource(R.string.downloads_downloading), null, null)
                release != null -> com.apkorbit.store.ui.components.GlowButton(stringResource(R.string.self_update_install), {
                    error = null
                    progress = 0f
                    scope.launch {
                        runCatching {
                            val apk = g.selfUpdate.download(release) { progress = it }
                            progress = null
                            g.installs.installLocal(context.packageName, listOf(apk), "APKOrbit")
                        }.onFailure { error = it.message; progress = null }
                    }
                }, Modifier.fillMaxWidth())
                else -> com.apkorbit.store.ui.components.GhostButton(
                    stringResource(if (checking) R.string.details_resolving else R.string.self_update_check),
                    {
                        checking = true; error = null
                        scope.launch {
                            runCatching { g.selfUpdate.check() }
                                .onSuccess { upToDate = it == null }
                                .onFailure { error = it.message }
                            checking = false
                        }
                    },
                    Modifier.fillMaxWidth(),
                )
            }
        }
        Divider()
        NavRow(Icons.Rounded.BugReport, stringResource(R.string.report_title), stringResource(R.string.report_body)) {
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    com.apkorbit.store.system.SelfUpdate.reportUrl(context, g.selfUpdate.currentVersion)))
            }
        }
    }
}

/** Text size (small / normal / large) and compact or comfortable layout. */
@Composable
private fun DisplayCard(textScale: Float, compact: Boolean, onText: (Float) -> Unit, onCompact: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large).padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FormatSize, null, tint = OrbitColors.Teal)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.display_text_size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.9f to R.string.display_small, 1f to R.string.display_normal, 1.15f to R.string.display_large).forEach { (v, label) ->
                FilterChip(stringResource(label), kotlin.math.abs(textScale - v) < 0.01f) { onText(v) }
            }
        }
        ToggleRow(Icons.Rounded.ViewCompact, stringResource(R.string.display_compact), stringResource(R.string.display_compact_body), compact, onChange = onCompact)
    }
}

/**
 * "Work in the background without limits": asks Android to stop battery-optimizing APKOrbit so
 * downloads and auto-updates are not cut off. Shown until granted.
 */
@android.annotation.SuppressLint("BatteryLife")
@Composable
private fun BackgroundRow() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val power = context.getSystemService(android.os.PowerManager::class.java)
    var exempt by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        exempt = power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose { }
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).height(1.dp).background(OrbitColors.Stroke))
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !exempt) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + context.packageName)),
                )
            }.onFailure { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
        }.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.BatteryChargingFull, null, tint = if (exempt) OrbitColors.Teal else OrbitColors.Star)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.background_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(if (exempt) R.string.background_on else R.string.background_off),
                style = MaterialTheme.typography.bodyMedium, color = if (exempt) OrbitColors.TextDim else OrbitColors.Star,
            )
        }
        if (exempt) Text("✓", color = OrbitColors.Teal, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String?,
    checked: Boolean,
    indent: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }
            .padding(start = if (indent) 34.dp else 18.dp, end = 18.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (checked) OrbitColors.Teal else OrbitColors.TextDim)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
        }
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = OrbitColors.OnAccent, checkedTrackColor = OrbitColors.Blue,
                uncheckedThumbColor = OrbitColors.TextDim, uncheckedTrackColor = androidx.compose.ui.graphics.Color.Transparent,
                uncheckedBorderColor = OrbitColors.Stroke,
            ),
        )
    }
}

private fun themeName(choice: ThemeChoice) = when (choice) {
    ThemeChoice.ORBIT -> R.string.theme_orbit
    ThemeChoice.DARK -> R.string.theme_dark
    ThemeChoice.AURORA -> R.string.theme_aurora
    ThemeChoice.OCEAN -> R.string.theme_ocean
    ThemeChoice.SUNSET -> R.string.theme_sunset
    ThemeChoice.DAYLIGHT -> R.string.theme_daylight
}

/** A glass tile showing a setting's current value; tapping opens its picker. */
@Composable
private fun SettingButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(modifier.glass(MaterialTheme.shapes.large, strong = true).clickable(onClick = onClick).padding(16.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = OrbitColors.OnAccent, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
        Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A bottom sheet styled as frosted glass over the theme's backdrop. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(onDismiss: () -> Unit, title: String, content: @Composable () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = OrbitColors.Deep,
        contentColor = OrbitColors.Text,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f),
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = OrbitColors.Stroke) },
    ) {
        Column(Modifier.fillMaxWidth().background(com.apkorbit.store.ui.theme.Glass.Fill).padding(bottom = 32.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp))
            content()
        }
    }
}

/** The theme picker, for the first-run guide. */
@Composable
fun ThemePickerPublic(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit) = ThemePicker(selected, onSelect)

@Composable
private fun ThemePicker(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, selected.ordinal - 1)),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(ThemeChoice.entries.size, key = { ThemeChoice.entries[it].name }) { i ->
            val choice = ThemeChoice.entries[i]
            val p = choice.palette
            val isSelected = choice == selected
            Column(
                Modifier.clip(MaterialTheme.shapes.medium).clickable { onSelect(choice) }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(width = 72.dp, height = 96.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.deep, p.night)))
                        .border(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) androidx.compose.ui.graphics.SolidColor(p.secondary) else androidx.compose.ui.graphics.SolidColor(p.stroke),
                            MaterialTheme.shapes.medium,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    // A mini screen: a glass card and an accent button in that theme's colors.
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(width = 48.dp, height = 30.dp).clip(RoundedCornerShape(8.dp))
                                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.glassTop, p.glassBottom)))
                                .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.rimTop, p.rimBottom)), RoundedCornerShape(8.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier.size(width = 40.dp, height = 12.dp).clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(p.primary, p.secondary))),
                        )
                    }
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.CheckCircle, null, tint = p.secondary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(themeName(choice)), style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) OrbitColors.Text else OrbitColors.TextDim)
            }
        }
    }
}

@Composable
private fun LanguageRow(language: AppLanguage, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(language.nativeName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        androidx.compose.material3.RadioButton(
            selected = selected,
            onClick = onClick,
            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = OrbitColors.Teal, unselectedColor = OrbitColors.TextDim),
        )
    }
}

@Composable
private fun PaymentsCard(companionInstalled: Boolean, onOpenCompanion: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Payments, null, tint = OrbitColors.Teal)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.payments_inapp_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                stringResource(if (companionInstalled) R.string.payments_ready else R.string.payments_missing),
                style = MaterialTheme.typography.labelMedium,
                color = OrbitColors.OnAccent,
                modifier = Modifier.clip(CircleShape)
                    .background(if (companionInstalled) OrbitColors.Teal else OrbitColors.Danger)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(if (companionInstalled) R.string.payments_inapp_body else R.string.payments_companion_missing),
            style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
        )
        if (companionInstalled) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.payments_steps),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                    .background(com.apkorbit.store.ui.theme.Glass.Field).padding(12.dp),
            )
            Spacer(Modifier.height(12.dp))
            com.apkorbit.store.ui.components.GhostButton(stringResource(R.string.payments_open_companion), onOpenCompanion, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.payments_paid_apps), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
    }
}

@Composable
private fun CreditsCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val versionName = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large, strong = true).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        com.apkorbit.store.ui.theme.OrbitMark(Modifier.size(72.dp))
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.about_version, versionName), style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.about_developed_by), style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
        Text(
            DEVELOPER,
            style = MaterialTheme.typography.titleLarge.copy(brush = OrbitColors.Accent),
        )
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.about_copyright, COPYRIGHT_YEAR, DEVELOPER), style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.about_oss),
            style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

const val DEVELOPER = "TweaksDev22"
private const val COPYRIGHT_YEAR = 2026

@Composable
private fun Avatar(account: StoredAccount, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(OrbitColors.Accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(account.displayName.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = OrbitColors.OnAccent)
        if (account.avatarUrl.isNotBlank()) {
            AsyncImage(account.avatarUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp).clip(CircleShape))
        }
    }
}

@Composable
private fun AccountRow(account: StoredAccount, isActive: Boolean, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(account, 40)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(account.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(account.email, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isActive) {
            Text(
                stringResource(R.string.account_active),
                style = MaterialTheme.typography.labelMedium,
                color = OrbitColors.OnAccent,
                modifier = Modifier.clip(CircleShape).background(OrbitColors.Teal).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        TextButton(onClick = onRemove) { Text(stringResource(R.string.account_remove), color = OrbitColors.Danger) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = OrbitColors.Teal, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp))
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = OrbitColors.Blue)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = OrbitColors.TextDim)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
    }
}
