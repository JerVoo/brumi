package com.ritmo.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ritmo.core.model.ReportType
import com.ritmo.core.theme.RitmoTheme
import com.ritmo.core.theme.components.themedSurface
import com.ritmo.core.theme.slots.ActionButtonParams
import com.ritmo.core.theme.slots.ReportTileParams
import com.ritmo.ui.components.SectionTitle

/**
 * The report screen: large tiles in the theme's icons, one tap is enough. [types] is already filtered by
 * the country rules (no enforcement reports in Germany). Sending and subtypes arrive in phase 8.
 */
@Composable
fun ReportSheet(
    onReport: (ReportType) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    types: List<ReportType> = ReportType.reportable,
) {
    val t = RitmoTheme.current
    Column(
        modifier
            .themedSurface()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Melden", Modifier.weight(1f))
            t.slots.actionButton(ActionButtonParams("Sluiten", null, onClose), Modifier)
        }
        types.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { type ->
                    t.slots.reportTile(ReportTileParams(type) { onReport(type) }, Modifier.weight(1f))
                }
                if (pair.size == 1) Row(Modifier.weight(1f)) {}
            }
        }
    }
}
