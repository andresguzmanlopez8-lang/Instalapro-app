package com.instalapro.wisp;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.ump.ConsentForm;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Contenedor nativo de InstalaPro WISP.
 * Carga la app publicada en WebView y expone el puente nativo que espera la web:
 * window.base44NativeBridge.iap.purchase({productId}) / .restore() y
 * window.base44NativeBridge.ads.interstitial({unitId}), sobre Google Play
 * Billing y AdMob reales. El banner inferior solo se muestra en plan Gratis.
 */
public class MainActivity extends Activity {

    private static final int REQ_FILE_CHOOSER = 100;
    private static final int REQ_PERMISSIONS = 101;

    // Mismos IDs que la configuracion web (src/lib/monetizacion/config.js)
    private static final String PRODUCT_MONTHLY = "instalapro_pro_monthly";
    private static final String PRODUCT_YEARLY = "instalapro_pro_yearly";

    private static final String PREFS = "monetizacion";
    private static final String KEY_PRO = "pro_activo";
    private static final String KEY_PRODUCT = "producto";

    // Shim JS: define window.base44NativeBridge con promesas sobre el puente Java.
    private static final String SHIM_JS =
            "(function(){try{"
            + "window.base44App=window.base44App||true;"
            + "window.__ipIapPendientes=window.__ipIapPendientes||{};"
            + "window.__ipIapResolver=window.__ipIapResolver||function(id,res){var r=window.__ipIapPendientes[id];if(r){delete window.__ipIapPendientes[id];r(res);}};"
            + "function llamar(m,a){return new Promise(function(resolve){"
            + "if(!window.InstaProNative||typeof window.InstaProNative[m]!=='function'){resolve({success:false,activo:false,active:false,error:'native_unavailable'});return;}"
            + "var id='cb'+Date.now()+'_'+Math.floor(Math.random()*1000000);"
            + "window.__ipIapPendientes[id]=resolve;"
            + "try{window.InstaProNative[m](id,a||'');}catch(e){delete window.__ipIapPendientes[id];resolve({success:false,activo:false,active:false,error:'native_error'});}});}"
            + "window.base44NativeBridge=window.base44NativeBridge||{};"
            + "if(!window.base44NativeBridge.iap){window.base44NativeBridge.iap={"
            + "purchase:function(a){return llamar('purchase',(a&&a.productId)||'');},"
            + "restore:function(){return llamar('restore','');},"
            + "getStatus:function(){return llamar('restore','');}};}"
            + "if(!window.base44NativeBridge.ads){window.base44NativeBridge.ads={"
            + "interstitial:function(a){try{if(window.InstaProNative)window.InstaProNative.showInterstitial((a&&a.unitId)||'');}catch(e){}return Promise.resolve({});}};}"
            + "}catch(e){}})();";

    private WebView webView;
    private FrameLayout bannerContainer;
    private AdView bannerView;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingWebPermission;

    private BillingClient billingClient;
    private final Map<String, ProductDetails> productDetailsCache = new HashMap<>();
    private String compraEnCursoCallId;
    private String compraEnCursoProductId;
    private boolean proCache;

    private boolean adsInitialized;
    private InterstitialAd interstitialAd;
    private String lastInterstitialUnit;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        proCache = prefs.getBoolean(KEY_PRO, false);

