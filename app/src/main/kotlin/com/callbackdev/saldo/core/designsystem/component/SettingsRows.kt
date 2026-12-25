package com.callbackdev.saldo.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowOutward
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// The settings-list language shared by the Settings screen and its
// sub-screens (Security): section headers, grouped cards and the two row
// shapes. Extracted from SettingsScreen so every screen that reads as
// "settings" keeps the same rhythm without re-deriving it.

@Composable
fun SettingsSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 8.dp),
    )
}

/**
 * One settings section as a grouped card: a white panel on the grey canvas that
 * holds the section's rows, so the sections read as distinct blocks instead of a
 * flat run of rows. The rows keep their transparent container and inherit the
 * card fill.
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    SaldoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
    }
}

/** A navigation row: leading icon, title, hint and a trailing chevron. */
@Composable
fun SettingsEntry(
    title: String,
    hint: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        content = { Text(title) },
        supportingContent = { Text(hint) },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    )
}

/**
 * A toggle row: title, supporting hint and a switch. The whole row is the
 * touch target ([Modifier.toggleable] with [Role.Switch], the switch itself
 * has no separate handler), matching the editors' switch rows: a bigger
 * target and a single TalkBack focus instead of two.
 */
@Composable
fun SettingsSwitchRow(
    title: String,
    hint: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        content = { Text(title) },
        supportingContent = { Text(hint) },
        trailingContent = {
            Switch(checked = checked, onCheckedChange = null)
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ),
    )
}

/** A fact, not a door: title and value, nothing to tap (the version, who made the app). */
@Composable
fun SettingsInfoRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    ListItem(
        content = { Text(title) },
        supportingContent = { Text(value) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier,
    )
}

/**
 * A fact that opens something: title, value and a trailing mark. Where it [leavesApp] (the license, the
 * code, a source) the arrow says so; a page of the app keeps the chevron of [SettingsEntry].
 */
@Composable
fun SettingsLinkRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leavesApp: Boolean = true,
) {
    ListItem(
        content = { Text(title) },
        supportingContent = { Text(value) },
        trailingContent = {
            Icon(
                imageVector = if (leavesApp) {
                    Icons.Outlined.ArrowOutward
                } else {
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight
                },
                contentDescription = null,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.clickable(onClick = onClick),
    )
}

/**
 * A statement whose detail is one tap away: title and one line stand, [body] opens under them.
 * TalkBack hears whether it is open and the action that opens or closes it.
 */
@Composable
fun SettingsDisclosureRow(
    title: String,
    hint: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val motionEnabled = rememberMotionEnabled()
    val turn by animateFloatAsState(
        targetValue = if (isOpen) CHEVRON_UP else 0f,
        animationSpec = if (motionEnabled) spring() else snap(),
        label = "chevron",
    )
    Column(
        modifier = modifier
            .clickable(role = Role.Button) { isOpen = !isOpen }
            .semantics {
                if (isOpen) {
                    collapse {
                        isOpen = false
                        true
                    }
                } else {
                    expand {
                        isOpen = true
                        true
                    }
                }
            },
    ) {
        ListItem(
            content = { Text(title) },
            supportingContent = { Text(hint) },
            trailingContent = {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.rotate(turn),
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        AnimatedSection(visible = isOpen) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
}

private const val CHEVRON_UP = 180f
