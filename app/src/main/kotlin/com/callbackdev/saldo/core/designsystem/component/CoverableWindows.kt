@file:Suppress("ForbiddenImport") // The one place that opens Material's windows: everyone else goes through here.

package com.callbackdev.saldo.core.designsystem.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuBoxScope
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.TimePickerDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * True while the app lock covers the content (ADR 39). The lock is drawn in the
 * activity's own window, while every dialog, sheet and menu is a window of its
 * own, above it: one left open, or opened by work that ends after the re-lock,
 * would stand over the PIN with its figures readable and its buttons live.
 *
 * So whatever opens a window goes through the composables of this file, which
 * take it down while this is true. What the caller remembers outside them (the
 * open flag, the typed text, the picker's state) stays, so the window is back
 * as it was after the unlock. Material's own are forbidden as imports in
 * `detekt.yml`, so a new one cannot forget it.
 */
val LocalContentCovered = compositionLocalOf { false }

/** Material's `AlertDialog`, down while the lock covers the content. */
@Composable
fun SaldoAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
) {
    if (LocalContentCovered.current) return
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
    )
}

/** Material's `DatePickerDialog`, down while the lock covers the content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverableDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalContentCovered.current) return
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        content = content,
    )
}

/** Material's `TimePickerDialog`, down while the lock covers the content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverableTimePickerDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalContentCovered.current) return
    TimePickerDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        content = content,
    )
}

/** Material's `ModalBottomSheet`, down while the lock covers the content; a null [sheetState] is Material's own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaldoBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalContentCovered.current) return
    if (sheetState == null) {
        ModalBottomSheet(onDismissRequest = onDismissRequest, modifier = modifier, content = content)
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            sheetState = sheetState,
            content = content,
        )
    }
}

/** Material's `DropdownMenu`, closed while the lock covers the content. */
@Composable
fun SaldoDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded && !LocalContentCovered.current,
        onDismissRequest = onDismissRequest,
        content = content,
    )
}

/** Material's `ExposedDropdownMenu`, closed while the lock covers the content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExposedDropdownMenuBoxScope.SaldoExposedDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ExposedDropdownMenu(
        expanded = expanded && !LocalContentCovered.current,
        onDismissRequest = onDismissRequest,
        content = content,
    )
}
