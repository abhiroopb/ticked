package app.ticked

import app.ticked.backup.BackupPlan
import app.ticked.backup.Failures
import app.ticked.backup.Pkce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupPlanTest {

    @Test
    fun namesOneFilePerDevicePerDay() {
        assertEquals("ticked-backup-2026-12-10-pixel-10-pro-xl.json", BackupPlan.fileName(LocalDate.of(2026, 12, 10), "Pixel 10 Pro XL"))
        assertEquals("ticked-backup-2026-01-02-sm-x800.json", BackupPlan.fileName(LocalDate.of(2026, 1, 2), "SM-X800"))
    }

    @Test
    fun slugKeepsOnlySafeCharacters() {
        assertEquals("a-b-c", BackupPlan.slug("  A/b__C!! "))
        assertEquals("device", BackupPlan.slug("***"))
        assertEquals("device", BackupPlan.slug(""))
        assertTrue(BackupPlan.slug("x".repeat(100)).length <= 40)
    }

    @Test
    fun prunesOnlyOurOldestFiles() {
        val ours = (1..5).map { "ticked-backup-2026-12-0$it-pixel.json" }
        val others = listOf("pixel-2026-12-10-final.json", "notes.txt", "ticked-backup-readme.md")
        val gone = BackupPlan.toPrune(others + ours.shuffled(), "pixel", keep = 3)
        assertEquals(listOf("ticked-backup-2026-12-02-pixel.json", "ticked-backup-2026-12-01-pixel.json"), gone)
    }

    @Test
    fun aQuietDeviceKeepsItsBackups() {
        val pixel = (1..31).map { "ticked-backup-2026-12-${"%02d".format(it)}-pixel-10-pro-xl.json" }
        val tab = listOf("ticked-backup-2026-12-01-sm-x800.json")
        val names = pixel + tab
        assertEquals(listOf("ticked-backup-2026-12-01-pixel-10-pro-xl.json"), BackupPlan.toPrune(names, "pixel-10-pro-xl"))
        assertEquals(emptyList<String>(), BackupPlan.toPrune(names, "sm-x800"))
    }

    @Test
    fun deviceNamesThatShareAnEndingStayApart() {
        val names = listOf("ticked-backup-2026-12-01-x-y.json", "ticked-backup-2026-12-02-y.json")
        assertEquals(listOf("ticked-backup-2026-12-01-x-y.json"), BackupPlan.toPrune(names, "x-y", keep = 0))
        assertEquals("y", BackupPlan.deviceOf("ticked-backup-2026-12-02-y.json"))
        assertEquals(null, BackupPlan.deviceOf("ticked-backup-readme.md"))
    }

    @Test
    fun prunesNothingUnderTheLimit() {
        assertEquals(emptyList<String>(), BackupPlan.toPrune(listOf("ticked-backup-2026-12-01-pixel.json"), "pixel"))
    }

    @Test
    fun retriesOnlyWhatCanRecover() {
        assertTrue(Failures.classify(null).retry)
        assertTrue(Failures.classify(429).retry)
        assertTrue(Failures.classify(503).retry)
        val full = Failures.classify(409, """{"error_summary": "path/insufficient_space/.."}""")
        assertEquals("Your Dropbox is full", full.message)
        assertTrue(!full.retry)
        assertTrue(Failures.classify(401).signInLost)
        assertTrue(!Failures.classify(409, """{"error_summary": "path/conflict/"}""").retry)
    }

    @Test
    fun pkceMatchesTheRfcExample() {
        // RFC 7636 appendix B.
        val verifier = Pkce.verifier(
            intArrayOf(116, 24, 223, 180, 151, 153, 224, 37, 79, 250, 96, 125, 216, 173, 187, 186, 22, 212, 37, 77, 105, 214,
                191, 240, 91, 88, 5, 88, 83, 132, 141, 121).map { it.toByte() }.toByteArray(),
        )
        assertEquals("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk", verifier)
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challenge(verifier))
    }

    @Test
    fun authorizeUrlAsksForOfflineAccessWithS256() {
        val url = Pkce.authorizeUrl("key123", "abc")
        assertTrue(url.startsWith("https://www.dropbox.com/oauth2/authorize?client_id=key123&"))
        assertTrue(url.contains("token_access_type=offline"))
        assertTrue(url.contains("code_challenge=abc&code_challenge_method=S256"))
    }
}
