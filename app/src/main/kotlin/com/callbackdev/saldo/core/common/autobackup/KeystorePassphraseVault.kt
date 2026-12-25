package com.callbackdev.saldo.core.common.autobackup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.callbackdev.saldo.core.domain.backup.PassphraseVault
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject

/**
 * [PassphraseVault] on the Android Keystore: AES-256-GCM with a key generated
 * there, which no app and no copy of this app's files can read out. No unlock
 * is asked of the user, because the daily copy runs with nobody looking.
 */
class KeystorePassphraseVault @Inject constructor() : PassphraseVault {

    override fun seal(passphrase: CharArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key() ?: newKey()) }
        val buffer = Charsets.UTF_8.encode(CharBuffer.wrap(passphrase))
        val plain = ByteArray(buffer.remaining()).also(buffer::get)
        buffer.array().fill(0)
        val sealed = cipher.iv + cipher.doFinal(plain)
        plain.fill(0)
        return Base64.getEncoder().encodeToString(sealed)
    }

    override fun open(sealed: String): CharArray? = try {
        key()?.let { key ->
            val bytes = Base64.getDecoder().decode(sealed)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            }
            val plain = cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
            val characters = Charsets.UTF_8.decode(ByteBuffer.wrap(plain))
            plain.fill(0)
            CharArray(characters.remaining()).also(characters::get)
        }
    } catch (_: GeneralSecurityException) {
        // A key the system dropped or replaced: the passphrase is gone with it.
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    override fun clear() {
        runCatching { store().deleteEntry(ALIAS) }
    }

    private fun store(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun key(): SecretKey? = store().getKey(ALIAS, null) as? SecretKey

    private fun newKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "auto_backup_passphrase"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128

        /** The size the Keystore gives the IV it draws for GCM. */
        const val IV_BYTES = 12
    }
}
