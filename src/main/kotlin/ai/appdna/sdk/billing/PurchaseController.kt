package ai.appdna.sdk.billing

import android.app.Activity

// SPEC-557 — an AppDNA paywall buys through the host's own purchase layer (RevenueCat, Adapty, or any other).
//
// The published SDK links neither RevenueCat nor Adapty, so under `BillingProvider.RevenueCat` / `Adapty` the
// SDK used to refuse every paywall purchase (`providerNotAvailable`) and leave the host to buy from the failure
// callback — the paywall never learned the outcome. A host now hands the SDK a purchase controller: a few lines
// that call its provider. The SDK calls it with the tapped product id and maps the outcome onto the same events,
// delegate calls and post-purchase routing as its own Play purchases. The provider makes, acknowledges and owns
// the purchase; the SDK never acknowledges or consumes on this path.

/** Where a controller purchase was started from. [paywallId] is null for a direct `AppDNA.billing.purchase`. */
data class AppDNAPurchaseContext(val paywallId: String?)

/** What a controller purchase ended in. */
sealed class AppDNAPurchaseOutcome {
    /**
     * The provider completed the purchase. Pass the Play ORDER id (`GPA.…`) when the provider exposes it
     * (RevenueCat `StoreTransaction.orderId`): it is what lets analytics count this purchase once against the
     * provider's webhook. Not the purchase token.
     */
    data class Purchased @JvmOverloads constructor(
        val orderId: String? = null,
        val purchaseToken: String? = null,
    ) : AppDNAPurchaseOutcome()

    /** The user closed the Play sheet. Not a failure: `purchase_canceled`, no failure banner. */
    object Cancelled : AppDNAPurchaseOutcome()

    /** Deferred payment / approval. Not a conversion and not a failure: `purchase_pending`. */
    object Pending : AppDNAPurchaseOutcome()

    /** The purchase failed; reported as `purchase_failed` with the error's message. */
    data class Failed(val error: Throwable) : AppDNAPurchaseOutcome()
}

/** What a controller restore ended in. */
sealed class AppDNARestoreOutcome {
    /** The product ids the user now owns (for RevenueCat, the product ids behind the active entitlements). */
    data class Restored(val productIds: List<String>) : AppDNARestoreOutcome()
    data class Failed(val error: Throwable) : AppDNARestoreOutcome()
}

/**
 * The host's purchase layer, as the SDK sees it. Set with `AppDNA.billing.setPurchaseController(...)`.
 *
 * Used when `billingProvider` is RevenueCat or Adapty (the provider owns purchases); under `storeKit2` (Play,
 * owned by the SDK) it is ignored. Held strongly until replaced or cleared with `setPurchaseController(null)`.
 */
interface AppDNAPurchaseController {
    /** Buy [productId] with the host's provider, from [activity] (the paywall's). No timeout. */
    suspend fun purchase(activity: Activity, productId: String, context: AppDNAPurchaseContext): AppDNAPurchaseOutcome

    /** Restore with the host's provider. */
    suspend fun restorePurchases(): AppDNARestoreOutcome
}

/**
 * A callback-style [AppDNAPurchaseController] for Java hosts (and for the Flutter / React Native bridges, whose
 * answer arrives asynchronously from Dart / JS). Each call must invoke its callback exactly once.
 */
abstract class AppDNACallbackPurchaseController : AppDNAPurchaseController {
    abstract fun purchase(activity: Activity, productId: String, context: AppDNAPurchaseContext, callback: (AppDNAPurchaseOutcome) -> Unit)
    abstract fun restorePurchases(callback: (AppDNARestoreOutcome) -> Unit)

    final override suspend fun purchase(activity: Activity, productId: String, context: AppDNAPurchaseContext): AppDNAPurchaseOutcome =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            purchase(activity, productId, context) { outcome -> if (cont.isActive) cont.resumeWith(Result.success(outcome)) }
        }

    final override suspend fun restorePurchases(): AppDNARestoreOutcome =
        kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            restorePurchases { outcome -> if (cont.isActive) cont.resumeWith(Result.success(outcome)) }
        }
}

/** The one controller the SDK uses. Survives `configure` / `shutdown`: it belongs to the host. */
internal object PurchaseControllerRegistry {
    @Volatile
    var current: AppDNAPurchaseController? = null
}

/** The store facts a controller purchase is reported with (read-only Play product details). */
internal data class ControllerStoreFacts(
    val priceMicros: Long?,
    val currency: String?,
    val isSubscription: Boolean,
    /** The order id of the owned Play purchase of the product (when the controller reported none). */
    val orderId: String? = null,
)

/** The `provider` value purchase events carry for a non-owning provider's wire name. */
internal fun controllerEventProvider(providerName: String): String = when (providerName) {
    "revenueCat" -> "revenuecat"
    "adapty" -> "adapty"
    else -> providerName
}

/**
 * SPEC-557 §7.3 — what the SDK says about its purchase setup, on `sdk_initialized` and every `session_start`: the
 * configured `billingProvider` wire name and whether a purchase controller is set. The console compares it with
 * "Purchases handled by" and warns on a mismatch (e.g. RevenueCat chosen, no controller installed).
 */
internal object BillingSetupReport {
    /** Set by `configure` from `AppDNAOptions.billingProvider` (before the first session starts). */
    @Volatile
    var requestedProvider: String? = null

    /** The properties both events carry. Null before `configure` (nothing to report). */
    fun properties(controllerSet: Boolean = PurchaseControllerRegistry.current != null): Map<String, Any>? {
        val provider = requestedProvider ?: return null
        return mapOf("billing_provider" to provider, "purchase_controller" to controllerSet)
    }
}
