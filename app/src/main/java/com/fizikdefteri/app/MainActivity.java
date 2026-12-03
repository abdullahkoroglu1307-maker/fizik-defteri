package com.fizikdefteri.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fizik Defteri: uygulama sayfasını (assets/index.html) güvenli bir https adresinden
 * sunan WebView. Dosya seçme, PDF/yedek kaydetme, başka uygulamadan paylaşılan
 * dosyayı alma ve geri tuşu burada yönetilir. Veriler WebView'in yerel deposunda kalır.
 */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final int FILE_REQUEST = 41;
    private static final int STORAGE_REQUEST = 42;
    private static final int MAX_SHARED_BYTES = 25 * 1024 * 1024;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private boolean pageLoaded = false;
    private String pendingJs = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int bg = night ? Color.parseColor("#0F1216") : Color.WHITE;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        web = new WebView(this);
        web.setBackgroundColor(bg);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        setupSystemBars(root, bg, night);
        setupWebView();

        if (Build.VERSION.SDK_INT < 29
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORAGE_REQUEST);
        }

        web.loadUrl(START_URL);
        handleIncoming(getIntent());
    }

    /** Durum çubuğu, gezinme çubuğu ve klavye için kenar boşlukları. */
    private void setupSystemBars(FrameLayout root, int bg, boolean night) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(night ? 0 : light, light);
            }
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            getWindow().setStatusBarColor(bg);
            getWindow().setNavigationBarColor(bg);
            if (!night) {
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        }
    }

    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setSupportMultipleWindows(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setTextZoom(100);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.addJavascriptInterface(new Bridge(), "Android");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (HOST.equals(u.getHost())) {
                    return assetResponse(u.getPath());
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (HOST.equals(u.getHost())) {
                    return false;
                }
                // Dış bağlantılar (ör. Google AI Studio) telefonun tarayıcısında açılır
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (ActivityNotFoundException e) {
                    toast("Bağlantı açılamadı");
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pageLoaded = true;
                if (pendingJs != null) {
                    String js = pendingJs;
                    pendingJs = null;
                    web.evaluateJavascript(js, null);
                }
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                String[] mimes = mimeTypesFor(params.getAcceptTypes());
                if (mimes.length > 0) {
                    pick.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
                }
                try {
                    startActivityForResult(Intent.createChooser(pick, "Dosya seç"), FILE_REQUEST);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    toast("Dosya seçici bulunamadı");
                }
                return true;
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_REQUEST) {
            if (fileCallback != null) {
                fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncoming(intent);
    }

    @Override
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        // Önce açık pencereyi ya da asistan panelini kapat, sonra sayfa geçmişinde geri git
        web.evaluateJavascript("window.appBack?String(window.appBack()):'false'", value -> {
            if (value != null && value.contains("true")) {
                return;
            }
            if (web.canGoBack()) {
                web.goBack();
            } else {
                finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /* ---------- assets ---------- */

    private WebResourceResponse assetResponse(String path) {
        if (path == null || path.isEmpty() || "/".equals(path)) {
            path = "/index.html";
        }
        String p = path.startsWith("/") ? path.substring(1) : path;
        if (p.contains("..")) {
            return notFound();
        }
        try {
            InputStream in = getAssets().open(p);
            WebResourceResponse r = new WebResourceResponse(mimeOf(p), "UTF-8", in);
            Map<String, String> headers = new HashMap<>();
            headers.put("Access-Control-Allow-Origin", "*");
            headers.put("Cache-Control", "no-cache");
            r.setResponseHeaders(headers);
            return r;
        } catch (IOException e) {
            return notFound();
        }
    }

    private WebResourceResponse notFound() {
        WebResourceResponse r = new WebResourceResponse("text/plain", "UTF-8",
                new ByteArrayInputStream(new byte[0]));
        r.setStatusCodeAndReasonPhrase(404, "Not Found");
        return r;
    }

    private static String mimeOf(String p) {
        String s = p.toLowerCase();
        if (s.endsWith(".html")) return "text/html";
        if (s.endsWith(".js") || s.endsWith(".mjs")) return "text/javascript";
        if (s.endsWith(".css")) return "text/css";
        if (s.endsWith(".json")) return "application/json";
        if (s.endsWith(".svg")) return "image/svg+xml";
        if (s.endsWith(".png")) return "image/png";
        if (s.endsWith(".wasm")) return "application/wasm";
        return "application/octet-stream";
    }

    private static String[] mimeTypesFor(String[] accept) {
        List<String> out = new ArrayList<>();
        if (accept == null) return new String[0];
        for (String group : accept) {
            if (group == null) continue;
            for (String raw : group.split(",")) {
                String a = raw.trim().toLowerCase();
                if (a.isEmpty()) continue;
                switch (a) {
                    case ".pdf": add(out, "application/pdf"); break;
                    case ".xlsx": add(out, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"); break;
                    case ".xls": add(out, "application/vnd.ms-excel"); break;
                    case ".ods": add(out, "application/vnd.oasis.opendocument.spreadsheet"); break;
                    case ".csv":
                        add(out, "text/csv");
                        add(out, "text/comma-separated-values");
                        break;
                    case ".txt": add(out, "text/plain"); break;
                    case ".json":
                    case "application/json":
                        add(out, "application/json");
                        add(out, "application/octet-stream");
                        break;
                    default:
                        if (a.contains("/")) add(out, a);
                }
            }
        }
        return out.toArray(new String[0]);
    }

    private static void add(List<String> list, String v) {
        if (!list.contains(v)) list.add(v);
    }

    /* ---------- dosya paylaşımı ile gelen ---------- */

    private void handleIncoming(Intent it) {
        if (it == null) return;
        Uri uri = null;
        if (Intent.ACTION_SEND.equals(it.getAction())) {
            uri = it.getParcelableExtra(Intent.EXTRA_STREAM);
        } else if (Intent.ACTION_VIEW.equals(it.getAction())) {
            uri = it.getData();
        }
        if (uri == null) return;
        final Uri source = uri;
        new Thread(() -> {
            try {
                byte[] bytes = readAll(source);
                String name = displayName(source);
                String mime = getContentResolver().getType(source);
                String js = "window.appReceiveFile&&window.appReceiveFile("
                        + JSONObject.quote(Base64.encodeToString(bytes, Base64.NO_WRAP)) + ","
                        + JSONObject.quote(name) + ","
                        + JSONObject.quote(mime == null ? "" : mime) + ")";
                runOnUiThread(() -> {
                    if (web == null) return;
                    if (pageLoaded) {
                        web.evaluateJavascript(js, null);
                    } else {
                        pendingJs = js;
                    }
                });
            } catch (Exception e) {
                toast("Dosya alınamadı: " + e.getMessage());
            }
        }).start();
    }

    private byte[] readAll(Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("dosya açılamadı");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_SHARED_BYTES) throw new IOException("dosya çok büyük");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    private String displayName(Uri uri) {
        String name = null;
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                name = c.getString(0);
            }
        } catch (Exception ignored) {
            // ad okunamazsa aşağıdaki yedek ad kullanılır
        }
        if (name == null || name.isEmpty()) {
            name = uri.getLastPathSegment();
        }
        return name == null ? "dosya" : name;
    }

    /* ---------- dosya kaydetme ---------- */

    private String saveToDownloads(byte[] data, String name, String mime) throws IOException {
        String safe = name.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Fizik Defteri");
            ContentResolver cr = getContentResolver();
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("dosya oluşturulamadı");
            try (OutputStream o = cr.openOutputStream(uri)) {
                if (o == null) throw new IOException("dosyaya yazılamadı");
                o.write(data);
            }
            runOnUiThread(() -> {
                Toast.makeText(this, "İndirilenler / Fizik Defteri klasörüne kaydedildi", Toast.LENGTH_LONG).show();
                if ("application/pdf".equals(mime)) {
                    Intent view = new Intent(Intent.ACTION_VIEW);
                    view.setDataAndType(uri, mime);
                    view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(view);
                    } catch (ActivityNotFoundException ignored) {
                        // PDF görüntüleyici yoksa dosya klasörde kalır
                    }
                }
            });
            return uri.toString();
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Fizik Defteri");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        }
        if (dir == null) throw new IOException("kayıt klasörü yok");
        File f = new File(dir, safe);
        int i = 1;
        String base = safe.contains(".") ? safe.substring(0, safe.lastIndexOf('.')) : safe;
        String ext = safe.contains(".") ? safe.substring(safe.lastIndexOf('.')) : "";
        while (f.exists()) {
            f = new File(dir, base + " (" + (i++) + ")" + ext);
        }
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(data);
        }
        toast("Kaydedildi: " + f.getAbsolutePath());
        return f.getAbsolutePath();
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
    }

    /** Sayfanın çağırdığı köprü: window.Android.saveFile(base64, ad, tür). */
    public class Bridge {
        @JavascriptInterface
        public String saveFile(String base64, String name, String mime) {
            try {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                return saveToDownloads(data, name == null || name.isEmpty() ? "dosya" : name,
                        mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
            } catch (Exception e) {
                toast("Kaydedilemedi: " + e.getMessage());
                return "";
            }
        }

        @JavascriptInterface
        public boolean isApp() {
            return true;
        }
    }
}
