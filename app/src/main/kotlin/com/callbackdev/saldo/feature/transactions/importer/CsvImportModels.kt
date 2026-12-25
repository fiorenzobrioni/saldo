package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.CategoryType
import com.callbackdev.saldo.core.domain.model.TransactionType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/** What the user lets the import do beyond inserting the movements themselves. */
data class CsvImportOptions(
    /** Skip rows that match a movement already in the ledger or an earlier row. */
    val skipDuplicates: Boolean = true,
    /** Create accounts named in the file that do not exist yet. */
    val createMissingAccounts: Boolean = true,
    /** Create categories named in the file that do not exist yet. */
    val createMissingCategories: Boolean = true,
    /** Create tags named in the file that do not exist yet. */
    val createMissingTags: Boolean = true,
    /**
     * The account of the rows that name none: a bank's statement is about one
     * account and has no column for it. Null until one is known.
     */
    val targetAccountId: Long? = null,
    /** Skip the rows that are probably in the ledger under other words (ADR 67). */
    val skipSimilar: Boolean = true,
    /** Rows to import although they look like a movement of the ledger, by number. */
    val importAnyway: Set<Int> = emptySet(),
    /** Give the rows without a category the one their words were filed under before (ADR 67). */
    val suggestCategories: Boolean = true,
)

/** Why a whole file cannot be imported (as opposed to a single row failing). */
enum class CsvImportError {
    /** The file could not be opened or read at all. */
    UNREADABLE,

    /** The file is empty or has no readable text. */
    EMPTY_FILE,

    /** No header row could be matched to the movement columns. */
    UNRECOGNIZED_FORMAT,

    /** A header was recognized but no data rows follow it. */
    NO_DATA_ROWS,

    /** The file has more rows than a single import is allowed to process. */
    TOO_MANY_ROWS,
}

/** A row that cannot become a movement, with the reason(s) shown in the report. */
enum class RowErrorCode {
    MISSING_AMOUNT,
    INVALID_AMOUNT,
    AMOUNT_OUT_OF_RANGE,
    MISSING_DATE,
    INVALID_DATE,
    MISSING_ACCOUNT,
    UNKNOWN_ACCOUNT,
    ACCOUNT_CURRENCY_MISMATCH,
    INVALID_CURRENCY,
    INCOMPLETE_TRANSFER,
}

/** A tolerated fix applied while reading a row, surfaced so nothing is silent. */
enum class RowAdjustmentCode {
    /** The amount sign was flipped to match its movement type. */
    SIGN_NORMALIZED,

    /** The type was inferred from the amount sign (no usable type column). */
    TYPE_INFERRED,

    /** The currency was taken from the account because the row did not state one. */
    CURRENCY_DEFAULTED,

    /** A named category was dropped because it does not exist and creation is off. */
    CATEGORY_DROPPED,

    /** One or more tags were dropped because they do not exist and creation is off. */
    TAGS_DROPPED,

    /**
     * A counterparty was dropped because the row is not an expense or an income,
     * the only two movements that can name one (ADR 34).
     */
    COUNTERPARTY_DROPPED,
}

/**
 * A resolved movement ready to be written, still referring to its account,
 * category and tags by name: the ids are bound at commit time, after any
 * missing entities are created. Amounts already carry the domain sign.
 */
data class PendingMovement(
    val type: TransactionType,
    val date: LocalDate,
    val amount: BigDecimal,
    val currency: Currency,
    val accountName: String,
    val toAccountName: String?,
    val transferAmount: BigDecimal?,
    val transferCurrency: Currency?,
    val categoryName: String?,
    val description: String?,
    val note: String?,
    val tagNames: List<String>,
    /** The person this movement is a loan to or from; null on an ordinary one. */
    val counterparty: String?,
    val isExcludedFromStats: Boolean,
    val isRefund: Boolean,
    /** Stable key used to detect the rows already in the ledger. */
    val signature: String,
)

/** The outcome of a single data row. [rowNumber] is 1-based, header excluded. */
sealed interface RowOutcome {
    val rowNumber: Int

    /** The row became a movement; [adjustments] lists any tolerated fixes. */
    data class Importable(
        override val rowNumber: Int,
        val movement: PendingMovement,
        val adjustments: List<RowAdjustmentCode>,
        /** The ledger line it looks like, when it is imported all the same. */
        val match: LedgerLine? = null,
    ) : RowOutcome

    /** The row is probably the movement of [match] under other words, and would be skipped. */
    data class Similar(
        override val rowNumber: Int,
        val movement: PendingMovement,
        val match: LedgerLine,
    ) : RowOutcome

    /** The row matches a movement already in the ledger and would be skipped. */
    data class Duplicate(override val rowNumber: Int) : RowOutcome

    /** The row cannot be read as a movement; [errors] explains why. */
    data class Invalid(
        override val rowNumber: Int,
        val errors: List<RowErrorCode>,
    ) : RowOutcome
}

/** A row that looks like a movement of the ledger, for the preview's list. */
data class SimilarRow(
    val rowNumber: Int,
    val movement: PendingMovement,
    val match: LedgerLine,
    val isImported: Boolean,
)

