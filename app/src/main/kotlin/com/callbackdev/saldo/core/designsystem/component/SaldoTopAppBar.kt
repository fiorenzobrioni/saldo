@file:Suppress("ForbiddenImport") // The one place that uses Material's bar: everyone else goes through here.

package com.callbackdev.saldo.core.designsystem.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces

/**
 * The app's top bar: one with the page until something scrolls under it, the raised container
 * afterwards. Material's own resting color is the base surface, which in the light theme draws a
 * band above the canvas. Material's bar is forbidden as an import in `detekt.yml`, so a new screen
 * cannot bring the band back; the page under it is always `saldoSurfaces.canvas`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaldoTopAppBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    TopAppBar(
        title = title,
        modifier = modifier,
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.saldoSurfaces.canvas,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        scrollBehavior = scrollBehavior,
    )
}
