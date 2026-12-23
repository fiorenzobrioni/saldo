package com.callbackdev.saldo.testing

import com.callbackdev.saldo.core.domain.repository.TransactionRunner

/** Runs the block in place, telling whether a write happened inside a transaction and how many there were. */
class CountingTransactionRunner : TransactionRunner {
    var runs = 0
        private set
    var isInside = false
        private set

    override suspend fun <T> inTransaction(block: suspend () -> T): T {
        runs++
        isInside = true
        return try {
            block()
        } finally {
            isInside = false
        }
    }
}
