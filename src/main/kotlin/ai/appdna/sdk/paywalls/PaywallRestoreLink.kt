package ai.appdna.sdk.paywalls

/**
 * A markdown link in a paywall's legal text that names `appdna://restore` is the restore action, not a web address.
 *
 * An author who writes "Already subscribed? [Restore](appdna://restore)" means the Restore Purchases control. The link
 * used to go to [ai.appdna.sdk.core.ConfigLink.open] like any other URL, so the tap opened nothing and restored nothing.
 * The legal section now runs its restore for it, as it does for a legal link `{ "action": "restore" }`. Any case, an
 * optional trailing slash; every other URL opens as before. iOS `PaywallRestoreLink`; shared
 * fixture `dto_parsing/paywall_restore_link`.
 */
internal object PaywallRestoreLink {
    fun isRestore(raw: String?): Boolean {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return false
        val uri = try { java.net.URI(s) } catch (e: Exception) { return false }
        if (!uri.scheme.equals("appdna", ignoreCase = true)) return false
        val path = (uri.path ?: "").trim('/')
        return uri.host.equals("restore", ignoreCase = true) && path.isEmpty()
    }
}
