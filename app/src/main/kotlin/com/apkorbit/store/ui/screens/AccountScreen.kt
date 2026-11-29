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
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import coil3.compose.AsyncImage

@Composable
fun AccountScreen(onAddAccount: () -> Unit, contentPadding: PaddingValues) {
    val g = graph
    val accounts by g.accounts.accounts.collectAsState()
    val active by g.accounts.active.collectAsState()
    val companionInstalled = remember { g.microg.isCompanionInstalled() }
    val activity = androidx.activity.compose.LocalActivity.current

    Column(
        Modifier.fillMaxSize().statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
    ) {
        Text(stringResource(R.string.account_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(20.dp, 16.dp))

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

        SectionTitle(stringResource(R.string.account_appearance))
        ThemePicker(selected = ThemeState.choice) { choice ->
            ThemeState.choice = choice
            g.settings.theme = choice
        }

        SectionTitle(stringResource(R.string.account_language))
        AppLanguage.entries.forEach { language ->
            LanguageRow(language, selected = g.settings.language == language) {
                if (g.settings.language != language) {
                    g.settings.language = language
                    activity?.recreate()
                }
            }
        }

        SectionTitle(stringResource(R.string.account_payments))
        PaymentsCard(
            companionInstalled = companionInstalled,
            onOpenCompanion = { g.microg.companionSettingsIntent()?.let { activity?.startActivity(it) } },
        )

        SectionTitle(stringResource(R.string.account_about))
        CreditsCard()
    }
}

@Composable
private fun ThemePicker(selected: ThemeChoice, onSelect: (ThemeChoice) -> Unit) {
    val names = mapOf(
        ThemeChoice.ORBIT to R.string.theme_orbit,
        ThemeChoice.AURORA to R.string.theme_aurora,
        ThemeChoice.OCEAN to R.string.theme_ocean,
        ThemeChoice.SUNSET to R.string.theme_sunset,
        ThemeChoice.DAYLIGHT to R.string.theme_daylight,
    )
    androidx.compose.foundation.lazy.LazyRow(
        state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, selected.ordinal - 1)),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(ThemeChoice.entries.size) { i ->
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
                Text(stringResource(names.getValue(choice)), style = MaterialTheme.typography.labelMedium,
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
