package com.callbackdev.saldo.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.prefs.AppFont
import com.callbackdev.saldo.core.designsystem.component.SaldoTopAppBar
import com.callbackdev.saldo.core.designsystem.component.SettingsGroup
import com.callbackdev.saldo.core.designsystem.component.SettingsInfoRow
import com.callbackdev.saldo.core.designsystem.component.SettingsLinkRow
import com.callbackdev.saldo.core.designsystem.theme.saldoSurfaces

/**
 * What the app is built out of and whose data it shows, each with the way to its source (from
 * Settings, "Credits"). A page of its own: they were five rows at the foot of a long list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val font = viewModel.themePreferences.collectAsStateWithLifecycle().value.font
    val uriHandler = LocalUriHandler.current
    val open = { url: String -> runCatching { uriHandler.openUri(url) } }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.saldoSurfaces.canvas,
        topBar = {
            SaldoTopAppBar(
                scrollBehavior = scrollBehavior,
                title = { Text(stringResource(R.string.settings_section_credits)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            SettingsGroup {
                SettingsLinkRow(
                    title = stringResource(R.string.settings_credit_font),
                    value = fontCreditNote(font),
                    onClick = { open(fontCreditUrl(font)) },
                )
                SettingsLinkRow(
                    title = stringResource(R.string.settings_credit_rates),
                    value = stringResource(R.string.settings_credit_rates_note),
                    onClick = { open(ECB_RATES_URL) },
                )
                // Only the libraries that are not Google's are itemized: a credit, not an inventory.
                val names = stringArrayResource(R.array.about_library_names)
                val roles = stringArrayResource(R.array.about_library_roles)
                names.forEachIndexed { index, name -> SettingsInfoRow(name, roles.getOrElse(index) { "" }) }
                SettingsInfoRow(
                    stringResource(R.string.settings_credit_platform),
                    stringResource(R.string.settings_credit_platform_note),
                )
            }
        }
    }
}

private const val ECB_RATES_URL =
    "https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html"

/** Both bundled faces travel in the APK, so both are credited; the note says which one is on screen. */
@Composable
private fun fontCreditNote(font: AppFont): String {
    val inUse = when (font) {
        AppFont.SYSTEM -> stringResource(R.string.settings_credit_font_inuse_system)
        else -> stringResource(R.string.settings_credit_font_inuse, fontLabel(font))
    }
    return stringResource(R.string.settings_credit_font_note) + " · " + inUse
}

private fun fontCreditUrl(font: AppFont): String = when (font) {
    AppFont.INTER -> "https://rsms.me/inter/"
    AppFont.GOOGLE_SANS -> "https://fonts.google.com/specimen/Google+Sans"
    AppFont.SYSTEM -> "https://openfontlicense.org"
}
