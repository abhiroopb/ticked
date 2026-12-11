package app.ticked.backup

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.ticked.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Optional backup to the person's own Dropbox. The Dropbox app is an App folder app, so Ticked can reach only
 * `Dropbox/Apps/Ticked Backup/` and nothing else in their Dropbox. Off until they connect it.
 *
 * Sign-in is PKCE with no redirect and no app secret: [startAuth] gives the dropbox.com page, they tap Allow, and the code
 * Dropbox shows goes back through [finishAuth]. The refresh token is encrypted with an Android Keystore key that never
 * leaves the phone. The prefs holding it are left out of every Android backup and transfer (res/xml).
 *
 * Builds without an app key (TICKED_DROPBOX_APP_KEY at build time) have no Dropbox option at all.
 */
object DropboxBackup {
    private const val PREFS = "ticked_dropbox"
    private const val KEY_VERIFIER = "pkce_verifier"
    private const val KEY_REFRESH = "refresh_v1"
    const val KEY_LAST_AT = "last_upload_at"
    const val KEY_LAST_ERROR = "last_error"
    const val KEY_ERROR_RETRYING = "last_error_retrying"
    const val KEY_NEEDS_RECONNECT = "needs_reconnect"
    /** Set when Ticked started fresh because its saved lists could not be read: automatic uploads wait, so that empty
     *  state never overwrites the good backup the person will restore from. Cleared by a restore or Back up now. */
    const val KEY_PAUSED = "paused_after_reset"
    private const val KEYSTORE_ALIAS = "ticked_dropbox_refresh"

    /** A Dropbox call that failed. [status] is null when no reply came back at all. */
    class CallFailed(val status: Int?, val failure: Failure) : IOException(failure.message)

    private val appKey: String get() = BuildConfig.DROPBOX_APP_KEY

    fun isConfigured(): Boolean = appKey.isNotBlank()

    fun prefs(context: Context): SharedPreferences = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isConnected(context: Context): Boolean = isConfigured() && prefs(context).getString(KEY_REFRESH, null) != null

    fun isPaused(context: Context): Boolean = prefs(context).getBoolean(KEY_PAUSED, false)

    fun setPaused(context: Context, paused: Boolean) {
        prefs(context).edit().putBoolean(KEY_PAUSED, paused).apply()
    }

    /** The dropbox.com page. Reuses a pending verifier, so a code from an earlier tap of Open Dropbox still works. */
    fun startAuth(context: Context): String {
        check(isConfigured()) { "This build has no Dropbox app key" }
        val p = prefs(context)
        val verifier = p.getString(KEY_VERIFIER, null)
            ?: Pkce.verifier(ByteArray(48).also(SecureRandom()::nextBytes)).also { p.edit().putString(KEY_VERIFIER, it).apply() }
        return Pkce.authorizeUrl(appKey, Pkce.challenge(verifier))
    }

    fun hasStartedAuth(context: Context): Boolean = prefs(context).getString(KEY_VERIFIER, null) != null

    /** Throws [CallFailed]; status 400 means Dropbox did not accept the code (wrong, used or expired). */
    fun finishAuth(context: Context, code: String) {
        val verifier = prefs(context).getString(KEY_VERIFIER, null) ?: throw IOException("Tap Open Dropbox first")
        val reply = postForm(
            "https://api.dropboxapi.com/oauth2/token",
            mapOf("code" to code.trim(), "grant_type" to "authorization_code", "code_verifier" to verifier, "client_id" to appKey),
        )
        val refresh = reply.optString("refresh_token").ifEmpty { throw IOException("Dropbox gave no sign-in token") }
        storeRefresh(context, refresh)
        prefs(context).edit().remove(KEY_VERIFIER).remove(KEY_LAST_ERROR).remove(KEY_ERROR_RETRYING).remove(KEY_NEEDS_RECONNECT).commit()
    }

    /** Forgets the sign-in on this phone first, then (best effort) tells Dropbox to drop it too. */
    fun disconnect(context: Context) {
        val refresh = loadRefresh(context)
        prefs(context).edit().remove(KEY_REFRESH).remove(KEY_VERIFIER).remove(KEY_LAST_ERROR).remove(KEY_ERROR_RETRYING)
            .remove(KEY_NEEDS_RECONNECT).remove(KEY_LAST_AT).commit()
        if (refresh != null) {
            runCatching { request("https://api.dropboxapi.com/2/auth/token/revoke", accessToken(refresh), "application/json", "null".toByteArray()) }
        }
    }

    /** The stored sign-in stopped working: forget it, so the dialog asks to connect again. */
    fun markSignInLost(context: Context) {
        prefs(context).edit().remove(KEY_REFRESH).putBoolean(KEY_NEEDS_RECONNECT, true)
            .putString(KEY_LAST_ERROR, "Dropbox needs connecting again").putBoolean(KEY_ERROR_RETRYING, false).commit()
    }

