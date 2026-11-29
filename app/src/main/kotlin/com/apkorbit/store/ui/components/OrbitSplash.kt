package com.apkorbit.store.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.apkorbit.store.R
import com.apkorbit.store.ui.theme.OrbitBackground
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.OrbitMark
import kotlinx.coroutines.launch

/** The opening: the glass planet grows in, its satellite completes an orbit, the name fades up. */
@Composable
fun OrbitSplash(onFinished: () -> Unit) {
    val grow = remember { Animatable(0.6f) }
    val fade = remember { Animatable(0f) }
    val orbit = remember { Animatable(-160f) }
    val title = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        launch { fade.animateTo(1f, tween(450)) }
        launch { orbit.animateTo(200f, tween(1300, easing = LinearEasing)) }
        launch { kotlinx.coroutines.delay(350); title.animateTo(1f, tween(500)) }
        kotlinx.coroutines.delay(1450)
        onFinished()
    }
    OrbitBackground {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                OrbitMark(
                    Modifier.size(190.dp).graphicsLayer { scaleX = grow.value; scaleY = grow.value; alpha = fade.value },
                    satelliteAngle = orbit.value,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.graphicsLayer { alpha = title.value; translationY = (1 - title.value) * 24f },
                )
            }
            Text(
                stringResource(R.string.sign_in_credit),
                style = MaterialTheme.typography.labelLarge.copy(brush = OrbitColors.Accent),
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 28.dp)
                    .graphicsLayer { alpha = title.value },
            )
        }
    }
}
