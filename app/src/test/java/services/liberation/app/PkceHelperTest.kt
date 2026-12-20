package services.liberation.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import services.liberation.app.auth.PasskeyAuthHelper

class PkceHelperTest {
    @Test
    fun rfc7636TestVectorMatchesS256() {
        // RFC 7636 Appendix B test vector
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expected = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expected, PasskeyAuthHelper.computeS256Challenge(verifier))
    }

    @Test
    fun generatedPkceRequestHasValidLengthsAndUniqueness() {
        val a = PasskeyAuthHelper.generatePkceRequest()
        val b = PasskeyAuthHelper.generatePkceRequest()

        assertTrue(a.codeVerifier.length in 43..128)
        assertTrue(a.codeChallenge.length == 43)
        assertTrue(a.state.length >= 24)
        assertEquals(a.codeChallenge, PasskeyAuthHelper.computeS256Challenge(a.codeVerifier))
        assertNotEquals(a.codeVerifier, b.codeVerifier)
        assertNotEquals(a.state, b.state)
    }
}