    fun needsReconnect(context: Context): Boolean = prefs(context).getBoolean(KEY_NEEDS_RECONNECT, false)

    /** Uploads [bytes] as [name] in the app folder, overwriting a file of that name, then prunes this device's files. */
    fun upload(context: Context, name: String, bytes: ByteArray) {
        val refresh = loadRefresh(context) ?: throw CallFailed(401, Failures.classify(401))
        val token = accessToken(refresh)
        val arg = JSONObject().put("path", "/$name").put("mode", "overwrite").put("autorename", false).put("mute", true)
        request("https://content.dropboxapi.com/2/files/upload", token, "application/octet-stream", bytes, mapOf("Dropbox-API-Arg" to arg.toString()))
        prefs(context).edit().putLong(KEY_LAST_AT, System.currentTimeMillis()).remove(KEY_LAST_ERROR).remove(KEY_ERROR_RETRYING).commit()
        BackupPlan.deviceOf(name)?.let { device -> runCatching { prune(token, device) } }
    }

    fun recordError(context: Context, failure: Failure) {
        prefs(context).edit().putString(KEY_LAST_ERROR, failure.message).putBoolean(KEY_ERROR_RETRYING, failure.retry).commit()
    }

    private fun prune(token: String, device: String) {
        val names = mutableListOf<String>()
        var page = request("https://api.dropboxapi.com/2/files/list_folder", token, "application/json",
            JSONObject().put("path", "").toString().toByteArray())
        while (true) {
            val entries = page.optJSONArray("entries")
            for (i in 0 until (entries?.length() ?: 0)) entries?.optJSONObject(i)?.optString("name")?.let(names::add)
            if (!page.optBoolean("has_more")) break
            page = request("https://api.dropboxapi.com/2/files/list_folder/continue", token, "application/json",
                JSONObject().put("cursor", page.optString("cursor")).toString().toByteArray())
        }
        BackupPlan.toPrune(names, device).forEach { old ->
            runCatching {
                request("https://api.dropboxapi.com/2/files/delete_v2", token, "application/json",
                    JSONObject().put("path", "/$old").toString().toByteArray())
            }
        }
    }

    private fun accessToken(refresh: String): String {
        val reply = try {
            postForm("https://api.dropboxapi.com/oauth2/token", mapOf("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to appKey))
        } catch (e: CallFailed) {
            // invalid_grant (400) or 401: access was removed in Dropbox, or the token expired. Retrying won't help.
            throw if (!e.failure.retry) CallFailed(401, Failures.classify(401)) else e
        }
        return reply.optString("access_token").ifEmpty { throw IOException("Dropbox gave no access token") }
    }

    // ---- HTTP ----

    private fun postForm(url: String, form: Map<String, String>): JSONObject {
        val body = form.entries.joinToString("&") { (k, v) -> "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}" }
        return request(url, null, "application/x-www-form-urlencoded", body.toByteArray())
    }

    private fun request(url: String, token: String?, contentType: String, body: ByteArray, headers: Map<String, String> = emptyMap()): JSONObject {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Content-Type", contentType)
            token?.let { setRequestProperty("Authorization", "Bearer $it") }
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val status: Int
            val text: String
            try {
                c.outputStream.use { it.write(body) }
                status = c.responseCode
                text = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            } catch (e: IOException) {
                throw CallFailed(null, Failures.classify(null))
            }
            // Dropbox error bodies name the error (for example path/insufficient_space), never a token.
            if (status !in 200..299) throw CallFailed(status, Failures.classify(status, text))
            return runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        } finally {
            c.disconnect()
        }
    }

    // ---- token storage ----

    private val b64 = Base64.getEncoder()
    private val unb64 = Base64.getDecoder()

    private fun storeRefresh(context: Context, refresh: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val sealed = cipher.doFinal(refresh.toByteArray(Charsets.UTF_8))
        prefs(context).edit().putString(KEY_REFRESH, "${b64.encodeToString(cipher.iv)}.${b64.encodeToString(sealed)}").commit()
    }

    private fun loadRefresh(context: Context): String? {
        val stored = prefs(context).getString(KEY_REFRESH, null) ?: return null
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, unb64.decode(stored.substringBefore('.'))))
            String(cipher.doFinal(unb64.decode(stored.substringAfter('.'))), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = try {
            ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        } catch (e: Exception) {
            // A key the system can no longer open (seen after some OEM updates): replace it. The old token is lost,
            // which shows as "connect again", never as a crash.
            runCatching { ks.deleteEntry(KEYSTORE_ALIAS) }
            null
        }
        existing?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(KEYSTORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }
}
