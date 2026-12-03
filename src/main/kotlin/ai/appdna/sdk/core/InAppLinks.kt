package ai.appdna.sdk.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import ai.appdna.sdk.Log

/**
 * Opens a link authored in an onboarding flow the way iOS does (its in-app browser): in a Custom Tab, so the user
 * reads the page over the app and Back returns to the flow. When the device has no Custom Tabs provider, the link
 * opens in whatever handles a plain VIEW intent, as it did before.
 *
 * Every onboarding link goes through here: a `link` button (on a step, in an option sheet, in a step sheet), a
 * link in rich text or an option's title, an agreement consent's link and a warning banner's link. The URL is
 * scheme-checked by [URLSafety] first, because it comes from remote config.
 */
object InAppLinks {
    /**
     * Whether [uri] is a web page, the only kind a Custom Tab is for. Any other allowed scheme (the host app's own
     * `exampleapp://`, `mailto`, `tel`, `sms`, `market`) is a plain VIEW, so a host link lands in the host app.
     *
     * 🔴 #2758: the Custom Tab intent below pins the BROWSER package. Every link went through it, so an onboarding
     * button linked to a screen in the host app was sent to the browser instead of the app.
     */
    fun isWebPage(uri: Uri): Boolean = uri.scheme?.lowercase() in setOf("https", "http")

    /** The intent [open] starts for [uri]: a Custom Tab for a web page when a provider exists, else a plain VIEW. */
    fun intentFor(context: Context, uri: Uri): Intent {
        if (!isWebPage(uri)) return Intent(Intent.ACTION_VIEW, uri)
        val provider = runCatching { CustomTabsClient.getPackageName(context, null) }.getOrNull()
        if (provider == null) return Intent(Intent.ACTION_VIEW, uri)
        return CustomTabsIntent.Builder().setShowTitle(true).build().intent.apply {
            data = uri
            setPackage(provider)
        }
    }

    /**
     * Scheme-checks [raw] and opens it; false when it was refused or nothing could open it.
     *
     * SPEC-561: a link to a screen in an app (`exampleapp://settings`) is not opened here at all: it goes through the
     * deep-link router (the host's deep-link delegate first, with `appdna_source`, else the system).
     */
    fun open(context: Context, raw: String?, source: String = "onboarding"): Boolean {
        if (raw != null && ConfigLink.isAppLink(raw)) {
            ai.appdna.sdk.AppDNA.deepLinks.route(raw, source)
            return true
        }
        val uri = URLSafety.sanitized(raw, context) ?: return false
        return runCatching {
            val intent = intentFor(context, uri)
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrElse {
            Log.warning("Opening a config URL failed: ${it.message}")
            false
        }
    }
}
