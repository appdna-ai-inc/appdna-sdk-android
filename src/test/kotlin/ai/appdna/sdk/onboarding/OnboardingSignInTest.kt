package ai.appdna.sdk.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SPEC-564 — sign-in inside onboarding: the Android-only seams the shared fixtures do not reach (the reset gate, the
 * webhook parser, a sheet's password) plus red controls. iOS: `OnboardingSignInTests.swift`.
 */
class OnboardingSignInTest {

    private fun step(blocks: List<Map<String, Any>>, sheets: List<Map<String, Any>>? = null): OnboardingStep {
        val config = mutableMapOf<String, Any>("content_blocks" to blocks)
        sheets?.let { config["sheets"] = it }
        return OnboardingConfigParser.parseStepForTest(mapOf("id" to "sign_in", "type" to "custom", "config" to config))!!
    }

    private val signIn = listOf(
        mapOf("id" to "email", "type" to "input_email", "field_id" to "email", "field_required" to true),
        mapOf("id" to "password", "type" to "input_password", "field_id" to "password", "field_required" to true),
        mapOf("id" to "btn", "type" to "button", "action" to "login", "auth_success_link" to "exampleapp://home"),
    )

    @Test
    fun `the reset gate ignores the password, the sign-in gate does not`() {
        val blocks = step(signIn).config.content_blocks!!
        val typed = mapOf<String, Any>("email" to "user@example.com")
        assertFalse("RED CONTROL: sign-in needs the password", RequiredFieldGate.evaluateDetailed(blocks, typed).canAdvance)
        assertTrue(RequiredFieldGate.evaluateDetailed(AuthSecretRedactor.withoutSecretBlocks(blocks), typed).canAdvance)
    }

    @Test
    fun `the social gate ignores email and password but keeps any other required field`() {
        val blocks = step(signIn + listOf(
            mapOf("id" to "social", "type" to "social_login"),
        )).config.content_blocks!!
        val nothing = emptyMap<String, Any>()
        assertFalse("RED CONTROL: the sign-in gate needs the credentials", RequiredFieldGate.evaluateDetailed(blocks, nothing).canAdvance)
        assertTrue("social sign-in needs no typed credentials", RequiredFieldGate.evaluateDetailed(AuthSecretRedactor.withoutCredentialBlocks(blocks), nothing).canAdvance)
        val withName = step(signIn + listOf(
            mapOf("id" to "name", "type" to "input_text", "field_id" to "nickname", "field_required" to true),
        )).config.content_blocks!!
        assertFalse("a required profile field still gates social", RequiredFieldGate.evaluateDetailed(AuthSecretRedactor.withoutCredentialBlocks(withName), nothing).canAdvance)
    }

    @Test
    fun `a password in a sheet is redacted too`() {
        val s = step(
            listOf(mapOf("id" to "plain", "type" to "input_text", "field_id" to "nickname")),
            sheets = listOf(mapOf("id" to "sh", "content_blocks" to listOf(
                mapOf("id" to "pw", "type" to "input_password", "field_id" to "sheet_pw"),
            ))),
        )
        assertEquals(mapOf("nickname" to "sam"), AuthSecretRedactor.redact(mapOf("nickname" to "sam", "sheet_pw" to "x"), s))
    }

    @Test
    fun `the authored success link and the host's link`() {
        val s = step(signIn)
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "id" to "f", "name" to "f", "version" to 1,
            "steps" to listOf(mapOf("id" to "sign_in", "type" to "custom", "config" to mapOf("content_blocks" to signIn))),
        ))
        assertEquals("exampleapp://home", AuthSuccessLink.resolve(s, "btn", "login"))
        assertEquals("exampleapp://home", AuthSuccessLink.resolve(s, null, "login"))
        assertNull(AuthSuccessLink.resolve(s, null, "register"))
        val authored = OnboardingAdvance.apply(flow, 0, emptyMap(), StepAdvanceResult.Complete, pressedButtonId = "btn", authAction = "login")
        assertTrue(authored.navigation is OnboardingAdvance.Navigation.CompleteFlow)
        assertEquals("exampleapp://home", authored.completionLink)
        val host = OnboardingAdvance.apply(flow, 0, emptyMap(), StepAdvanceResult.CompleteWithDeepLink("exampleapp://settings"), pressedButtonId = "btn")
        assertEquals("exampleapp://settings", host.completionLink)
        val blocked = OnboardingAdvance.apply(flow, 0, emptyMap(), StepAdvanceResult.Block("no"), pressedButtonId = "btn")
        assertNull("RED CONTROL: a block opens nothing", blocked.completionLink)
    }

    @Test
    fun `a webhook can complete`() {
        val hook = StepHookConfig(enabled = true, webhook_url = "https://example.com/hook")
        val r = parseWebhookResponse("""{"action":"complete","deep_link":"exampleapp://home"}""", hook)
        assertEquals(StepAdvanceResult.CompleteWithDeepLink("exampleapp://home"), r)
        assertEquals(StepAdvanceResult.Complete, parseWebhookResponse("""{"action":"complete"}""", hook))
    }

    @Test
    fun `an auth press is recorded for the rules`() {
        assertTrue(OnboardingPressedButton.advances("login"))
        assertTrue(OnboardingPressedButton.advances("reset_password"))
        assertFalse(OnboardingPressedButton.advances("link"))
    }
}
