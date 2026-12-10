package ai.appdna.sdk.onboarding

/**
 * A wrapper's `onBeforeStepAdvance` reply (Flutter / React Native bridge map) as a completion, or null when it is not
 * one. Kept out of the published-config parser: this reads a host's bridge reply, not an author's config.
 * Read through [StepAdvanceResult.bridgeCompletion].
 */
internal fun decodeBridgeCompletion(reply: Any?): StepAdvanceResult? {
    val map = reply as? Map<*, *> ?: return null
    return when (map["type"] as? String) {
        "complete" -> StepAdvanceResult.Complete
        "completeWithDeepLink" -> (map["url"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { StepAdvanceResult.CompleteWithDeepLink(it) } ?: StepAdvanceResult.Complete
        else -> null
    }
}
