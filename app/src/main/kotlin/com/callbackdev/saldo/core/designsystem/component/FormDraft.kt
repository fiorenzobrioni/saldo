package com.callbackdev.saldo.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.Currency

/**
 * The unsaved edits of a form, for the time the process is gone: [write] says
 * them as text when Android saves the screen's state (null with nothing to
 * keep), [read] puts them back on the form built anew when the user returns.
 * Belongs to the form's view model; [KeepDraft] ties it to the screen.
 */
class FormDraft(
    private val write: () -> String?,
    private val read: (String) -> Unit,
) {
    /** A draft given back before the form was loaded. */
    private var pending: String? = null
    private var isFormReady = false

    /**
     * Saved or given back once already: what the form holds is newer than any
     * draft. The screen's state comes back also to a form that never went away,
     * on a rotation or on a tab left and returned to.
     */
    private var isSettled = false

    /** The form holds what it starts from: a draft can go over it. */
    fun onFormReady() {
        isFormReady = true
        pending?.let(read)
        pending = null
    }

    fun save(): String? {
        isSettled = true
        return if (isFormReady) write() else pending
    }

    fun restore(draft: String) {
        if (isSettled) return
        isSettled = true
        if (isFormReady) read(draft) else pending = draft
    }

    companion object {
        /**
         * A draft kept as JSON: [current] is the form as it is, written only
         * when [isEdited]. A draft an earlier version wrote and this one cannot
         * read is dropped, and the form stays as loaded.
         */
        fun <T> of(
            serializer: KSerializer<T>,
            current: () -> T,
            isEdited: () -> Boolean,
            read: (T) -> Unit,
        ) = FormDraft(
            write = { if (isEdited()) Json.encodeToString(serializer, current()) else null },
            read = { text -> runCatching { Json.decodeFromString(serializer, text) }.getOrNull()?.let(read) },
        )
    }
}

/** A day in a draft. */
object DaySerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Day", PrimitiveKind.LONG)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeLong(value.toEpochDay())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.ofEpochDay(decoder.decodeLong())
}

/** A currency in a draft, by its code. */
object CurrencySerializer : KSerializer<Currency> {
    override val descriptor = PrimitiveSerialDescriptor("Currency", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: Currency) = encoder.encodeString(value.currencyCode)
    override fun deserialize(decoder: Decoder): Currency = Currency.getInstance(decoder.decodeString())
}

/** Keeps [draft] in the saved state of the screen it is called from. */
@Composable
fun KeepDraft(draft: FormDraft) {
    rememberSaveable(saver = Saver<Unit, String>(save = { draft.save() }, restore = { draft.restore(it) })) { }
}
