package ch.mcfx.urs.body

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ch.mcfx.urs.R
import ch.mcfx.urs.data.local.BodyMeasurementEntity
import ch.mcfx.urs.ui.components.UrsCard
import ch.mcfx.urs.ui.components.UrsFab
import ch.mcfx.urs.ui.components.UrsProgressIndicator
import ch.mcfx.urs.ui.components.UrsText
import ch.mcfx.urs.ui.components.ursScreenContentPadding
import ch.mcfx.urs.ui.theme.UrsTheme
import ch.mcfx.urs.ui.tokens.Radius
import ch.mcfx.urs.ui.tokens.Spacing
import java.util.Locale

private val FabIconStyle = TextStyle(fontSize = 28.sp)

@Composable
fun BodyScreen(
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: BodyViewModel = viewModel(factory = BodyViewModel.Factory),
) {
    val measurements by viewModel.measurements.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        val list = measurements
        when {
            list == null -> UrsProgressIndicator(Modifier.align(Alignment.Center))
            list.isEmpty() -> UrsText(
                stringResource(R.string.body_empty),
                style = UrsTheme.typography.body,
                color = UrsTheme.colors.onSurfaceMuted,
                modifier = Modifier.align(Alignment.Center).padding(Spacing.xl),
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = ursScreenContentPadding(),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                items(list, key = { it.id }) { m -> MeasurementRow(m, onClick = { onEdit(m.id) }) }
            }
        }

        UrsFab(onClick = onAdd, modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l)) {
            UrsText(text = "+", style = FabIconStyle, color = UrsTheme.colors.onAccent)
        }
    }
}

@Composable
private fun MeasurementRow(m: BodyMeasurementEntity, onClick: () -> Unit) {
    val colors = UrsTheme.colors
    UrsCard(radius = Radius.row, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                UrsText(m.measuredAt.take(16), style = UrsTheme.typography.caption, color = colors.onSurfaceMuted)
                UrsText(
                    m.weightKg?.let { "%.2f kg".format(Locale.ROOT, it) } ?: "—",
                    style = UrsTheme.typography.cardTitle,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                val line1 = listOfNotNull(
                    m.fatPercent?.let { stringResource(R.string.body_short_fat, "%.1f".format(Locale.ROOT, it)) },
                    m.musclePercent?.let { stringResource(R.string.body_short_muscle, "%.1f".format(Locale.ROOT, it)) },
                    m.waterPercent?.let { stringResource(R.string.body_short_water, "%.1f".format(Locale.ROOT, it)) },
                ).joinToString(" · ")
                val line2 = listOfNotNull(
                    m.boneKg?.let { stringResource(R.string.body_short_bone, "%.1f".format(Locale.ROOT, it)) },
                    m.bmi?.let { stringResource(R.string.body_short_bmi, "%.1f".format(Locale.ROOT, it)) },
                    m.pulseBpm?.let { stringResource(R.string.body_short_pulse, it) },
                ).joinToString(" · ")
                if (line1.isNotEmpty()) UrsText(line1, style = UrsTheme.typography.caption, color = colors.onSurfaceMuted)
                if (line2.isNotEmpty()) UrsText(line2, style = UrsTheme.typography.caption, color = colors.onSurfaceMuted)
            }
        }
    }
}
