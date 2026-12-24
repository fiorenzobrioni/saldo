package com.callbackdev.saldo.feature.transactions

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.component.avatarGround
import com.callbackdev.saldo.core.designsystem.component.avatarInk
import com.callbackdev.saldo.core.designsystem.theme.AvatarShape
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import com.callbackdev.saldo.core.designsystem.visuals.contentColorOn
import com.callbackdev.saldo.core.domain.model.Category
import com.callbackdev.saldo.core.domain.model.TransactionType

/** User-facing label for a [TransactionType]. */
@StringRes
fun TransactionType.labelRes(): Int = when (this) {
    TransactionType.EXPENSE -> R.string.transaction_type_expense
    TransactionType.INCOME -> R.string.transaction_type_income
    TransactionType.TRANSFER -> R.string.transaction_type_transfer
    TransactionType.ADJUSTMENT -> R.string.transaction_type_adjustment
}

/**
 * Segmented selector between the types available for the current mode.
 *
 * No check glyph and a tighter label style, both for width: three Italian
 * labels have to fit a third of the screen each, and "Trasferimento" was
 * running into the border of its segment (worse when selected, where the check
 * ate another 26dp). The selected segment stays obvious from its filled
 * container, and TalkBack reads the selection from the segment's own semantics.
 */
@Composable
internal fun TypeSelector(
    selected: TransactionType,
    options: List<TransactionType>,
    onTypeChanged: (TransactionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, type ->
            SegmentedButton(
                selected = type == selected,
                onClick = { onTypeChanged(type) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {},
                label = {
                    Text(
                        text = stringResource(type.labelRes()),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

/** Borderless inline description field with a leading icon, matching the amount's flat look. */
@Composable
internal fun InlineDescriptionField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.transaction_editor_description_hint)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Notes,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * Borderless multiline note field, the long companion of the description.
 * Same flat look as the description and the amount, indented to the same text
 * column so the two read as one block; grows with the text up to
 * [NOTE_MAX_LINES] and scrolls beyond that, so a long note never pushes the
 * save button out of reach.
 */
@Composable
internal fun InlineNoteField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.transaction_editor_note_hint)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.EditNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        minLines = NOTE_MIN_LINES,
        maxLines = NOTE_MAX_LINES,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier),
    )
}

/**
 * The quiet way in to the note when there is none yet: a text action that sits
 * where the field will appear, so revealing it does not move anything above.
 */
@Composable
internal fun AddNoteAction(onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier,
    ) {
        Icon(
            imageVector = Icons.Outlined.EditNote,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.transaction_editor_add_note))
    }
}

/** One line of breathing room when empty; a comfortable block once written in. */
private const val NOTE_MIN_LINES = 2
private const val NOTE_MAX_LINES = 6

/**
 * The form's category grid: every category, four per row, in a box two rows
 * tall that scrolls on its own. Two rows read at a glance right under the
 * chips, which is the point (picking a category is half of recording an
 * expense), and the rest is one flick away instead of behind a sheet. The
 * height follows the font scale, so a larger label grows the box instead of
 * clipping inside it.
 */
@Composable
internal fun ScrollingCategoryGrid(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelHeight = with(LocalDensity.current) {
        MaterialTheme.typography.labelMedium.lineHeight.toDp()
    }
    val cellHeight = CategoryAvatarSize + CategoryCellChrome + labelHeight
    val state = rememberLazyGridState()
    // Opening an old movement must not hide the category it already carries.
    LaunchedEffect(categories, selectedId) {
        val index = categories.indexOfFirst { it.id == selectedId }
        if (index >= CATEGORY_COLUMNS * VISIBLE_CATEGORY_ROWS) state.scrollToItem(index)
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(CATEGORY_COLUMNS),
        state = state,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(CategoryRowSpacing),
        modifier = modifier
            .fillMaxWidth()
            .height(cellHeight * VISIBLE_CATEGORY_ROWS + CategoryRowSpacing),
    ) {
        items(categories, key = { it.id }) { category ->
            CategoryCell(
                category = category,
                isSelected = category.id == selectedId,
                onSelect = { onSelect(category.id) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private const val CATEGORY_COLUMNS = 4
private const val VISIBLE_CATEGORY_ROWS = 2
private val CategoryAvatarSize = 46.dp
private val CategoryRowSpacing = 12.dp

/** Cell padding plus the gap between the avatar and its label. */
private val CategoryCellChrome = 16.dp

/** Grid of selectable categories (4 per row), colored per category. */
@Composable
internal fun CategoryGrid(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        maxItemsInEachRow = 4,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        categories.forEach { category ->
            CategoryCell(
                category = category,
                isSelected = category.id == selectedId,
                onSelect = { onSelect(category.id) },
                modifier = Modifier.weight(1f),
            )
        }
        // Pad the last row so the cells keep the same width as full rows.
        repeat((4 - categories.size % 4) % 4) {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun CategoryCell(
    category: Category,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = CategoryVisuals.color(category.color)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(vertical = 6.dp, horizontal = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(CategoryAvatarSize)
                .clip(AvatarShape)
                .background(if (isSelected) color else avatarGround(color)),
        ) {
            Icon(
                imageVector = CategoryVisuals.icon(category.icon),
                contentDescription = null,
                tint = if (isSelected) contentColorOn(color) else avatarInk(color),
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.size(4.dp))
        Text(
            text = category.name,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * A labelled switch row with an optional supporting line. A disabled row still
 * shows its state (and its explanation): the exclusion flag of a loan is
 * decided by the loan itself, and hiding the switch would leave the user
 * wondering where it went.
 */
@Composable
internal fun EditorSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val contentAlpha = if (enabled) 1f else DISABLED_ALPHA
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            )
        }
        Spacer(Modifier.size(16.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Dimming of a row whose value is decided elsewhere, matching M3 disabled content. */
private const val DISABLED_ALPHA = 0.38f

/**
 * The counterparty of a loan: same borderless look as the description and the
 * note, so the three read as one block of optional detail. Errors surface only
 * after a failed save, like every other field of the form.
 */
@Composable
internal fun InlineCounterpartyField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(stringResource(R.string.transaction_editor_counterparty_hint)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                tint = if (isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(R.string.transaction_editor_counterparty_error)) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * The names already used, one tap away. Autocompletion is what keeps a free-text
 * counterparty usable over months: without it "Luca" and "luca" drift apart in
 * the user's typing, even though the aggregate would still merge them.
 */
@Composable
internal fun CounterpartySuggestions(
    suggestions: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (suggestions.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 4.dp),
    ) {
        suggestions.forEach { name ->
            SuggestionChip(
                onClick = { onSelect(name) },
                label = {
                    Text(text = name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
            )
        }
    }
}
