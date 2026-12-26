package app.kalenderglobal.billing

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * "Remove ads": a one-time, non-consumable Play in-app product. The result is
 * cached so ads never flash on start, and re-checked with Play on every
 * launch (a refund turns ads back on).
 *
 * Create the product in Play Console > Monetize > Products > In-app products
 * with the id [PRODUCT_ID] before release.
 */
object Premium {
    const val PRODUCT_ID = "remove_ads"
    private const val PREFS = "premium"

    /** True when the user bought "remove ads". Read by Ads. */
    var active by mutableStateOf(false)
        private set

    /** Localised price from Play, e.g. "Rp 25.000"; null until loaded or when billing isn't available. */
    var price by mutableStateOf<String?>(null)
        private set

    private lateinit var appContext: Context
    private var client: BillingClient? = null
    private var details: ProductDetails? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        active = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("active", false)
        val c = BillingClient.newBuilder(appContext)
            .setListener { result, purchases ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty(), fromQuery = false)
            }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
        client = c
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    refresh()
                    loadDetails()
                }
            }

            override fun onBillingServiceDisconnected() {}
        })
    }

    private fun saveActive(on: Boolean) {
        val changed = active != on
        active = on
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("active", on).apply()
        // The month widget is unlocked (or locked again after a refund).
        if (changed) runCatching { app.kalenderglobal.widget.MonthWidget.refreshAll(appContext) }
    }

    private fun loadDetails() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRODUCT_ID)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build(),
            ),
        ).build()
        client?.queryProductDetailsAsync(params) { result, res ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                details = res.productDetailsList.firstOrNull { it.productId == PRODUCT_ID }
                price = details?.oneTimePurchaseOfferDetails?.formattedPrice
            }
        }
    }

    /** Asks Play which products this account owns ("Restore purchase"). */
    fun refresh() {
        val c = client ?: return
        c.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, fromQuery = true)
        }
    }

    private fun handle(purchases: List<Purchase>, fromQuery: Boolean) {
        val owned = purchases.filter { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
        owned.filter { !it.isAcknowledged }.forEach { p ->
            // Unacknowledged purchases are refunded by Play after 3 days.
            client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
        }
        if (owned.isNotEmpty()) saveActive(true)
        else if (fromQuery) saveActive(false)
    }

    /** Opens Play's purchase sheet. Returns false when the product isn't available (not set up or no Play Store). */
    fun buy(activity: Activity): Boolean {
        val d = details ?: run { loadDetails(); return false }
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()),
        ).build()
        return client?.launchBillingFlow(activity, params)?.responseCode == BillingClient.BillingResponseCode.OK
    }
}
