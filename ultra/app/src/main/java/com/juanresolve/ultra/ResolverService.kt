package com.juanresolve.ultra

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import com.arkiv.player.resolver.contract.IExternalResolver
import com.arkiv.player.resolver.contract.IExternalResolverCallback
import com.juanresolve.ultra.policy.PolicyStore
import com.juanresolve.ultra.ref.RefVerifier
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Resolutor externo de Kino (PLAN-ULTRA §5.2 y §5.3).
 * Comprueba permiso, revisa el ref y responde con un solo onResult u onError.
 */
class ResolverService : Service() {

    private val pool = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)

    @Volatile
    private var cancelled = false

    private lateinit var policy: PolicyStore

    override fun onCreate() {
        super.onCreate()
        policy = PolicyStore(applicationContext)
    }

    private val binder = object : IExternalResolver.Stub() {
        override fun resolve(protocol: String, ref: String, callback: IExternalResolverCallback) {
            val uid = Binder.getCallingUid()
            if (protocol != PROTOCOL) {
                callback.onError("unsupported", "")
                return
            }
            if (!busy.compareAndSet(false, true)) {
                callback.onError("other", "busy")
                return
            }
            cancelled = false
            pool.execute { resolveNow(uid, ref, callback) }
        }

        override fun cancel() {
            cancelled = true
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        cancelled = true
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun resolveNow(uid: Int, ref: String, callback: IExternalResolverCallback) {
        try {
            val doc = policy.current()
            if (!policy.isTrustedCaller(uid, doc)) {
                callback.onError("unsupported", "")
                return
            }
            if (!RefVerifier.ok(ref)) {
                callback.onError("unsupported", "")
                return
            }
            if (cancelled) {
                callback.onError("cancelled", "")
                return
            }
            callback.onProgress(20, "Resolviendo")
            // Los providers pesados todavía no están portados (§5.4).
            callback.onError("unavailable", "")
        } catch (e: Exception) {
            callback.onError("other", "")
        } finally {
            busy.set(false)
        }
    }

    companion object {
        const val PROTOCOL = "juanresolveultra"
    }
}