        // Contenedor: WebView arriba, banner inferior (solo plan Gratis).
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.toolbar_background));

        webView = new WebView(this);
        webView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(webView);

        bannerContainer = new FrameLayout(this);
        bannerContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bannerContainer.setBackgroundColor(0xFFFFFFFF);
        bannerContainer.setVisibility(View.GONE);
        root.addView(bannerContainer);

        setContentView(root);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setGeolocationEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        WebView.setWebContentsDebuggingEnabled(false);

        // Puente nativo <-> web (compras y anuncios reales)
        webView.addJavascriptInterface(new NativeBridge(), "InstaProNative");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost() == null ? "" : uri.getHost();
                if (host.endsWith("base44.app") || host.endsWith("base44.com")
                        || host.endsWith("wixstatic.com") || host.endsWith("google.com")
                        || host.endsWith("gstatic.com") || host.endsWith("stripe.com")) {
                    return false;
                }
                // Cualquier otro destino se abre fuera de la app
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                inyectarPuente(view, url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                inyectarPuente(view, url);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                callback.invoke(origin, true, false);
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                pendingWebPermission = request;
                if (hasRuntimePermissions()) {
                    grantWebPermissions();
                } else {
                    requestPermissions(new String[]{
                            android.Manifest.permission.CAMERA,
                            android.Manifest.permission.RECORD_AUDIO,
                            android.Manifest.permission.ACCESS_FINE_LOCATION
                    }, REQ_PERMISSIONS);
                }
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE_CHOOSER);
                    return true;
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
            }
        });

        requestStoragePermissionsIfNeeded();
        webView.loadUrl(getString(R.string.start_url));

        initBilling();
        initAdsWithConsent();
    }

    private void inyectarPuente(WebView view, String url) {
        try {
            Uri uri = Uri.parse(url == null ? "" : url);
            String host = uri.getHost() == null ? "" : uri.getHost();
            if (host.endsWith("base44.app") || host.endsWith("base44.com")) {
                view.evaluateJavascript(SHIM_JS, null);
            }
        } catch (Exception ignored) {
        }
    }

    // ---------- Puente JS ----------
    private class NativeBridge {
        @JavascriptInterface
        public void purchase(String callId, String productId) {
            runOnUiThread(() -> startPurchase(callId, productId == null ? "" : productId.trim()));
        }

        @JavascriptInterface
        public void restore(String callId) {
            runOnUiThread(() -> startRestore(callId));
        }

        @JavascriptInterface
        public boolean isPro() {
            return proCache;
        }

        @JavascriptInterface
        public void showInterstitial(String unitId) {
            runOnUiThread(() -> showInterstitial(unitId == null ? "" : unitId.trim()));
        }
    }

    private void resolverLlamada(String callId, JSONObject resultado) {
        if (callId == null || webView == null) {
            return;
        }
        String js = "window.__ipIapResolver&&window.__ipIapResolver("
                + JSONObject.quote(callId) + "," + resultado.toString() + ")";
        webView.evaluateJavascript(js, null);
    }

    private void resolverFallo(String callId, String error) {
        JSONObject r = new JSONObject();
        try {
            r.put("success", false);
            r.put("activo", proCache);
            r.put("active", proCache);
            if (error != null) {
                r.put("error", error);
            }
        } catch (Exception ignored) {
        }
        resolverLlamada(callId, r);
    }

    private JSONObject resultadoCompra(boolean ok, Purchase p) {
        JSONObject r = new JSONObject();
        try {
            r.put("success", ok);
            r.put("activo", ok);
            r.put("active", ok);
            if (ok && p != null) {
                if (!p.getProducts().isEmpty()) {
                    r.put("productId", p.getProducts().get(0));
                }
                if (p.getOrderId() != null) {
                    r.put("orderId", p.getOrderId());
                }
                if (p.getPurchaseToken() != null) {
                    r.put("purchaseToken", p.getPurchaseToken());
                }
            }
        } catch (Exception ignored) {
        }
        return r;
    }

    private void guardarEntitlement(boolean pro, String productId) {
        proCache = pro;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_PRO, pro)
                .putString(KEY_PRODUCT, productId == null ? "" : productId)
                .apply();
        aplicarVisibilidadBanner();
    }

    // ---------- Google Play Billing ----------//
    private void initBilling() {
        billingClient = BillingClient.newBuilder(this)
                .setListener(this::onPurchasesUpdated)
                .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder()
                                .enableOneTimeProducts()
                                .build())
                .build();
        conectarBilling(() -> {
            cargarDetallesProductos();
            refrescarEntitlement(null);
        });
    }

    private void conectarBilling(Runnable alConectar) {
        if (billingClient == null) {
            if (alConectar != null) {
                alConectar.run();
            }
            return;
        }
        if (billingClient.isReady()) {
            if (alConectar != null) {
                alConectar.run();
            }
            return;
        }
        billingClient.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult billingResult) {
                if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK
                        && alConectar != null) {
                    alConectar.run();
                }
            }

            @Override
            public void onBillingServiceDisconnected() {
            }
        });
    }

    private boolean esProductoNuestro(String productId) {
        return PRODUCT_MONTHLY.equals(productId) || PRODUCT_YEARLY.equals(productId);
    }

    private void cargarDetallesProductos() {
        if (billingClient == null || !billingClient.isReady()) {
            return;
        }
        List<QueryProductDetailsParams.Product> products = new ArrayList<>();
        products.add(QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build());
        products.add(QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build());
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                .setProductList(products)
                .build();
        billingClient.queryProductDetailsAsync(params, (billingResult, queryResult) -> {
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK
                    && queryResult != null && queryResult.getProductDetailsList() != null) {
                for (ProductDetails pd : queryResult.getProductDetailsList()) {
                    productDetailsCache.put(pd.getProductId(), pd);
                }
            }
        });
    }

    private void startPurchase(String callId, String productId) {
        if (!esProductoNuestro(productId)) {
            resolverFallo(callId, "product_invalid");
            return;
        }
        compraEnCursoCallId = callId;
        compraEnCursoProductId = productId;
        conectarBilling(() -> lanzarFlujoCompra(callId, productId));
    }

    private void lanzarFlujoCompra(String callId, String productId) {
        if (billingClient == null || !billingClient.isReady()) {
            resolverFallo(callId, "billing_not_ready");
            return;
        }
        ProductDetails pd = productDetailsCache.get(productId);
        if (pd == null || pd.getSubscriptionOfferDetails() == null
                || pd.getSubscriptionOfferDetails().isEmpty()) {
            // Cargar detalles de este producto y reintentar una vez
            List<QueryProductDetailsParams.Product> products = new ArrayList<>();
            products.add(QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(productId)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build());
            billingClient.queryProductDetailsAsync(
                    QueryProductDetailsParams.newBuilder().setProductList(products).build(),
                    (billingResult, queryResult) -> {
                        java.util.List<ProductDetails> productDetailsList =
                                queryResult == null ? null : queryResult.getProductDetailsList();
                        if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK
                                && productDetailsList != null && !productDetailsList.isEmpty()) {
                            ProductDetails p0 = productDetailsList.get(0);
                            productDetailsCache.put(p0.getProductId(), p0);
                            launchFlow(callId, p0);
                        } else {
                            resolverFallo(callId, "product_not_found");
                        }
                    });
            return;
        }
        launchFlow(callId, pd);
    }

    private void launchFlow(String callId, ProductDetails pd) {
        if (pd.getSubscriptionOfferDetails() == null
                || pd.getSubscriptionOfferDetails().isEmpty()) {
            resolverFallo(callId, "offer_not_found");
            return;
        }
        String offerToken = pd.getSubscriptionOfferDetails().get(0).getOfferToken();
        BillingFlowParams params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(java.util.Collections.singletonList(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                                .setProductDetails(pd)
                                .setOfferToken(offerToken)
                                .build()))
                .build();
        BillingResult result = billingClient.launchBillingFlow(this, params);
        if (result.getResponseCode() != BillingClient.BillingResponseCode.OK) {
            resolverFallo(callId, "launch_failed_" + result.getResponseCode());
        }
    }

    private void onPurchasesUpdated(BillingResult billingResult, List<Purchase> purchases) {
        String callId = compraEnCursoCallId;
        compraEnCursoCallId = null;
        if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK
                && purchases != null && !purchases.isEmpty()) {
            Purchase activa = null;
            for (Purchase p : purchases) {
                if (!p.getProducts().isEmpty() && esProductoNuestro(p.getProducts().get(0))
                        && p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                    activa = p;
                    if (!p.isAcknowledged()) {
                        reconocer(p);
                    }
                }
            }
            if (activa != null) {
                String pid = activa.getProducts().isEmpty() ? "" : activa.getProducts().get(0);
                guardarEntitlement(true, pid);
                if (callId != null) {
                    resolverLlamada(callId, resultadoCompra(true, activa));
                }
                return;
            }
        }
        if (callId != null) {
            JSONObject r = new JSONObject();
            try {
                r.put("success", false);
                r.put("activo", proCache);
                r.put("active", proCache);
                r.put("cancelled",
                        billingResult.getResponseCode() == BillingClient.BillingResponseCode.USER_CANCELED);
                r.put("error", "billing_" + billingResult.getResponseCode());
            } catch (Exception ignored) {
            }
            resolverLlamada(callId, r);
        }
    }

    private void reconocer(Purchase p) {
        if (billingClient == null || p.getPurchaseToken() == null) {
            return;
        }
        billingClient.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(p.getPurchaseToken())
                        .build(),
                billingResult -> { });
    }

    private void startRestore(String callId) {
        conectarBilling(() -> refrescarEntitlement(callId));
    }

    private void refrescarEntitlement(String callId) {
        if (billingClient == null || !billingClient.isReady()) {
            resolverFallo(callId, "billing_not_ready");
            return;
        }
        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build();
        billingClient.queryPurchasesAsync(params, (billingResult, purchases) -> {
            Purchase activa = null;
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK
                    && purchases != null) {
                for (Purchase p : purchases) {
                    if (!p.getProducts().isEmpty() && esProductoNuestro(p.getProducts().get(0))
                            && p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
                        activa = p;
                        if (!p.isAcknowledged()) {
                            reconocer(p);
                        }
                    }
                }
            }
            if (activa != null) {
                String pid = activa.getProducts().isEmpty() ? "" : activa.getProducts().get(0);
                guardarEntitlement(true, pid);
                if (callId != null) {
                    resolverLlamada(callId, resultadoCompra(true, activa));
                }
            } else {
                guardarEntitlement(false, "");
                if (callId != null) {
                    JSONObject r = new JSONObject();
                    try {
                        r.put("success", false);
                        r.put("activo", false);
                        r.put("active", false);
                    } catch (Exception ignored) {
                    }
                    resolverLlamada(callId, r);
                }
            }
        });
    }

    // ---------- AdMob (solo plan Gratis) ----------
    private void initAdsWithConsent() {
        try {
            ConsentInformation consentInfo = UserMessagingPlatform.getConsentInformation(this);
            ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
            consentInfo.requestConsentInfoUpdate(this, params,
                    () -> {
                        if (consentInfo.getConsentStatus() == ConsentInformation.ConsentStatus.REQUIRED) {
                            UserMessagingPlatform.loadConsentForm(this,
                                    form -> form.show(this, formError -> initMobileAds()),
                                    formError -> initMobileAds());
                        } else {
                            initMobileAds();
                        }
                    },
                    formError -> initMobileAds());
        } catch (Exception e) {
            initMobileAds();
        }
    }

    private void initMobileAds() {
        if (adsInitialized) {
            return;
        }
        adsInitialized = true;
        MobileAds.initialize(this, status -> {
            setupBanner();
            loadInterstitial(getString(R.string.admob_interstitial_unit));
            aplicarVisibilidadBanner();
        });
    }

    private void setupBanner() {
        if (bannerView != null || bannerContainer == null) {
            return;
        }
        bannerView = new AdView(this);
        bannerView.setAdUnitId(getString(R.string.admob_banner_unit));
        bannerView.setAdSize(AdSize.BANNER);
        bannerContainer.addView(bannerView);
        bannerView.loadAd(new AdRequest.Builder().build());
    }

    private void aplicarVisibilidadBanner() {
        if (bannerContainer == null) {
            return;
        }
        boolean mostrar = adsInitialized && !proCache;
        bannerContainer.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        if (mostrar && bannerView != null) {
            // Recargar suave al volver a Free para rellenar el espacio
            try {
                bannerView.loadAd(new AdRequest.Builder().build());
            } catch (Exception ignored) {
            }
        }
    }

    private void loadInterstitial(String unitId) {
        String unit = (unitId == null || unitId.trim().isEmpty())
                ? getString(R.string.admob_interstitial_unit) : unitId.trim();
        lastInterstitialUnit = unit;
        if (!adsInitialized || proCache || interstitialAd != null) {
            return;
        }
        InterstitialAd.load(this, unit, new AdRequest.Builder().build(),
                new InterstitialAdLoadCallback() {
                    @Override
                    public void onAdLoaded(InterstitialAd ad) {
                        interstitialAd = ad;
                        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
                            @Override
                            public void onAdDismissedFullScreenContent() {
                                interstitialAd = null;
                                loadInterstitial(lastInterstitialUnit);
                            }

                            @Override
                            public void onAdFailedToShowFullScreenContent(
                                    com.google.android.gms.ads.AdError error) {
                                interstitialAd = null;
                                loadInterstitial(lastInterstitialUnit);
                            }
                        });
                    }

                    @Override
                    public void onAdFailedToLoad(LoadAdError error) {
                        interstitialAd = null;
                    }
                });
    }

    private void showInterstitial(String unitId) {
        if (proCache) {
            return;
        }
        String unit = (unitId == null || unitId.trim().isEmpty())
                ? getString(R.string.admob_interstitial_unit) : unitId.trim();
        if (interstitialAd != null && unit.equals(lastInterstitialUnit)) {
            interstitialAd.show(this);
        } else {
            loadInterstitial(unit);
        }
    }

    // ---------- WebView: permisos y archivos (sin cambios) ----------
    private boolean hasRuntimePermissions() {
        return checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void grantWebPermissions() {
        if (pendingWebPermission != null) {
            pendingWebPermission.grant(pendingWebPermission.getResources());
            pendingWebPermission = null;
        }
    }

    private void requestStoragePermissionsIfNeeded() {
        if (!hasRuntimePermissions()) {
            requestPermissions(new String[]{
                    android.Manifest.permission.CAMERA,
                    android.Manifest.permission.ACCESS_FINE_LOCATION
            }, REQ_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            grantWebPermissions();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE_CHOOSER) {
            if (fileCallback != null) {
                Uri[] result = null;
                if (resultCode == RESULT_OK && data != null) {
                    if (data.getClipData() != null) {
                        int count = data.getClipData().getItemCount();
                        result = new Uri[count];
                        for (int i = 0; i < count; i++) {
                            result[i] = data.getClipData().getItemAt(i).getUri();
                        }
                    } else if (data.getData() != null) {
                        result = new Uri[]{data.getData()};
                    }
                }
                fileCallback.onReceiveValue(result);
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        if (billingClient != null) {
            billingClient.endConnection();
            billingClient = null;
        }
        super.onDestroy();
    }
}
