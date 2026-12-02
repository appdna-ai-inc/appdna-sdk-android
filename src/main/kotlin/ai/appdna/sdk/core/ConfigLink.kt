package ai.appdna.sdk.core

import android.content.Context
import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.Log

/**
 * SPEC-561: how a link an author configured leaves an SDK surface. The same rules as iOS `ConfigLink`.
 *
 * - a web page (http/https) opens with the system, scheme-checked, as it always has — unless the author marked it a
 *   deep link (`forceRouter`), when it is an app link to a screen in the app;
 * - a system scheme (`mailto`, `tel`, `sms`, `market`) opens with the system;
 * - anything else is a link to a screen in an app (`exampleapp://settings`) and goes through the deep-link router:
 *   the host's `AppDNADeepLinkDelegate` first, with `appdna_source`, else the system.
 */
object ConfigLink {
    /** Schemes that are never a link to an app: script, inline data, local files. */
    val NEVER_SCHEMES: Set<String> = setOf("javascript", "data", "file", "about", "blob", "vbscript", "content", "intent")

    /** How a link would leave: `refused`, `system`, `app` (the router). Web pages are the surface's own business. */
    fun isAppLink(raw: String): Boolean {
        val scheme = schemeOf(raw) ?: return false
        return scheme != "https" && scheme != "http" && scheme !in URLSafety.ALLOWED_SCHEMES && scheme !in NEVER_SCHEMES
    }

    fun schemeOf(raw: String): String? = runCatching { android.net.Uri.parse(raw.trim()).scheme?.lowercase() }.getOrNull()

    fun open(context: Context, raw: String?, source: String, forceRouter: Boolean = false, newTask: Boolean = false) {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return
        val scheme = schemeOf(trimmed) ?: ""
        if (scheme in NEVER_SCHEMES) {
            Log.warning("Refusing to open a $source link with scheme '$scheme'")
            return
        }
        if (forceRouter || isAppLink(trimmed)) {
            AppDNA.deepLinks.route(trimmed, source)
            return
        }
        if (!URLSafety.open(context, trimmed, newTask)) Log.warning("A $source link was refused: scheme '$scheme'")
    }
}
