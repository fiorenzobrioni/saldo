package com.callbackdev.saldo.recurring

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.callbackdev.saldo.BuildConfig
import com.callbackdev.saldo.backup.BackupReminderNotifier
import com.callbackdev.saldo.budget.BudgetNotifier
import com.callbackdev.saldo.core.domain.usecase.CheckBackupReminderUseCase
import com.callbackdev.saldo.core.domain.usecase.CheckBudgetThresholdsUseCase
import com.callbackdev.saldo.core.domain.usecase.CheckDueMovementRemindersUseCase
import com.callbackdev.saldo.core.domain.usecase.CheckUpcomingRenewalsUseCase
import com.callbackdev.saldo.core.domain.usecase.GenerateRecurringMovementsUseCase
import com.callbackdev.saldo.core.domain.usecase.ProcessDueCreditCardStatementsUseCase
import com.callbackdev.saldo.core.domain.usecase.RunAutoBackupUseCase
import com.callbackdev.saldo.core.domain.usecase.SelectStatementsToAnnounceUseCase
import com.callbackdev.saldo.core.domain.usecase.SystemBackupUseCase
import com.callbackdev.saldo.creditcard.CreditCardNotifier
import com.callbackdev.saldo.feature.widget.WidgetUpdater
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic background generation of due recurring movements (PLANNING ADR 4:
 * covers days the device was off, beyond the app-open catch-up). Idempotent, so
 * overlapping with the catch-up run is harmless. Notifies about what it created,
 * then checks the opt-in pre-renewal reminders - after generation, so an
 * occurrence due today is recorded, not announced as upcoming, then the
 * reminders for the future-dated movements that carry one (ADR 36).
 */
@HiltWorker
@Suppress("LongParameterList") // One Hilt-injected collaborator per pipeline step.
class RecurringGenerationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val generateRecurringMovements: GenerateRecurringMovementsUseCase,
    private val checkUpcomingRenewals: CheckUpcomingRenewalsUseCase,
    private val checkDueMovementReminders: CheckDueMovementRemindersUseCase,
    private val notifier: RecurringNotifier,
    private val checkBudgetThresholds: CheckBudgetThresholdsUseCase,
    private val budgetNotifier: BudgetNotifier,
    private val processDueStatements: ProcessDueCreditCardStatementsUseCase,
    private val selectStatementsToAnnounce: SelectStatementsToAnnounceUseCase,
    private val creditCardNotifier: CreditCardNotifier,
    private val runAutoBackup: RunAutoBackupUseCase,
    private val systemBackup: SystemBackupUseCase,
    private val checkBackupReminder: CheckBackupReminderUseCase,
    private val backupReminderNotifier: BackupReminderNotifier,
    private val widgetUpdater: WidgetUpdater,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = runCatching {
        val generated = generateRecurringMovements()
        notifier.notify(generated)
        notifier.notifyUpcoming(checkUpcomingRenewals())
        // The one-off deadlines the user asked to be reminded about, on the
        // same run and the same lead time as the renewal radar.
        notifier.notifyMovementReminders(checkDueMovementReminders())
        // Auto-post the credit card statements that came due and report the
        // confirm-mode ones (the settlement transfer itself never touches the
        // budget, so its position relative to the budget check is immaterial).
        creditCardNotifier.notify(selectStatementsToAnnounce(processDueStatements()))
        // After generation, so an automatic charge that crosses a budget
        // threshold alerts on the same run, even with the device untouched.
        budgetNotifier.notify(checkBudgetThresholds())
        // The widgets show what a generated charge changes (ADR 54). The
        // watcher would see the write too, but this process may be gone before
        // its debounce lands; with no widget placed this is a binder call and
        // nothing else.
        runCatching { widgetUpdater.updateAll() }
        // After the ledger work, so today's charges are in the copy (Fase 63).
        // It answers for its own failures and never makes the run repeat.
        backupReminderNotifier.notify(runAutoBackup(BuildConfig.VERSION_NAME))
        // The copy Android's own backup takes, for who let it (Fase 66).
        systemBackup.sync(BuildConfig.VERSION_NAME)
        // Last, and independent of the ledger work above: the opt-in reminder
        // that the last backup export is getting old (Fase 39, F4).
        backupReminderNotifier.notify(checkBackupReminder())
    }.fold(
        onSuccess = { Result.success() },
        onFailure = { Result.retry() },
    )
}
