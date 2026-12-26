package com.callbackdev.saldo.feature.transactions.importer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.theme.tabularNumbers
import com.callbackdev.saldo.feature.transactions.shortDayLabel
import java.time.LocalDate

/**
 * The rows that are probably in the ledger already, each beside the movement it looks like, so
 * that skipping them is never a leap of faith (ADR 67). They are skipped; a tick imports one all
 * the same. A few are shown at once, the others on request.
 */
@Composable
internal fun CsvSimilarSection(
    rows: List<SimilarRow>,
    enabled: Boolean,
    onImportChange: (rowNumber: Int, isImported: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val shown = if (expanded) rows.take(MAX_ROWS) else rows.take(COLLAPSED_ROWS)
    Column(modifier = modifier.fillMaxWidth()) {
        SectionLabel(stringResource(R.string.csv_import_similar_title))
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.csv_import_similar_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        shown.forEach { row ->
            SimilarRowItem(row = row, enabled = enabled, onImportChange = { onImportChange(row.rowNumber, it) })
        }
        val hidden = rows.size - shown.size
        if (hidden > 0 && !expanded) {
            TextButton(onClick = { expanded = true }) {
                Text(pluralStringResource(R.plurals.csv_import_similar_more, hidden, hidden))
            }
        } else if (hidden > 0) {
            Text(
                text = pluralStringResource(R.plurals.csv_import_similar_unlisted, hidden, hidden),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** What the file says over what the ledger holds, the amount they share, and the tick to import it. */
@Composable
private fun SimilarRowItem(row: SimilarRow, enabled: Boolean, onImportChange: (Boolean) -> Unit) {
    val movement = row.movement
    // The year is worth a word only when it is not the one of the other line.
    val anchor = row.match.date
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(
                value = row.isImported,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onImportChange,
            )
            .padding(vertical = 8.dp),
    ) {
        Checkbox(checked = row.isImported, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dayAnd(movement.date, anchor, movement.description),
                style = MaterialTheme.typography.bodyMedium,
                // A bank writes its own codes first and the shop last.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.csv_import_similar_match,
                    dayAnd(row.match.date, movement.date, row.match.label),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = MoneyFormatter.formatSigned(movement.amount, movement.currency),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        )
    }
}

@Composable
private fun dayAnd(date: LocalDate, otherDate: LocalDate, text: String?): String =
    listOfNotNull(shortDayLabel(date, otherDate), text).joinToString(" · ")

private const val COLLAPSED_ROWS = 3
private const val MAX_ROWS = 60
