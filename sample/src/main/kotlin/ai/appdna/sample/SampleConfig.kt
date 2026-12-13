package ai.appdna.sample

import android.content.Context
import android.content.pm.PackageManager

/**
 * Build-time sample settings, read from the manifest meta-data `sample/build.gradle.kts` fills in.
 * Null when not given (the default), so the literals at the call sites — the ones device walks
 * rewrite — still apply. A build for a Play testing track is given a real sandbox key and paywall id
 * (`-PappdnaSampleApiKey`, `-PappdnaSamplePaywallId`), because a release build talks to production.
 */
internal object SampleConfig {
    private fun meta(context: Context, key: String): String? = runCatching {
        context.packageManager
            .getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
            .metaData?.getString(key)
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun apiKey(context: Context): String? = meta(context, "ai.appdna.sample.API_KEY")

    fun paywallId(context: Context): String? = meta(context, "ai.appdna.sample.PAYWALL_ID")

    fun walkMenu(context: Context): String? = meta(context, "ai.appdna.sample.WALK_MENU")

    /** `stub` in a device-walk build that buys through [WalkPurchaseStub] (see sample/build.gradle.kts). */
    fun walkPurchase(context: Context): String? = meta(context, "ai.appdna.sample.WALK_PURCHASE")

    /**
     * Whether this sample says it runs Sign in with Apple on Android (`AppDNAOptions.appleSignInOnAndroid`).
     * The sample runs no sign-in, so it is off unless a device walk turns it on (walk menu `apple_on_android`)
     * to see an onboarding Social Login block draw its Apple button.
     */
    fun appleSignInOnAndroid(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(APPLE_ON_ANDROID, false)

    fun setAppleSignInOnAndroid(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(APPLE_ON_ANDROID, on).commit()
    }

    private const val PREFS = "ai.appdna.sample.walk"
    private const val APPLE_ON_ANDROID = "apple_sign_in_on_android"
}
