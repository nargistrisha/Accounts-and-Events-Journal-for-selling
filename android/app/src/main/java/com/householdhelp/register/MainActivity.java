package com.householdhelp.register;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.File;
import android.webkit.GeolocationPermissions;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.WebViewAssetLoader;
import android.view.View;
import android.widget.LinearLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.content.SharedPreferences;
import android.util.Base64;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.security.SecureRandom;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private static final int PICK = 11, LOC = 12;
    private Uri camUri;                                  // where the phone's camera app writes a receipt photo
    private GeolocationPermissions.Callback locCb;       // waits for the location permission answer
    private String locOrigin;
    private SecureStore secure;
    private TrialGuard trial;
    private PlayBilling billing;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        // Android 15+ draws apps edge-to-edge. Keep the page clear of the status bar, navigation bar and keyboard.
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        final View topPad = new View(this), botPad = new View(this);
        topPad.setBackgroundColor(0xFF0E7C66);
        botPad.setBackgroundColor(0xFFF3F6F4);
        root.addView(topPad, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0));
        root.addView(web, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(botPad, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0));
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            Insets bars = ins.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = ins.getInsets(WindowInsetsCompat.Type.ime());
            topPad.getLayoutParams().height = bars.top;
            botPad.getLayoutParams().height = Math.max(bars.bottom, ime.bottom);
            topPad.requestLayout(); botPad.requestLayout();
            v.setPadding(bars.left, 0, bars.right, 0);
            return WindowInsetsCompat.CONSUMED;
        });
        setContentView(root);
        // Back button / gesture. Android 16 apps must use this callback; older phones still use onBackPressed below.
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                (OnBackInvokedCallback) () -> { if (web.canGoBack()) web.goBack(); else finish(); });
        }
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .addPathHandler("/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if ("appassets.androidplatform.net".equals(r.getUrl().getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); }
                catch (Exception e) {   // e.g. a upi:// link and no UPI app installed
                    android.widget.Toast.makeText(MainActivity.this, "No app found to open this link.", android.widget.Toast.LENGTH_LONG).show();
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            // Weather for your area: ask Android for (approximate) location only when the page asks for it,
            // and answer the page AFTER you tap Allow or Don't allow.
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    cb.invoke(origin, true, false);
                } else {
                    locCb = cb; locOrigin = origin;
                    requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, LOC);
                }
            }
            // File pickers: "Take photo" opens the phone's camera app, "Choose picture" opens the gallery/files.
            // The camera app saves into this app's own cache, so no CAMERA or storage permission is needed.
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                camUri = null;
                try {
                    boolean images = false;
                    for (String t : p.getAcceptTypes()) if (t != null && t.startsWith("image")) images = true;
                    if (images && p.isCaptureEnabled()) {
                        Intent cam = cameraIntent();
                        if (cam == null) throw new Exception("no camera");
                        startActivityForResult(cam, PICK);
                    } else if (images) {
                        Intent pick = Intent.createChooser(p.createIntent(), "Choose a picture");
                        Intent cam = cameraIntent();
                        if (cam != null) pick.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{cam});
                        startActivityForResult(pick, PICK);
                    } else {
                        startActivityForResult(p.createIntent(), PICK);
                    }
                } catch (Exception e) { chooser = null; return false; }
                return true;
            }
        });
        web.addJavascriptInterface(new AuthBridge(), "AndroidAuth");
        web.addJavascriptInterface(new FileBridge(this), "AndroidFiles");
        web.addJavascriptInterface(new GoogleBridge(), "AndroidGoogle");
        web.addJavascriptInterface(new DeviceBridge(), "AndroidDevice");
        secure = new SecureStore(this);
        trial = new TrialGuard(this, secure);
        web.addJavascriptInterface(new TrialBridge(), "AndroidTrial");
        if (BuildConfig.PLAY_BILLING) {       // only the Google Play build (-PplayBilling=true) contains Play Billing
            billing = new PlayBilling(this, secure, () -> runOnUiThread(() -> web.evaluateJavascript("window.__billingChanged&&__billingChanged()", null)));
            web.addJavascriptInterface(new BillingBridge(), "AndroidBilling");
        }
        web.loadUrl("https://appassets.androidplatform.net/index.html");
    }

    private Intent cameraIntent() {
        try {
            File dir = new File(getCacheDir(), "camera");
            dir.mkdirs();
            File f = File.createTempFile("receipt", ".jpg", dir);
            camUri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, camUri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return i;
        } catch (Exception e) {
            camUri = null;
            return null;
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == LOC && locCb != null) {
            boolean ok = false;
            for (int r : results) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
            locCb.invoke(locOrigin, ok, false);
            locCb = null;
        } else super.onRequestPermissionsResult(code, perms, results);
    }

    // ---- Fingerprint / screen-lock unlock, called from the web app ----
    private class AuthBridge {
        @JavascriptInterface public boolean available() { return canAuth(); }
        @JavascriptInterface public void verify(final String id) { runOnUiThread(() -> startAuth(id)); }
    }

    private boolean canAuth() {
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricManager bm = getSystemService(BiometricManager.class);
            return bm != null && bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK
                | BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS;
        }
        KeyguardManager km = getSystemService(KeyguardManager.class);
        return km != null && km.isDeviceSecure();
    }

    private void finishAuth(String id, String result) {
        web.evaluateJavascript("window.__authDone(" + JSONObject.quote(id) + "," + JSONObject.quote(result) + ")", null);
    }

    private void startAuth(final String id) {
        if (!canAuth()) {
            finishAuth(id, "Set up a fingerprint or screen lock in your phone's Settings first.");
            return;
        }
        BiometricPrompt.Builder b = new BiometricPrompt.Builder(this)
            .setTitle("Unlock Daily Expenses and Events Journal")
            .setSubtitle("Use your fingerprint");
        if (Build.VERSION.SDK_INT >= 30) {
            b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK
                | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else {
            b.setDeviceCredentialAllowed(true);
        }
        b.build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { finishAuth(id, "ok"); }
            @Override public void onAuthenticationError(int code, CharSequence msg) { finishAuth(id, ""); }
        });
    }


    // ---- Free-trial timer (encrypted, anti-cheat) ----
    private class TrialBridge {
        @JavascriptInterface public String state() { return trial.state(); }
    }

    // ---- Google Play purchases (Google Play build only) ----
    private class BillingBridge {
        @JavascriptInterface public String state() { return billing.state(); }
        @JavascriptInterface public void refresh() { runOnUiThread(() -> billing.refresh()); }
        @JavascriptInterface public void buy(String productId) {
            if (PlayBilling.LIFETIME.equals(productId) || PlayBilling.YEARLY.equals(productId)) billing.buy(productId);
        }
    }

    // ---- Device id for the licence (stays the same after clearing data or reinstalling this app) ----
    private class DeviceBridge {
        @JavascriptInterface public String id() {
            try { String v = android.provider.Settings.Secure.getString(getContentResolver(), android.provider.Settings.Secure.ANDROID_ID); return v == null ? "" : v; }
            catch (Exception e) { return ""; }
        }
    }

    // ---- Google sign-in (hidden Drive app folder). Uses the system browser: Google blocks sign-in inside a WebView. ----
    // The SAME Google "Desktop app" OAuth client is used by the Windows app and this app, so both see the same hidden Drive folder.
    // Flow: open Google in the browser -> Google sends the browser to http://127.0.0.1:PORT (a tiny server inside this app listens)
    // -> the page tells the person to go back and opens this app again through the com.householdhelp.register:/oauth2redirect link.
    private static final String G_SCOPE = "https://www.googleapis.com/auth/drive.appdata openid email";
    private static final String G_RETURN = "com.householdhelp.register:/oauth2redirect";
    private String gAccess; private long gExp;
    private java.net.ServerSocket gServer;

    private SharedPreferences gp() { return getSharedPreferences("google-auth", MODE_PRIVATE); }
    private String gRes(String name) {
        int r = getResources().getIdentifier(name, "string", getPackageName());
        return r == 0 ? "" : getString(r);
    }
    private String gCred() { return "client_id=" + enc(gRes("google_client_id")) + "&client_secret=" + enc(gRes("google_client_secret")); }
    private void gDone(String id, boolean ok, String v) {
        final String js = "window.__gaCb(" + id + "," + ok + "," + JSONObject.quote(v == null ? "" : v) + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }
    private static String b64u(byte[] b) { return Base64.encodeToString(b, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING); }
    private static String rnd(int n) { byte[] b = new byte[n]; new SecureRandom().nextBytes(b); return b64u(b); }
    private static String enc(String s) { try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }

    private JSONObject gPost(String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://oauth2.googleapis.com/token").openConnection();
        c.setConnectTimeout(20000); c.setReadTimeout(30000); c.setRequestMethod("POST"); c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while (in != null && (n = in.read(buf)) > 0) bo.write(buf, 0, n);
        JSONObject j = new JSONObject(bo.size() == 0 ? "{}" : bo.toString("UTF-8"));
        if (code >= 400) {
            String err = j.optString("error", "http " + code);
            throw new Exception(err.equals("invalid_grant") ? "Google access ended. Please sign in again." : j.optString("error_description", err));
        }
        return j;
    }

    private void gCloseServer() { try { if (gServer != null) gServer.close(); } catch (Exception e) { } gServer = null; }

    /** Waits (on a background thread) for the browser to arrive at 127.0.0.1, then trades the code for tokens. */
    private void gListen(final String id, final java.net.ServerSocket srv, final String verifier, final String state, final String redirect) {
        new Thread(() -> {
            try {
                srv.setSoTimeout(5 * 60 * 1000);
                String code = null, err = null;
                while (code == null && err == null) {
                    java.net.Socket s = srv.accept();
                    try {
                        s.setSoTimeout(10000);
                        java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(s.getInputStream(), "UTF-8"));
                        String line = r.readLine();                                  // GET /?code=...&state=... HTTP/1.1
                        String q = "";
                        if (line != null && line.startsWith("GET ")) { String[] p = line.split(" "); if (p.length > 1) q = p[1]; }
                        Uri u = Uri.parse("http://127.0.0.1" + q);
                        boolean ours = u.getQueryParameter("code") != null || u.getQueryParameter("error") != null;
                        String page;
                        if (ours) {
                            err = u.getQueryParameter("error");
                            if (err == null && !state.equals(u.getQueryParameter("state"))) err = "state";
                            if (err == null) code = u.getQueryParameter("code");
                            page = "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'><meta http-equiv='refresh' content='0;url=" + G_RETURN + "'></head>"
                                + "<body style='font-family:sans-serif;text-align:center;margin-top:60px'><h2>" + (err == null ? "Signed in." : "Sign-in was cancelled.") + "</h2>"
                                + "<p><a href='" + G_RETURN + "' style='font-size:20px'>Tap here to go back to the app</a></p></body></html>";
                        } else page = "<html><body>Waiting for Google…</body></html>";
                        byte[] body = page.getBytes("UTF-8");
                        OutputStream o = s.getOutputStream();
                        o.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                        o.write(body); o.flush();
                    } finally { try { s.close(); } catch (Exception e) { } }
                }
                gCloseServer();
                if (err != null || code == null) { gDone(id, false, "Sign-in was cancelled."); return; }
                JSONObject j = gPost(gCred() + "&grant_type=authorization_code&code=" + enc(code) + "&code_verifier=" + enc(verifier) + "&redirect_uri=" + enc(redirect));
                String refresh = j.optString("refresh_token", "");
                if (refresh.isEmpty()) throw new Exception("Google did not return a long-term sign-in. Remove the app at myaccount.google.com/permissions and try again.");
                String email = "";
                try {
                    String p = j.getString("id_token").split("\\.")[1];
                    email = new JSONObject(new String(Base64.decode(p, Base64.URL_SAFE), "UTF-8")).optString("email", "");
                } catch (Exception e) { }
                if (email.isEmpty()) throw new Exception("Could not read your Google email.");
                gp().edit().putString("refresh", refresh).putString("email", email).apply();
                gAccess = j.getString("access_token"); gExp = System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 60) * 1000;
                gDone(id, true, email);
            } catch (java.net.SocketTimeoutException e) {
                gCloseServer(); gDone(id, false, "Sign-in took too long. Try again.");
            } catch (Exception e) {
                gCloseServer(); gDone(id, false, String.valueOf(e.getMessage()));
            }
        }).start();
    }

    private class GoogleBridge {
        @JavascriptInterface public String state() {
            String em = gp().getString("email", "");
            try { return new JSONObject().put("email", gp().getString("refresh", "").isEmpty() ? "" : em).toString(); }
            catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void signIn(final String id) {
            runOnUiThread(() -> {
                String cid = gRes("google_client_id");
                if (cid.isEmpty() || cid.startsWith("PASTE")) { gDone(id, false, "Google sign-in is not set up in this build (res/values/google_oauth.xml)."); return; }
                try {
                    gCloseServer();
                    java.net.ServerSocket srv = new java.net.ServerSocket(0, 5, java.net.InetAddress.getByName("127.0.0.1"));
                    gServer = srv;
                    String redirect = "http://127.0.0.1:" + srv.getLocalPort();
                    String verifier = rnd(48), state = rnd(16);
                    String ch = b64u(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes("US-ASCII")));
                    Uri u = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth?client_id=" + enc(cid)
                        + "&redirect_uri=" + enc(redirect) + "&response_type=code&scope=" + enc(G_SCOPE)
                        + "&code_challenge=" + ch + "&code_challenge_method=S256&state=" + state
                        + "&access_type=offline&prompt=consent");
                    gListen(id, srv, verifier, state, redirect);
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception e) { gCloseServer(); gDone(id, false, "Could not open your browser."); }
            });
        }
        @JavascriptInterface public void token(final String id, final boolean force) {
            new Thread(() -> {
                try {
                    String refresh = gp().getString("refresh", "");
                    if (refresh.isEmpty()) throw new Exception("Please sign in again.");
                    if (!force && gAccess != null && gExp > System.currentTimeMillis()) { gDone(id, true, gAccess); return; }
                    JSONObject j = gPost(gCred() + "&grant_type=refresh_token&refresh_token=" + enc(refresh));
                    gAccess = j.getString("access_token"); gExp = System.currentTimeMillis() + (j.optLong("expires_in", 3600) - 60) * 1000;
                    gDone(id, true, gAccess);
                } catch (Exception e) {
                    String m = String.valueOf(e.getMessage());
                    if (m.contains("sign in again")) gp().edit().clear().apply();
                    gDone(id, false, m);
                }
            }).start();
        }
        @JavascriptInterface public void signOut(final String id) {
            new Thread(() -> {
                String refresh = gp().getString("refresh", "");
                gp().edit().clear().apply(); gAccess = null;
                if (!refresh.isEmpty()) try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://oauth2.googleapis.com/revoke?token=" + enc(refresh)).openConnection();
                    c.setRequestMethod("POST"); c.setConnectTimeout(10000); c.setReadTimeout(10000); c.getResponseCode();
                } catch (Exception e) { }
                gDone(id, true, "ok");
            }).start();
        }
    }

    // Tell the web app when the app goes to the background, so "lock after" works reliably.
    @Override protected void onStop() { super.onStop(); web.evaluateJavascript("window.__appHide&&__appHide()", null); }
    @Override protected void onStart() { super.onStart(); web.evaluateJavascript("window.__appShow&&__appShow()", null); if (billing != null) billing.refresh(); }
    @Override protected void onDestroy() { if (billing != null) billing.end(); super.onDestroy(); }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == PICK && chooser != null) {
            Uri[] picked = null;
            if (res == RESULT_OK) {
                boolean fromGallery = data != null && (data.getData() != null || data.getClipData() != null);
                if (fromGallery) picked = WebChromeClient.FileChooserParams.parseResult(res, data);
                else if (camUri != null) picked = new Uri[]{camUri};   // the camera app saved the photo here
            }
            chooser.onReceiveValue(picked);
            chooser = null;
            camUri = null;
        } else super.onActivityResult(req, res, data);
    }

    @Override
    public void onBackPressed() {   // phones older than Android 13
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}
