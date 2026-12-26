package com.callbackdev.saldo.core.common.autobackup

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The passphrase of the automatic copies on the real Android Keystore, which the JVM does not have (ADR 44). */
@RunWith(AndroidJUnit4::class)
class KeystorePassphraseVaultTest {

    private val vault = KeystorePassphraseVault()
    private val passphrase = "perché no? 🔑 correct horse"

    @After
    fun tearDown() = vault.clear()

    @Test
    fun aSealedPassphraseOpensWithTheSameKeyOnly() {
        val sealed = vault.seal(passphrase.toCharArray())
        assertFalse(sealed.contains("horse"))
        // Another instance: the daily run is in another process.
        assertArrayEquals(passphrase.toCharArray(), KeystorePassphraseVault().open(sealed))
        // A fresh IV each time: the same passphrase never looks the same.
        assertNotEquals(sealed, vault.seal(passphrase.toCharArray()))
    }

    @Test
    fun withoutTheKeyOrWithADamagedValueNothingOpens() {
        val sealed = vault.seal(passphrase.toCharArray())
        assertNull(vault.open("not base64!"))
        assertNull(vault.open(sealed.dropLast(8) + "AAAAAAA="))
        vault.clear()
        assertNull(vault.open(sealed))
        vault.seal(passphrase.toCharArray())
        assertNull(vault.open(sealed))
    }
}
