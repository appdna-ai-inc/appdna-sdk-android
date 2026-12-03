package ai.appdna.sdk.onboarding

/**
 * The auth-action sets, in one place.
 *
 * - [delegateRequiredActions]: actions that REQUIRE a host-registered onboarding delegate
 *   (`onBeforeStepAdvance`) before they can advance. iOS source of truth:
 *   `OnboardingRenderer.swift` `AuthActionPolicy.delegateRequiredActions`. Android keeps
 *   `social_login` out of this set because it gates that action separately (same behaviour).
 * - [bridgeFloorActions]: the actions whose host hook a Flutter / React Native bridge must wait
 *   for at least [StepAdvanceResult.AUTH_BRIDGE_TIMEOUT_MS] — a sign-in spans OS UI the host cannot
 *   shorten. Equal to every wrapper's auth set (`check:auth-action-parity`).
 */
internal object AuthActionPolicy {
    val delegateRequiredActions = setOf(
        "login",
        "register",
        "reset_password",
        "magic_link",
        "verify_email",
        "resend_verification",
        "enable_biometric",
        "email_login",
        "request_otp",
        "verify_otp",
        "logout",
        "change_password",
        "set_new_password",
        "delete_account",
        "update_profile",
    )

    val bridgeFloorActions = delegateRequiredActions + "social_login"
}

/**
 * #2909 — a sign-in press waits for the host's answer. The default `onBeforeStepAdvance` answers [unhandled]: nobody
 * looked at the press. On an auth action that is not a success, so the step stays; on any other press it is the plain
 * advance it always was. An explicit `Proceed` from the host is still the host's decision. iOS `AuthAdvanceGuard`.
 */
internal object AuthAdvanceGuard {
    private const val KEY = "__appdna_unhandled"
    const val MESSAGE = "Sign-in isn't available right now. Please try again later."
    val unhandled: StepAdvanceResult = StepAdvanceResult.ProceedWithData(mapOf(KEY to true))

    fun resolve(result: StepAdvanceResult, action: String?): StepAdvanceResult {
        if ((result as? StepAdvanceResult.ProceedWithData)?.data?.get(KEY) != true) return result
        if (action == null || action !in AuthActionPolicy.bridgeFloorActions) return StepAdvanceResult.Proceed
        ai.appdna.sdk.Log.warning(
            "[Onboarding] '$action' was pressed but the onboarding delegate does not implement onBeforeStepAdvance, " +
                "so nobody signed the user in. The step stays.",
        )
        return StepAdvanceResult.Block(MESSAGE)
    }
}
