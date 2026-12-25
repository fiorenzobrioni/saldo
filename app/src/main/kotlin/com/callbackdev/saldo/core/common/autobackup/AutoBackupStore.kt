package com.callbackdev.saldo.core.common.autobackup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.callbackdev.saldo.core.domain.backup.AutoBackupFailure
import com.callbackdev.saldo.core.domain.backup.AutoBackupFailureReason
import com.callbackdev.saldo.core.domain.backup.AutoBackupState
import com.callbackdev.saldo.core.domain.backup.BackupCopy
import com.callbackdev.saldo.core.domain.backup.BackupFolderRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Where the automatic copy keeps its state: the folder, the wrapped passphrase
 * and the copies written. A store of its own like the app lock's (ADR 39): all
 * of it is about this phone and none of it may travel in a backup, and it is
 * removed by an explicit call and never as a side effect.
 *
 * One JSON value, so every change is atomic. An unreadable one reads as "off".
 */
@Singleton
class AutoBackupStore @Inject constructor(
    @param:AutoBackupPreferences private val dataStore: DataStore<Preferences>,
) {

    val state: Flow<AutoBackupState> = dataStore.data
        .map { preferences -> decode(preferences[STATE]) }
        .distinctUntilChanged()

    /** Whether the user answered the one offer to turn the automatic copy on. */
    val isOfferDismissed: Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[OFFER_DISMISSED] ?: false }
        .distinctUntilChanged()

    /** Whether the user lets Android's own backup take a copy of Saldo (ADR 68). */
    val isInSystemBackup: Flow<Boolean> = dataStore.data
        .map { preferences -> preferences[IN_SYSTEM_BACKUP] ?: false }
        .distinctUntilChanged()

    /** What the copy for Android's backup holds; null when it is to be written again. */
    val systemBackupFingerprint: Flow<String?> = dataStore.data
        .map { preferences -> preferences[SYSTEM_BACKUP_FINGERPRINT] }
        .distinctUntilChanged()

    suspend fun setInSystemBackup(isIncluded: Boolean) {
        dataStore.edit { preferences ->
            preferences[IN_SYSTEM_BACKUP] = isIncluded
            preferences.remove(SYSTEM_BACKUP_FINGERPRINT)
        }
    }

    suspend fun setSystemBackupFingerprint(fingerprint: String) {
        dataStore.edit { preferences -> preferences[SYSTEM_BACKUP_FINGERPRINT] = fingerprint }
    }

    suspend fun update(change: (AutoBackupState) -> AutoBackupState) {
        dataStore.edit { preferences ->
            preferences[STATE] = json.encodeToString(Stored.serializer(), change(decode(preferences[STATE])).toStored())
        }
    }

    suspend fun dismissOffer() {
        dataStore.edit { preferences -> preferences[OFFER_DISMISSED] = true }
    }

    suspend fun clear() {
        dataStore.edit { preferences -> preferences.clear() }
    }

    @Serializable
    private data class StoredCopy(val uri: String, val writtenAt: Long)

    @Serializable
    private data class Stored(
        val folderUri: String? = null,
        val folderName: String = "",
        val isOnPhone: Boolean = true,
        val sealedPassphrase: String? = null,
        val copies: List<StoredCopy> = emptyList(),
        val fingerprint: String? = null,
        val checkedAt: Long? = null,
        val failureReason: String? = null,
        val failureSince: Long? = null,
        val failureNotifiedEpochDay: Long? = null,
    )

    private fun decode(raw: String?): AutoBackupState =
        raw?.let { runCatching { json.decodeFromString(Stored.serializer(), it).toState() }.getOrNull() }
            ?: AutoBackupState()

    private fun Stored.toState() = AutoBackupState(
        folder = folderUri?.let { BackupFolderRef(uri = it, name = folderName, isOnPhone = isOnPhone) },
        sealedPassphrase = sealedPassphrase,
        copies = copies.map { BackupCopy(it.uri, Instant.ofEpochMilli(it.writtenAt)) },
        fingerprint = fingerprint,
        checkedAt = checkedAt?.let(Instant::ofEpochMilli),
        failure = failureReason?.let {
            AutoBackupFailure(AutoBackupFailureReason.valueOf(it), Instant.ofEpochMilli(failureSince ?: 0L))
        },
        failureNotifiedOn = failureNotifiedEpochDay?.let(LocalDate::ofEpochDay),
    )

    private fun AutoBackupState.toStored() = Stored(
        folderUri = folder?.uri,
        folderName = folder?.name.orEmpty(),
        isOnPhone = folder?.isOnPhone ?: true,
        sealedPassphrase = sealedPassphrase,
        copies = copies.map { StoredCopy(it.uri, it.writtenAt.toEpochMilli()) },
        fingerprint = fingerprint,
        checkedAt = checkedAt?.toEpochMilli(),
        failureReason = failure?.reason?.name,
        failureSince = failure?.since?.toEpochMilli(),
        failureNotifiedEpochDay = failureNotifiedOn?.toEpochDay(),
    )

    private companion object {
        val STATE = stringPreferencesKey("state")
        val OFFER_DISMISSED = booleanPreferencesKey("offer_dismissed")
        val IN_SYSTEM_BACKUP = booleanPreferencesKey("in_system_backup")
        val SYSTEM_BACKUP_FINGERPRINT = stringPreferencesKey("system_backup_fingerprint")
        val json = Json { ignoreUnknownKeys = true }
    }
}
