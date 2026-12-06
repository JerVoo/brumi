package com.ritmo.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.SurfaceRole
import com.ritmo.core.theme.components.ThemedIcon
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.ButtonEmphasis
import com.ritmo.ui.components.SectionTitle
import com.ritmo.ui.components.ThemedBackground

/** First run: explains why the app needs location and notifications, shows the disclaimer, then asks. */
@Composable
fun OnboardingRoute(onDone: () -> Unit) {
    val permissions =
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    // The app works without permissions too (map without own position), so continue whatever the answer.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onDone() }
    OnboardingScreen(onAllow = { launcher.launch(permissions) }, onLater = onDone)
}

@Composable
fun OnboardingScreen(onAllow: () -> Unit, onLater: () -> Unit) {
    val t = RitmoTheme.current
    ThemedBackground(Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .safeDrawingPadding()
                    .padding(16.dp)
                    .widthIn(max = 560.dp)
                    .themedSurface()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionTitle("Welkom bij Ritmo")
            Explanation(
                iconKey = "locate",
                title = "Je locatie, alleen tijdens gebruik",
                text =
                    "Ritmo gebruikt je precieze locatie om je op de kaart te tonen en je de weg te wijzen. " +
                        "Je ritten blijven op je telefoon en worden niet op onze server bewaard.",
            )
            Explanation(
                iconKey = "volume",
                title = "Meldingen tijdens het navigeren",
                text = "Zo zie je de volgende afslag ook als het scherm uit staat of je een andere app gebruikt.",
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .themedSurface(
                        SurfaceRole.Warning,
                        shape = t.shapes.controlShape,
                        withEffect = false,
                    ).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThemedIcon("report", t.colors.onWarning, size = 26.dp)
                Text(
                    "Blijf zelf op verkeersborden letten. Snelheden, flitsers en meldingen kunnen afwijken van de situatie op de weg.",
                    style = t.typography.body,
                    color = t.colors.onWarning,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                t.slots.actionButton(ActionButtonParams("Later", null, onLater), Modifier.weight(1f))
                t.slots.actionButton(
                    ActionButtonParams("Toestaan", null, onAllow, ButtonEmphasis.Primary),
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Explanation(iconKey: String, title: String, text: String) {
    val t = RitmoTheme.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ThemedIcon(iconKey, t.colors.accent, size = 28.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = t.typography.title, color = t.colors.onPanel)
            Text(text, style = t.typography.body, color = t.colors.onPanel)
        }
    }
}
