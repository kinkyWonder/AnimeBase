package io.github.kinkywonder.animebase;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class MainActivity extends Activity {
    private static final String ORIGIN = "catalog.local";
    private static final int EXPORT_DOCUMENT = 27;
    private static final int MAX_EXPORT_CHARS = 4_000_000;
    private static final Map<String,String> CSP = headers(
        "Cache-Control", "no-store",
        "Content-Security-Policy",
        "default-src 'none'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
        + "connect-src 'self'; img-src 'self' data:; font-src data:; frame-src 'none'; object-src 'none'; "
        + "base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
        "X-Content-Type-Options", "nosniff");
    private WebView web;
    private Provider provider;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private byte[] pendingExport;

    @Override @SuppressLint({"SetJavaScriptEnabled","AddJavascriptInterface"})
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        provider = new Provider(getCacheDir());
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(16, 16, 17));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.setSafeBrowsingEnabled(true);
        web.addJavascriptInterface(new ExportBridge(), "LocalFiles");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !local(request.getUrl()) || !"/app".equals(request.getUrl().getPath());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!local(u) || !"GET".equals(request.getMethod())) return denied(403, "Denied");
                String path=u.getPath();
                try {
                    if ("/app".equals(path)) {
                        return new WebResourceResponse("text/html", "UTF-8", 200, "OK", CSP,
                            getAssets().open("index.html"));
                    }
                    if ("/catalog".equals(path) || "/details".equals(path) || "/genres".equals(path)) {
                        return payload("application/json", 200, "OK", provider.data(u));
                    }
                    if ("/poster".equals(path)) {
                        Provider.Picture picture = provider.picture(u.getQueryParameter("src"));
                        if (picture==null) return denied(404, "Not Found");
                        return payload(picture.mime, 200, "OK", picture.bytes);
                    }
                } catch (IOException | RuntimeException e) {
                    return payload("application/json", 502, "Provider Unavailable",
                        "{\"error\":\"catalog_unavailable\"}".getBytes(StandardCharsets.UTF_8));
                }
                return denied(404, "Not Found");
            }
        });
        setContentView(web);
        web.loadUrl("https://"+ORIGIN+"/app");
    }

    private static Map<String,String> headers(String... entries) {
        Map<String,String> map = new LinkedHashMap<>();
        for (int i=0;i<entries.length;i+=2) map.put(entries[i],entries[i+1]);
        return map;
    }

    private static boolean local(Uri u) {
        return "https".equals(u.getScheme()) && ORIGIN.equals(u.getHost()) &&
            u.getPort()==-1 && u.getUserInfo()==null;
    }
    private static WebResourceResponse denied(int status, String reason) {
        return payload("text/plain", status, reason, new byte[0]);
    }
    private static WebResourceResponse payload(String mime, int status, String reason, byte[] bytes) {
        return new WebResourceResponse(mime, mime.startsWith("image/")?null:"UTF-8",
            status, reason, headers("Cache-Control", "no-store", "X-Content-Type-Options", "nosniff"),
            new ByteArrayInputStream(bytes));
    }

    public final class ExportBridge {
        @JavascriptInterface
        public void save(String body, String format) {
            if (body==null || body.isEmpty() || body.length()>MAX_EXPORT_CHARS ||
                !("csv".equals(format)||"jsonl".equals(format))) return;
            final byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            runOnUiThread(() -> {
                if (pendingExport!=null || isFinishing()) return;
                pendingExport=bytes;
                Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("csv".equals(format)?"text/csv":"application/x-ndjson");
                intent.putExtra(Intent.EXTRA_TITLE,"anime-library."+format);
                try { startActivityForResult(intent, EXPORT_DOCUMENT); }
                catch (RuntimeException e) { pendingExport=null; message("Не удалось открыть сохранение файла"); }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode!=EXPORT_DOCUMENT) return;
        byte[] bytes=pendingExport;
        pendingExport=null;
        if (resultCode!=RESULT_OK || data==null || data.getData()==null || bytes==null) return;
        Uri uri=data.getData();
        io.execute(() -> {
            try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                if (out==null) throw new IOException("No output");
                out.write(bytes);
            } catch (IOException | RuntimeException e) {
                message("Не удалось сохранить файл");
                return;
            }
            message("Файл сохранён");
        });
    }

    private void message(String text) {
        runOnUiThread(() -> Toast.makeText(this,text,Toast.LENGTH_SHORT).show());
    }

    @Override @SuppressWarnings("deprecation") public void onBackPressed() {
        if (web!=null) {
            web.evaluateJavascript("window.appBack ? window.appBack() : false",
                value -> { if (!"true".equals(value)) finish(); });
        } else finish();
    }

    @Override protected void onDestroy() {
        if (web!=null) {
            web.removeJavascriptInterface("LocalFiles");
            web.destroy();
            web=null;
        }
        io.shutdown();
        super.onDestroy();
    }
}
