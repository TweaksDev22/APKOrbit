package app.sahab.store.ui.screens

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
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.VisibilityOff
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
import app.sahab.store.R
import app.sahab.store.billing.PurchaseBridge
import app.sahab.store.data.play.StoredAccount
import app.sahab.store.ui.graph
import app.sahab.store.ui.theme.SahabColors
import coil3.compose.AsyncImage

@Composable
fun AccountScreen(onAddAccount: () -> Unit, contentPadding: PaddingValues) {
    val g = graph
    val accounts by g.accounts.accounts.collectAsState()
    val active by g.accounts.active.collectAsState()
    val paymentRoute = remember { g.purchases.availableRoute() }

    Column(
        Modifier.fillMaxSize().background(SahabColors.Sky).statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp),
    ) {
        Text(stringResource(R.string.account_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(20.dp, 16.dp))

        // Hero card for the active identity
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(MaterialTheme.shapes.large)
                .background(SahabColors.Card).border(1.dp, SahabColors.Stroke, MaterialTheme.shapes.large).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val a = active
            if (a == null) {
                Icon(Icons.Rounded.VisibilityOff, null, tint = SahabColors.Teal, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.account_anonymous), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.account_anonymous_body), style = MaterialTheme.typography.bodyMedium, color = SahabColors.TextDim)
            } else {
                Avatar(a, 72)
                Spacer(Modifier.height(10.dp))
                Text(a.displayName, style = MaterialTheme.typography.titleMedium)
                Text(a.email, style = MaterialTheme.typography.bodyMedium, color = SahabColors.TextDim)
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
        if (active != null) ActionRow(Icons.Rounded.VisibilityOff, stringResource(R.string.account_use_anonymous)) { g.accounts.useAnonymous() }

        SectionTitle(stringResource(R.string.account_payments))
        InfoRow(
            Icons.Rounded.Payments,
            stringResource(if (paymentRoute == PurchaseBridge.Route.MICROG) R.string.account_payments_microg else R.string.account_payments_web),
        )

        SectionTitle(stringResource(R.string.account_about))
        InfoRow(Icons.Rounded.Cloud, stringResource(R.string.account_about_body))
    }
}

@Composable
private fun Avatar(account: StoredAccount, size: Int) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(SahabColors.Accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(account.displayName.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = SahabColors.Night)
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
            Text(account.email, style = MaterialTheme.typography.bodyMedium, color = SahabColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isActive) {
            Text(
                stringResource(R.string.account_active),
                style = MaterialTheme.typography.labelMedium,
                color = SahabColors.Night,
                modifier = Modifier.clip(CircleShape).background(SahabColors.Teal).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        TextButton(onClick = onRemove) { Text(stringResource(R.string.account_remove), color = SahabColors.Danger) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = SahabColors.Teal, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp))
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = SahabColors.Blue)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = SahabColors.TextDim)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = SahabColors.TextDim)
    }
}
