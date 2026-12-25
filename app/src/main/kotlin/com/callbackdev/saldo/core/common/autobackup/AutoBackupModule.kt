package com.callbackdev.saldo.core.common.autobackup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.callbackdev.saldo.core.domain.backup.BackupFolder
import com.callbackdev.saldo.core.domain.backup.PassphraseVault
import com.callbackdev.saldo.core.domain.backup.SystemBackupCopy
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

/** Marks the automatic copy's DataStore, distinct from the user-preferences one. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AutoBackupPreferences

private val Context.autoBackupDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "auto_backup",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Module
@InstallIn(SingletonComponent::class)
interface AutoBackupModule {

    @Binds
    fun bindBackupFolder(folder: SafBackupFolder): BackupFolder

    @Binds
    fun bindPassphraseVault(vault: KeystorePassphraseVault): PassphraseVault

    @Binds
    fun bindSystemBackupCopy(copy: FileSystemBackupCopy): SystemBackupCopy

    companion object {
        @Provides
        @Singleton
        @AutoBackupPreferences
        fun provideAutoBackupDataStore(
            @ApplicationContext context: Context,
        ): DataStore<Preferences> = context.autoBackupDataStore
    }
}
