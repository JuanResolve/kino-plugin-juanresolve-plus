package com.juanresolve.ultra.policy

import android.content.Context
import android.util.Base64
import com.juanresolve.ultra.CallerCheck
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

data class PolicyApp(val pkg: String, val certs: List<String>)

data class PolicyDoc(
    val version: Int,
    val consumers: Set<String>,
    val apps: List<PolicyApp>,
    val deny: Set<String>
)

/**
 * Política firmada del Worker (PLAN-ULTRA §17.4).
 * Sin política válida no se atiende a nadie: aquí no hay modo prueba.
 */
class PolicyStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("policy", Context.MODE_PRIVATE)

    fun current(): PolicyDoc? {
        val saved = prefs.getString("envelope", null)
        val at = prefs.getLong("at", 0L)
        val cached = if (saved != null) verify(saved) else null
        val fresh = System.currentTimeMillis() - at < 6 * 60 * 60 * 1000L
        if (cached != null && fresh) return cached
        val downloaded = fetch()
        if (downloaded != null) return downloaded
        return cached
    }

    fun isTrustedCaller(uid: Int, doc: PolicyDoc?): Boolean {
        if (doc == null) return false
        val packages = try {
            context.packageManager.getPackagesForUid(uid)
        } catch (e: Exception) {
            null
        } ?: return false
        for (pkg in packages) {
            if (doc.deny.contains(pkg.lowercase())) continue
            for (app in doc.apps) {
                if (app.pkg != pkg) continue
                val cert = CallerCheck.certSha256(context, pkg) ?: continue
                if (app.certs.contains(cert.lowercase())) return true
            }
        }
        return false
    }

    private fun fetch(): PolicyDoc? {
        return try {
            val conn = URL(POLICY_URL).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                conn.requestMethod = "GET"
                val code = conn.responseCode
                if (code != 200) return null
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val doc = verify(text)
                if (doc != null) {
                    prefs.edit()
                        .putString("envelope", text)
                        .putLong("at", System.currentTimeMillis())
                        .apply()
                }
                doc
            } finally {
                try { conn.disconnect() } catch (e: Exception) { /* nada */ }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun verify(raw: String): PolicyDoc? {
        return try {
            val envelope = JSONObject(raw)
            val kid = envelope.optString("kid", "")
            val text = envelope.optString("policy", "")
            val signature = envelope.optString("sig", "")
            if (text.isEmpty() || signature.isEmpty()) return null
            val encodedKey = PUBLIC_KEYS[kid] ?: return null
            val key = publicKey(encodedKey) ?: return null
            val verifier = Signature.getInstance("Ed25519")
            verifier.initVerify(key)
            verifier.update(text.toByteArray(Charsets.UTF_8))
            if (!verifier.verify(Base64.decode(signature, Base64.DEFAULT))) return null
            parse(JSONObject(text))
        } catch (e: Exception) {
            null
        }
    }

    private fun publicKey(encoded: String): PublicKey? {
        return try {
            val raw = Base64.decode(encoded.replace('-', '+').replace('_', '/'), Base64.DEFAULT)
            if (raw.size != 32) return null
            val der = ED25519_PREFIX + raw
            KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(der))
        } catch (e: Exception) {
            null
        }
    }

    private fun parse(obj: JSONObject): PolicyDoc {
        val consumers = mutableSetOf<String>()
        val consumerRows = obj.optJSONArray("consumers")
        if (consumerRows != null) {
            for (i in 0 until consumerRows.length()) {
                val row = consumerRows.optJSONObject(i)
                if (row != null) {
                    val repo = row.optString("repo", "").lowercase()
                    if (repo.isNotEmpty()) consumers.add(repo)
                }
            }
        }
        val apps = mutableListOf<PolicyApp>()
        val appRows = obj.optJSONArray("apps")
        if (appRows != null) {
            for (i in 0 until appRows.length()) {
                val row = appRows.optJSONObject(i)
                if (row == null) continue
                val pkg = row.optString("pkg", "")
                val certs = mutableListOf<String>()
                val certRows = row.optJSONArray("certs")
                if (certRows != null) {
                    for (j in 0 until certRows.length()) {
                        val cert = certRows.optString(j, "").lowercase()
                        if (cert.isNotEmpty()) certs.add(cert)
                    }
                }
                if (pkg.isNotEmpty()) apps.add(PolicyApp(pkg, certs))
            }
        }
        val deny = mutableSetOf<String>()
        val denyRows = obj.optJSONArray("deny")
        if (denyRows != null) {
            for (i in 0 until denyRows.length()) {
                val repo = denyRows.optString(i, "").lowercase()
                if (repo.isNotEmpty()) deny.add(repo)
            }
        }
        return PolicyDoc(obj.optInt("v", 0), consumers, apps, deny)
    }

    companion object {
        const val POLICY_URL = "https://juanresolve.juandiscordrpc.workers.dev/v1/policy"

        // Solo claves públicas (32 bytes en base64url). Cambiar una clave no es un riesgo.
        // Vacío hasta publicar la clave del Worker: sin clave no se atiende a nadie.
        private val PUBLIC_KEYS = mapOf(
            "k2" to ""
        )

        private val ED25519_PREFIX = byteArrayOf(
            0x30, 0x2A, 0x30, 0x05, 0x06, 0x03, 0x2B, 0x65, 0x70, 0x03, 0x21, 0x00
        )
    }
}
