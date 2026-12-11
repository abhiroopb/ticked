package app.ticked.backup

import java.security.MessageDigest
import java.time.LocalDate
import java.util.Base64

/**
 * The parts of the Dropbox backup with no Android or network in them, so unit tests cover them.
 *
 * One file per device per day, `ticked-backup-2026-12-10-pixel-10-pro-xl.json`, overwritten through the day so it always
 * holds that day's latest lists. Each device keeps its own newest [KEEP] files, so a phone that uploads every day never
 * pushes out a tablet's last backup.
 */
object BackupPlan {
    const val PREFIX = "ticked-backup-"
    const val KEEP = 30
    private val NAME = Regex("""ticked-backup-(\d{4}-\d{2}-\d{2})-([a-z0-9-]+)\.json""")

    fun fileName(day: LocalDate, model: String): String = "$PREFIX$day-${slug(model)}.json"

    /** "Pixel 10 Pro XL" → "pixel-10-pro-xl". Only ASCII letters, digits and single dashes survive. */
    fun slug(text: String): String =
        text.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).trim('-').ifEmpty { "device" }

    /** The device part of a backup name this app made, or null for any other file. */
    fun deviceOf(name: String): String? = NAME.matchEntire(name)?.groupValues?.get(2)

    /**
     * This device's backup files to delete so only its newest [keep] stay. Other devices' files, and files this app did
     * not name, are never listed.
     */
    fun toPrune(names: List<String>, device: String, keep: Int = KEEP): List<String> =
        names.filter { deviceOf(it) == device }.sortedDescending().drop(keep)
}

/** OAuth PKCE (RFC 7636) with the S256 method, the way Dropbox wants it for apps that keep no secret. */
object Pkce {
    private val b64 = Base64.getUrlEncoder().withoutPadding()

    fun verifier(random: ByteArray): String = b64.encodeToString(random)

    fun challenge(verifier: String): String =
        b64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    /** The dropbox.com page where the person taps Allow. With no redirect, Dropbox then shows a code to paste back. */
    fun authorizeUrl(appKey: String, challenge: String): String =
        "https://www.dropbox.com/oauth2/authorize?client_id=$appKey&response_type=code&token_access_type=offline" +
            "&code_challenge=$challenge&code_challenge_method=S256"
}

/** What a failed Dropbox call means for the person and for the retry. */
data class Failure(val message: String, val retry: Boolean, val signInLost: Boolean = false)

object Failures {
    /** [status] is null when no HTTP reply came back at all (no connection, DNS, timeout). */
    fun classify(status: Int?, body: String = ""): Failure = when {
        status == null -> Failure("No connection", retry = true)
        status == 401 -> Failure("Dropbox needs connecting again", retry = false, signInLost = true)
        status == 409 && body.contains("insufficient_space") -> Failure("Your Dropbox is full", retry = false)
        status == 429 || status >= 500 -> Failure("Dropbox is busy", retry = true)
        else -> Failure("Dropbox refused the upload (error $status)", retry = false)
    }
}
