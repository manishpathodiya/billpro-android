package com.billpro.invoice

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var adContainer: FrameLayout
    private lateinit var billingManager: BillingManager
    private var bannerAdView: AdView? = null
    private var interstitialAd: InterstitialAd? = null
    private var isProUser: Boolean = false
    private var actionCountForAd: Int = 0
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = fileUploadCallback
        fileUploadCallback = null
        if (callback == null) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            callback.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        } else {
            callback.onReceiveValue(null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Root layout: WebView (flex 1) + Bottom AdMob Banner Container (hidden for Pro users)
        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        adContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        rootLayout.addView(webView)
        rootLayout.addView(adContainer)
        setContentView(rootLayout)

        ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // Init Google Play Billing
        billingManager = BillingManager(this, getString(R.string.pro_product_id)) { pro ->
            updateProState(pro)
        }
        isProUser = billingManager.isProCached()
        billingManager.startConnection()

        // Init Google AdMob only for free users
        if (!isProUser) {
            MobileAds.initialize(this) {
                loadBannerAd()
                loadInterstitialAd()
            }
        } else {
            adContainer.visibility = View.GONE
        }

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                webView.evaluateJavascript("window.setProStatus && window.setProStatus($isProUser)", null)
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                fileUploadCallback?.onReceiveValue(null)
                fileUploadCallback = filePathCallback
                return try {
                    val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    fileChooserLauncher.launch(intent)
                    true
                } catch (e: Exception) {
                    fileUploadCallback = null
                    false
                }
            }
        }

        webView.addJavascriptInterface(AndroidBridge(this), "AndroidBridge")
        webView.loadUrl("file:///android_asset/www/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleAndroidBack && window.handleAndroidBack()") { result ->
                    if (result != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    private fun updateProState(pro: Boolean) {
        isProUser = pro
        if (pro) {
            bannerAdView?.destroy()
            bannerAdView = null
            adContainer.removeAllViews()
            adContainer.visibility = View.GONE
            interstitialAd = null
        }
        webView.evaluateJavascript("window.setProStatus && window.setProStatus($pro)", null)
    }

    private fun loadBannerAd() {
        if (isProUser) return
        val adView = AdView(this).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = getString(R.string.admob_banner_id)
        }
        bannerAdView = adView
        adContainer.removeAllViews()
        adContainer.addView(adView)
        adContainer.visibility = View.VISIBLE
        adView.loadAd(AdRequest.Builder().build())
    }

    private fun loadInterstitialAd() {
        if (isProUser) return
        InterstitialAd.load(
            this,
            getString(R.string.admob_interstitial_id),
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitialAd = ad }
                override fun onAdFailedToLoad(error: LoadAdError) { interstitialAd = null }
            }
        )
    }

    override fun onDestroy() {
        bannerAdView?.destroy()
        billingManager.endConnection()
        super.onDestroy()
    }

    inner class AndroidBridge(private val context: Context) {

        @JavascriptInterface
        fun printInvoice(jobName: String) {
            runOnUiThread {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val safeName = jobName.ifBlank { "BillPro_Invoice" }
                val printAdapter = webView.createPrintDocumentAdapter(safeName)
                printManager.print(safeName, printAdapter, PrintAttributes.Builder().build())
            }
        }

        @JavascriptInterface
        fun shareText(text: String) {
            runOnUiThread {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Bill via"))
            }
        }

        @JavascriptInterface
        fun exportJson(filename: String, jsonContent: String) {
            exportFile(filename, jsonContent, "application/json")
        }

        @JavascriptInterface
        fun exportFile(filename: String, content: String, mimeType: String) {
            runOnUiThread {
                try {
                    val dir = File(context.cacheDir, "backups").apply { mkdirs() }
                    val safeFile = filename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val outFile = File(dir, safeFile)
                    outFile.writeText(content, Charsets.UTF_8)

                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        outFile
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType.ifBlank { "*/*" }
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Save / Share File"))
                } catch (e: Exception) {
                    Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun buyPro() {
            runOnUiThread { billingManager.launchProPurchase() }
        }

        @JavascriptInterface
        fun restorePro() {
            runOnUiThread { billingManager.restorePurchases(silent = false) }
        }

        @JavascriptInterface
        fun maybeShowInterstitial() {
            runOnUiThread {
                if (isProUser) return@runOnUiThread
                actionCountForAd += 1
                // Non-intrusive: show at most once every 3 saved bills
                if (actionCountForAd % 3 == 0 && interstitialAd != null) {
                    interstitialAd?.show(this@MainActivity)
                    interstitialAd = null
                    loadInterstitialAd()
                }
            }
        }
    }
}
