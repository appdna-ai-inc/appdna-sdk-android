package ai.appdna.sdk.onboarding

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.Environment

/**
 * #2909 — `settings.sign_in_test_mode`: a tester can walk past a sign-in step without an account. Honoured ONLY when the
 * SDK was configured with [Environment.SANDBOX] AND an `adn_test_` key; anywhere else the setting is ignored. Nobody is
 * signed in: no identify, no token, and the host's handler is not called. iOS `SignInTestMode.swift`; pinned by the
 * shared fixture `action_dispatch/sign_in_test_mode_only_in_sandbox`.
 */
internal object SignInTestMode {
    const val MESSAGE = "Test mode: sign-in skipped"

    /** The presses it answers. The account actions (reset, logout, delete, …) still need the host. */
    val ACTIONS = setOf(
        "login", "register", "social_login", "email_login", "magic_link", "request_otp", "verify_otp", "verify_email",
    )

    /** What the SDK was configured with. Replaced by tests only. */
    @Volatile var configuration: () -> Pair<Environment, String?> = { AppDNA.configuredEnvironment() to AppDNA.getApiKey() }

    fun isActive(setting: Boolean?, environment: Environment, apiKey: String?): Boolean =
        setting == true && environment == Environment.SANDBOX && apiKey?.startsWith("adn_test_") == true

    fun isActive(flow: OnboardingFlowConfig): Boolean {
        if (flow.settings.sign_in_test_mode != true) return false
        val (environment, apiKey) = configuration()
        return isActive(true, environment, apiKey)
    }

    /** Is this press answered here? The email provider's legacy `social_login` is dropped: its `email_login` counts. */
    fun ignores(action: String?, provider: String?): Boolean = action == "social_login" && provider == "email"

    /** A press that counts as a success: the authored "After sign-in, open" link ends the flow, else the step advances. */
    fun answer(step: OnboardingStep?, pressedButtonId: String?, action: String): StepAdvanceResult =
        if (AuthSuccessLink.resolve(step, pressedButtonId, action) != null) StepAdvanceResult.Complete
        else StepAdvanceResult.Proceed

    /** Stands in for a missing delegate at the step's own "no delegate" refusals while test mode is on. */
    object StandIn : AppDNAOnboardingDelegate
}
