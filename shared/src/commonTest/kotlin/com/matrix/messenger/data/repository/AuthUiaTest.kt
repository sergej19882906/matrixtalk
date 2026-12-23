package com.matrix.messenger.data.repository

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthUiaTest {

    @Test
    fun parsesChallengeWithFlowsParamsAndCompletedStages() {
        val body = """
            {
              "flows": [{"stages": ["m.login.email.identity", "m.login.terms"]}],
              "params": {"m.login.terms": {"policies": {"privacy": {
                "version": "1.0",
                "ru": {"name": "Policy", "url": "https://example.org/privacy"}
              }}}},
              "session": "abc",
              "completed": ["m.login.email.identity"],
              "errcode": "M_FORBIDDEN"
            }
        """.trimIndent()

        val challenge = parseUiaChallenge(body)!!

        assertEquals("abc", challenge.session)
        assertEquals(listOf("m.login.email.identity", "m.login.terms"), challenge.chosenFlow)
        assertEquals(listOf("m.login.terms"), challenge.pendingStages)
        assertEquals(UiaStage.Terms, challenge.nextStage)
        val policy = challenge.termsPolicies("ru").single()
        assertEquals("Policy", policy.name)
        assertEquals("https://example.org/privacy", policy.url)
        assertEquals("1.0", policy.version)
    }

    @Test
    fun bodyWithoutSessionIsNotAChallenge() {
        assertNull(parseUiaChallenge("""{"errcode":"M_FORBIDDEN","error":"nope"}"""))
        assertNull(parseUiaChallenge("not json"))
    }

    @Test
    fun picksTheFlowWithTheFewestPendingStages() {
        val challenge = UiaChallenge(
            session = "s",
            flows = listOf(
                listOf("m.login.terms", "m.login.email.identity"),
                listOf("m.login.dummy"),
            ),
            completed = emptyList(),
        )
        assertEquals(listOf("m.login.dummy"), challenge.chosenFlow)
        assertEquals(UiaStage.Dummy, challenge.nextStage)
    }

    @Test
    fun stageNamesRoundTrip() {
        assertEquals(UiaStage.Dummy, UiaStage.fromName("m.login.dummy"))
        assertEquals(UiaStage.Terms, UiaStage.fromName("m.login.terms"))
        assertEquals(UiaStage.EmailIdentity, UiaStage.fromName("m.login.email.identity"))
        assertEquals(UiaStage.Unknown("m.login.foo"), UiaStage.fromName("m.login.foo"))
        assertEquals("m.login.registration_token", UiaStage.RegistrationToken.wireName)
    }

    @Test
    fun authJsonCarriesSessionAndStage() {
        val json = uiaAuthJson(UiaAuth.EmailIdentity("sid", "secret", null, null), "sess")

        assertEquals("sess", json["session"]?.jsonPrimitive?.content)
        assertEquals("m.login.email.identity", json["type"]?.jsonPrimitive?.content)
        val credentials = json["threepid_creds"]!!.jsonObject
        assertEquals("sid", credentials["sid"]?.jsonPrimitive?.content)
        assertEquals("secret", credentials["client_secret"]?.jsonPrimitive?.content)
        assertFalse(credentials.containsKey("id_server"))
        assertFalse(credentials.containsKey("id_access_token"))
    }

    @Test
    fun pollSendsOnlyTheSession() {
        val json = uiaAuthJson(UiaAuth.Poll, "s")
        assertEquals(setOf("session"), json.keys)
    }

    @Test
    fun ssoRedirectRoundTripsThroughTheDeepLink() {
        val redirect = ssoRedirectUri("https://matrix.org")
        assertTrue(redirect.startsWith("matrixtalk://sso/callback?hs="))

        val callback = parseSsoCallbackUri("matrixtalk://sso/callback?hs=https%3A%2F%2Fmatrix.org&loginToken=tok")
        assertEquals("https://matrix.org", callback?.homeserver)
        assertEquals("tok", callback?.loginToken)

        val denied = parseSsoCallbackUri("matrixtalk://sso/callback?error=access_denied")
        assertEquals("access_denied", denied?.error)

        assertNull(parseSsoCallbackUri("https://matrix.to/#/@alice:matrix.org"))
        assertNull(parseSsoCallbackUri("matrixtalk://other/path?loginToken=tok"))
    }
}
