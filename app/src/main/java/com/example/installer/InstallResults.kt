package com.example.installer

import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/** Hands the system installer's final answer back to whoever started the session. */
object InstallResults {
    private val waiting = ConcurrentHashMap<Int, CompletableDeferred<Result<Unit>>>()

    fun expect(sessionId: Int) = CompletableDeferred<Result<Unit>>().also { waiting[sessionId] = it }

    fun finish(sessionId: Int, result: Result<Unit>) {
        waiting.remove(sessionId)?.complete(result)
    }
}
