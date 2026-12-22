package com.callbackdev.saldo.feature.widget

import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

/** Every choice of the settings screen has to reach [QuickAddWidgetConfigViewModel.savedConfig]. */
@ExtendWith(MainDispatcherExtension::class)
class QuickAddWidgetConfigViewModelTest {

    private val viewModel = QuickAddWidgetConfigViewModel(
        accountRepository = mockk<AccountRepository> { every { observeAccounts() } returns flowOf(emptyList()) },
        categoryRepository = mockk<CategoryRepository> { every { observeCategories() } returns flowOf(emptyList()) },
    )

    @Test
    fun `the finish is saved, and the rest of a stale look is not`() = runTest {
        viewModel.initialize(QuickAddWidgetConfig(accountId = 7L))

        viewModel.onLookChanged(QuickAddWidgetConfig(accountId = 1L, finish = WidgetFinish.AURORA))

        assertEquals(QuickAddWidgetConfig(accountId = 7L, finish = WidgetFinish.AURORA), viewModel.savedConfig.first())
    }

    @Test
    fun `picking the start type wins over the selector's last choice`() = runTest {
        viewModel.initialize(
            QuickAddWidgetConfig(type = TransactionType.INCOME, currentType = TransactionType.INCOME),
        )

        viewModel.onTypeSelected(TransactionType.EXPENSE)

        assertEquals(TransactionType.EXPENSE, viewModel.savedConfig.first().effectiveType)
    }
}
