package com.cirday.cirka;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.InputStream;
import java.util.Locale;

/* Cirday (Android): app-ka oo dhan wuxuu ku jiraa gudaha (assets/www), internet la'aanna wuu shaqeeyaa.
   Codsiyada cirday.com waxaa laga bixiyaa faylasha gudaha; wixii aan gudaha ku jirin (cimilada, dhulka) internetka ayaa laga keenaa.
   Dareemayaasha taleefanka si toos ah ayaa loogu gudbiyaa (sida Sky Map iyo Stellarium). */
public class MainActivity extends Activity implements SensorEventListener {
    private static final String HOME = "https://cirday.com/cirka/";
    private WebView web;
    private SensorManager sm;
    private Sensor rot;
    private boolean absolute = true;
    private final float[] rm = new float[9];
    private long lastSend = 0;
    private GeolocationPermissions.Callback geoCb;
    private String geoOrigin;
    private PermissionRequest camReq;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(0xFF05070F);
        /* Android 15+ (edge-to-edge): bogga waxaa la dhigaa inta u dhexeysa bar-ka sare iyo kan hoose */
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF05070F);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
            } else {
                v.setPadding(ins.getSystemWindowInsetLeft(), ins.getSystemWindowInsetTop(), ins.getSystemWindowInsetRight(), ins.getSystemWindowInsetBottom());
            }
            return ins;
        });
        setContentView(root);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " CirdayApp/1.2");
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebResourceRequest r) { return local(r.getUrl()); }
            });
        }
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) { return local(r.getUrl()); }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String h = u.getHost();
                if (h != null && (h.equals("cirday.com") || h.endsWith(".cirday.com"))) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) || hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION)) { cb.invoke(origin, true, false); return; }
                geoCb = cb; geoOrigin = origin;
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            }

            @Override
            public void onPermissionRequest(PermissionRequest req) {
                for (String r : req.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                        if (hasPerm(Manifest.permission.CAMERA)) req.grant(new String[]{r});
                        else { camReq = req; requestPermissions(new String[]{Manifest.permission.CAMERA}, 2); }
                        return;
                    }
                }
                req.deny();
            }
        });
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sm != null) {
            rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rot == null) rot = sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR);
            if (rot == null) { rot = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR); absolute = false; }
        }
        Uri data = getIntent() != null ? getIntent().getData() : null;
        if (b != null) web.restoreState(b);
        else web.loadUrl(data != null ? data.toString() : HOME);
    }

    /* faylasha gudaha: https://cirday.com/<path> -> assets/www/<path> */
    private WebResourceResponse local(Uri u) {
        try {
            String h = u.getHost(), path = u.getPath();
            if (h == null || path == null) return null;
            String a;
            if (h.equals("cirday.com") || h.equals("www.cirday.com")) {
                if (path.endsWith("/")) path += "index.html";
                a = "www" + path;
            } else if (h.equals("cdnjs.cloudflare.com") && path.endsWith("/three.min.js")) {
                a = "www/vendor/three.min.js";
            } else return null;
            InputStream in = getAssets().open(a);
            WebResourceResponse res = new WebResourceResponse(mime(a), mime(a).startsWith("text") || a.endsWith(".js") || a.endsWith(".json") ? "utf-8" : null, in);
            java.util.Map<String, String> hd = new java.util.HashMap<>();
            hd.put("Access-Control-Allow-Origin", "*");
            hd.put("Cache-Control", "no-cache");
            res.setResponseHeaders(hd);
            return res;
        } catch (Exception e) { return null; }
    }

    private static String mime(String a) {
        String x = a.substring(a.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        switch (x) {
            case "html": return "text/html";
            case "js": return "application/javascript";
            case "json": return "application/json";
            case "webmanifest": return "application/manifest+json";
            case "css": return "text/css";
            case "svg": return "image/svg+xml";
            case "webp": return "image/webp";
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "woff2": return "font/woff2";
            default: return "application/octet-stream";
        }
    }

    private boolean hasPerm(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        boolean ok = false;
        for (int r : res) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
        if (code == 1 && geoCb != null) { geoCb.invoke(geoOrigin, ok, false); geoCb = null; }
        if (code == 2 && camReq != null) { if (ok) camReq.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE}); else camReq.deny(); camReq = null; }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i != null && i.getData() != null) web.loadUrl(i.getData().toString());
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        if (sm != null && rot != null) sm.registerListener(this, rot, SensorManager.SENSOR_DELAY_GAME);
    }

    @Override
    protected void onPause() {
        if (sm != null) sm.unregisterListener(this);
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); web.saveState(b); }

    @Override
    public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    @Override
    public void onAccuracyChanged(Sensor s, int a) { }

    /* jihada taleefanka (alpha, beta, gamma) sida W3C DeviceOrientation: isla xisaabta Chrome */
    @Override
    public void onSensorChanged(SensorEvent e) {
        long now = SystemClock.uptimeMillis();
        if (now - lastSend < 16) return;
        lastSend = now;
        SensorManager.getRotationMatrixFromVector(rm, e.values);
        double a, bt, g;
        if (rm[8] > 0) { a = Math.atan2(-rm[1], rm[4]); bt = Math.asin(rm[7]); g = Math.atan2(-rm[6], rm[8]); }
        else if (rm[8] < 0) { a = Math.atan2(rm[1], -rm[4]); bt = -Math.asin(rm[7]); bt += (bt >= 0) ? -Math.PI : Math.PI; g = Math.atan2(rm[6], -rm[8]); }
        else { a = Math.atan2(rm[3], rm[0]); bt = (rm[7] > 0) ? Math.PI / 2 : -Math.PI / 2; g = 0; }
        if (a < 0) a += 2 * Math.PI;
        String js = String.format(Locale.US, "window.cirdaySensor&&cirdaySensor(%.3f,%.3f,%.3f,%d)", Math.toDegrees(a), Math.toDegrees(bt), Math.toDegrees(g), absolute ? 1 : 0);
        web.evaluateJavascript(js, null);
    }
}
