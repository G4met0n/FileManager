package com.meatproxy.filemanager

import com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDrivePkceTest {

    @Test
    fun pkce_verifierAndS256Challenge_followRfc7636() {
        val verifier = GoogleDriveAuthManager.generateCodeVerifier()
        assertTrue("Verifier should be >= 43 chars", verifier.length >= 43)
        assertFalse("Verifier must not contain padding '='", verifier.contains('='))
        assertFalse("Verifier must be Base64URL safe", verifier.contains('+') || verifier.contains('/'))

        // RFC 7636 Appendix B test vector:
        // verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        // expected S256 challenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        val actualChallenge = GoogleDriveAuthManager.computeCodeChallengeS256(
            "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        )
        assertEquals(expectedChallenge, actualChallenge)
    }

    @Test
    fun buildAuthUrl_containsRequiredPkceAndOfflineParams() {
        val url = GoogleDriveAuthManager.buildAuthUrl(
            clientId = "12345.apps.googleusercontent.com",
            codeChallenge = "abc_challenge",
            state = "state_xyz"
        )
        assertTrue(url.startsWith("https://accounts.google.com/o/oauth2/v2/auth?"))
        assertTrue(url.contains("client_id=12345.apps.googleusercontent.com"))
        assertTrue(url.contains("code_challenge=abc_challenge"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("access_type=offline"))
        assertTrue(url.contains("state=state_xyz"))
    }

    @Test
    fun parseRedirectQuery_extractsCodeStateAndError() {
        val ok = GoogleDriveAuthManager.parseRedirectQuery("state=s123&code=4%2F0AX4XfWh&scope=drive")
        assertEquals("4/0AX4XfWh", ok.code)
        assertEquals("s123", ok.state)
        assertNull(ok.error)

        val denied = GoogleDriveAuthManager.parseRedirectQuery("error=access_denied&state=s123")
        assertEquals("access_denied", denied.error)
        assertNull(denied.code)
    }
}
