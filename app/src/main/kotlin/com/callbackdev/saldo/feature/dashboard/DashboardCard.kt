package com.callbackdev.saldo.feature.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.component.SaldoCardDefaults
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens

/**
 * The dashboard's card: one corner and one inner margin for all of them, so icons, titles and
 * figures share their columns down the whole page. What a touch does follows one rule (ADR 62):
 * a card with a chevron opens in place, any other opens its own screen; a line inside a card may
 * still lead somewhere of its own.
 */
@Composable
internal fun DashboardCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = SaldoCardDefaults.containerColor,
    contentColor: Color = SaldoCardDefaults.contentColorFor(containerColor),
    border: BorderStroke = SaldoCardDefaults.border(containerColor),
    content: @Composable ColumnScope.() -> Unit,
) {
    SaldoCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = SaldoDimens.cardPaddingLarge,
                    vertical = SaldoDimens.cardPaddingVertical,
                ),
            content = content,
        )
    }
}
