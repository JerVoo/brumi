package app.brumi.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import app.brumi.core.data.update.AvailableUpdate
import app.brumi.core.theme.BrumiTheme
import app.brumi.core.theme.components.ThemedIcon
import app.brumi.core.theme.components.themedSurface
import app.brumi.core.theme.slots.ActionButtonParams
import app.brumi.core.theme.slots.ButtonEmphasis
import app.brumi.ui.components.SectionTitle
import app.brumi.ui.components.ThemedBackground

/** Shown instead of the app while a newer release exists: the only way on is to download it. */
@Composable
fun UpdateScreen(update: AvailableUpdate, installed: String, onDownload: () -> Unit) {
    val t = BrumiTheme.current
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
            SectionTitle("Nieuwe versie beschikbaar")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemedIcon("file", t.colors.accent, size = 28.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Brumi ${update.version}", style = t.typography.title, color = t.colors.onPanel)
                    Text(
                        "Je gebruikt versie $installed. Download en installeer eerst de nieuwe versie; " +
                            "daarna kun je verder.",
                        style = t.typography.body,
                        color = t.colors.onPanel,
                    )
                }
            }
            t.slots.actionButton(
                ActionButtonParams("Nieuwe versie downloaden", "file", onDownload, ButtonEmphasis.Primary),
                Modifier,
            )
        }
    }
}
