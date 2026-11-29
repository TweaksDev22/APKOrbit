package app.sahab.store.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sahab.store.R
import app.sahab.store.ui.components.GhostButton
import app.sahab.store.ui.components.GlowButton
import app.sahab.store.ui.theme.SahabColors

@Composable
fun OnboardingScreen(onSignIn: () -> Unit, onSkip: () -> Unit) {
    Box(Modifier.fillMaxSize().background(SahabColors.Sky)) {
        // Soft glow behind the logo
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = 90.dp).size(220.dp)
                .blur(80.dp).clip(CircleShape).background(SahabColors.Accent),
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(72.dp))
            Box(Modifier.size(112.dp).clip(CircleShape).background(SahabColors.Card), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CloudDownload, null, tint = SahabColors.Teal, modifier = Modifier.size(60.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.titleMedium, color = SahabColors.Teal)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.onboarding_body),
                style = MaterialTheme.typography.bodyLarge,
                color = SahabColors.TextDim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(32.dp))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
                Point(Icons.Rounded.TravelExplore, stringResource(R.string.onboarding_point_1))
                Point(Icons.Rounded.Group, stringResource(R.string.onboarding_point_2))
                Point(Icons.Rounded.Update, stringResource(R.string.onboarding_point_3))
            }
            Spacer(Modifier.weight(1f))
            GlowButton(stringResource(R.string.onboarding_sign_in), onSignIn, Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            GhostButton(stringResource(R.string.onboarding_skip), onSkip, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Point(icon: ImageVector, text: String) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(SahabColors.Card).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = SahabColors.Blue)
        Spacer(Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
