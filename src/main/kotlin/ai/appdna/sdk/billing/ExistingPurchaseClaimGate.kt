package ai.appdna.sdk.billing

/**
 * the per-session rate limit of the existing-purchase claim.
 *
 * A subscriber who bought BEFORE the app shipped AppDNA (under another billing provider, or before the SDK was
 * added) owns a Play purchase AppDNA's server has never seen. `identify` already sent the owned list to
 * `/billing/restore`; a launch did not (only a pending re-run did), so an app that never calls `identify` — or a
 * subscriber who never reaches it — stayed unknown to the server. Now the first ON_START of each identity in an app
 * session runs the same silent restore, and `identify` records its identity here so a later ON_START of the same
 * user does not repeat it. Process memory only: a new launch claims once again.
 *
 * The same rule as iOS `ExistingPurchaseClaim` (fixture `existing_purchase_claim_once_per_session`).
 */
internal class ExistingPurchaseClaimGate {
    private val claimed = HashSet<String>()

    /** Reserve the pass for [userId]. True the first time this session asks for that identity, false after. */
    @Synchronized
    fun begin(userId: String?): Boolean = claimed.add(sessionKey(userId))

    /** A pass that could not reach the server gives its identity back, so the next ON_START tries again. */
    @Synchronized
    fun forget(userId: String?) {
        claimed.remove(sessionKey(userId))
    }

    @Synchronized
    fun claimed(): Set<String> = claimed.toSet()

    companion object {
        /** The identity a pass is for: the user id, or `""` while anonymous. */
        fun sessionKey(userId: String?): String = if (userId.isNullOrEmpty()) "" else userId
    }
}