/** An account the import would create, with the currency inferred for it. */
data class PendingAccount(val name: String, val currency: Currency)

/** A category the import would create, typed after the movements that use it. */
data class PendingCategory(val name: String, val type: CategoryType)

/**
 * The dry-run result: every row's outcome plus the new entities the import
 * would create. Drives the pre-flight preview; the counts are derived so the UI
 * and the report agree.
 */
data class CsvImportAnalysis(
    val rows: List<RowOutcome>,
    val newAccounts: List<PendingAccount>,
    val newCategories: List<PendingCategory>,
    val newTags: List<String>,
    /** Rows naming no account: they need [CsvImportOptions.targetAccountId]. */
    val rowsWithoutAccount: Int = 0,
    /**
     * How many rows without a category the ledger has one for, by its name, most first: given to
     * them when [CsvImportOptions.suggestCategories] is on.
     */
    val suggestedCategories: Map<String, Int> = emptyMap(),
) {
    val importable: List<RowOutcome.Importable> = rows.filterIsInstance<RowOutcome.Importable>()
    val importableCount: Int get() = importable.size
    val duplicateCount: Int get() = rows.count { it is RowOutcome.Duplicate }
    /** The rows that look like a movement of the ledger, skipped or not. */
    val similar: List<SimilarRow> = rows.mapNotNull { row ->
        when (row) {
            is RowOutcome.Similar -> SimilarRow(row.rowNumber, row.movement, row.match, isImported = false)
            is RowOutcome.Importable ->
                row.match?.let { SimilarRow(row.rowNumber, row.movement, it, isImported = true) }
            else -> null
        }
    }
    val similarSkippedCount: Int get() = similar.count { !it.isImported }
    val suggestedCount: Int get() = suggestedCategories.values.sum()
    val invalidCount: Int get() = rows.count { it is RowOutcome.Invalid }
    val adjustedCount: Int get() = importable.count { it.adjustments.isNotEmpty() }
    val totalRows: Int get() = rows.size

    /** True when there is nothing to write (nothing importable). */
    val isEmpty: Boolean get() = importableCount == 0
}

/** An analysis with what the preview needs to tune it: the options it ran with and the accounts to choose from. */
data class CsvDryRun(
    val analysis: CsvImportAnalysis,
    val options: CsvImportOptions,
    /** The accounts in use, for the rows that name none. */
    val accounts: List<Account>,
)

/**
 * The detailed account of a committed import, shown when it finishes. Mirrors
 * the analysis but reports what actually happened, so a partial failure would
 * still explain itself.
 */
data class CsvImportReport(
    val imported: Int,
    val duplicatesSkipped: Int,
    val similarSkipped: Int,
    /** Movements given a category by their words. */
    val categorized: Int,
    val invalid: Int,
    val adjusted: Int,
    val createdAccounts: List<String>,
    val createdCategories: List<String>,
    val createdTags: List<String>,
    val totalRows: Int,
)

/**
 * The stage of the guided import shown to the user. Null (held by the screen)
 * means no import is in progress. The flow is [Reading] -> [Preview] (the
 * dry-run the user confirms or tunes) -> [Done] (the report), any step of which
 * can be dismissed to cancel. [Mapping] steps in before the preview when the
 * header is not recognized, and can be reopened from the preview (Fase 39, F5).
 */
sealed interface CsvImportStage {
    /** The file is being opened and parsed. */
    data object Reading : CsvImportStage

    /**
     * The user matches the file's columns to the importer's fields. [fields]
     * is the current choice, [decimalMark] the forced convention (null: let
     * the file decide, which resolves to [inferredDecimalMark], or to the
     * phone's language when that is null too). [saveAsName], when not blank,
     * saves the mapping for the next file with the same header.
     */
    data class Mapping(
        val header: List<String>,
        val sampleRows: List<List<String>>,
        val fields: Map<CsvField, Int>,
        val decimalMark: Char? = null,
        val inferredDecimalMark: Char? = null,
        val saveAsName: String = "",
        val isBusy: Boolean = false,
    ) : CsvImportStage {
        val isComplete: Boolean get() = CsvField.DATE in fields && CsvField.AMOUNT in fields
    }

    /**
     * The dry-run is ready; [isBusy] covers a re-analysis or the commit.
     * [mappingName] names the saved mapping the columns came from, if any.
     */
    data class Preview(
        val analysis: CsvImportAnalysis,
        val options: CsvImportOptions,
        val isBusy: Boolean = false,
        val mappingName: String? = null,
        /** The accounts in use, to choose where the rows that name none go. */
        val accounts: List<Account> = emptyList(),
    ) : CsvImportStage

    /** The import finished; [report] details what was written. */
    data class Done(val report: CsvImportReport) : CsvImportStage
}

/** The actions of the column-mapping stage, grouped so the sheet's signature stays readable. */
data class CsvMappingCallbacks(
    val onFieldChange: (CsvField, Int?) -> Unit,
    val onDecimalMarkChange: (Char?) -> Unit,
    val onNameChange: (String) -> Unit,
    val onConfirm: () -> Unit,
)
