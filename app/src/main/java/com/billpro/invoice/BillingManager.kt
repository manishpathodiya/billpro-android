package com.billpro.invoice

import android.app.Activity
import android.content.Context
import android.widget.Toast
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

class BillingManager(
    private val activity: Activity,
    private val productId: String,
    private val onProStatusChanged: (Boolean) -> Unit
) : PurchasesUpdatedListener {

    private val prefs = activity.getSharedPreferences("billpro_prefs", Context.MODE_PRIVATE)
    private var billingClient: BillingClient = BillingClient.newBuilder(activity)
        .setListener(this)
        .enablePendingPurchases()
        .build()

    fun isProCached(): Boolean = prefs.getBoolean("is_pro", false)

    fun startConnection() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    restorePurchases(silent = true)
                }
            }
            override fun onBillingServiceDisconnected() {
                // Will reconnect automatically on next action
            }
        })
    }

    fun launchProPurchase() {
        if (!billingClient.isReady) {
            Toast.makeText(activity, "Connecting to Google Play...", Toast.LENGTH_SHORT).show()
            startConnection()
            return
        }
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        billingClient.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && productDetailsList.isNotEmpty()) {
                val flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(
                        listOf(
                            BillingFlowParams.ProductDetailsParams.newBuilder()
                                .setProductDetails(productDetailsList[0])
                                .build()
                        )
                    )
                    .build()
                activity.runOnUiThread {
                    billingClient.launchBillingFlow(activity, flowParams)
                }
            } else {
                activity.runOnUiThread {
                    Toast.makeText(activity, "Pro product not available yet on Play Store", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun restorePurchases(silent: Boolean = false) {
        if (!billingClient.isReady) {
            if (!silent) Toast.makeText(activity, "Google Play unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                var owned = false
                for (purchase in purchases) {
                    if (purchase.products.contains(productId) && purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        owned = true
                        acknowledgeIfNeeded(purchase)
                    }
                }
                prefs.edit().putBoolean("is_pro", owned).apply()
                activity.runOnUiThread {
                    onProStatusChanged(owned)
                    if (!silent) {
                        val msg = if (owned) "BillPro Pro Restored!" else "No active Pro purchase found"
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                if (purchase.products.contains(productId) && purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    acknowledgeIfNeeded(purchase)
                    prefs.edit().putBoolean("is_pro", true).apply()
                    activity.runOnUiThread { onProStatusChanged(true) }
                }
            }
        }
    }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (!purchase.isAcknowledged) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(ackParams) { }
        }
    }

    fun endConnection() {
        billingClient.endConnection()
    }
}
