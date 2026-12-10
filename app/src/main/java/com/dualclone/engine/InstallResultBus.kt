package com.dualclone.engine

import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/**
 * Bridges the asynchronous PackageInstaller result (delivered to
 * [InstallStatusReceiver]) to the coroutine that is waiting for it in
 * [CloneManager], keyed by install session id.
 */
object InstallResultBus {

    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Int>>()

    fun awaitResult(sessionId: Int): CompletableDeferred<Int> {
        val deferred = CompletableDeferred<Int>()
        pending[sessionId] = deferred
        return deferred
    }

    fun complete(sessionId: Int, status: Int) {
        pending.remove(sessionId)?.complete(status)
    }
}
