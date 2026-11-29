package com.pmdgaming.obamify;

import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String TAG = "Obamify";
    private static final int IMAGE_PICKER_REQUEST = 4817;
    private static final String ASSET_HOST = "appassets.androidplatform.net";

    private WebView webView;
    private ValueCallback<Uri[]> pendingFileCallback;
    private WebViewAssetLoader assetLoader;

    private final Object transferLock = new Object();
    private File transferFile;
    private FileOutputStream transferStream;
    private String transferName = "obamify.gif";
    private String transferTitle = "obamification";
    private String transferText = "made with obamify";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );

        assetLoader = new WebViewAssetLoader.Builder()
                .setDomain(ASSET_HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(64, 64, 64));
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setTextZoom(100);
        settings.setDefaultTextEncodingName("UTF-8");
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }

        webView.addJavascriptInterface(new NativeBridge(), "AndroidObamify");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (ASSET_HOST.equalsIgnoreCase(uri.getHost())) {
                    return false;
                }
                String scheme = uri.getScheme() == null ? "" :
                        uri.getScheme().toLowerCase(Locale.ROOT);
                if ("https".equals(scheme) || "http".equals(scheme)) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this,
                                "Bağlantı açılamadı.", Toast.LENGTH_SHORT).show();
                    }
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                installAndroidFileAndShareSupport();
            }

            @Override
            public void onReceivedError(
                    WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) {
                    Log.e(TAG, "WebView page error: " + error.getDescription());
                    Toast.makeText(MainActivity.this,
                            "Obamify açılamadı. Uygulamayı yeniden başlat.",
                            Toast.LENGTH_LONG).show();
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> filePathCallback,
                    FileChooserParams fileChooserParams) {
                if (pendingFileCallback != null) {
                    pendingFileCallback.onReceiveValue(null);
                }
                pendingFileCallback = filePathCallback;

                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES,
                        new String[]{"image/png", "image/jpeg", "image/webp"});
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,
                        fileChooserParams.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);

                try {
                    startActivityForResult(intent, IMAGE_PICKER_REQUEST);
                    return true;
                } catch (Exception e) {
                    pendingFileCallback = null;
                    filePathCallback.onReceiveValue(null);
                    Toast.makeText(MainActivity.this,
                            "Görsel seçici açılamadı.", Toast.LENGTH_SHORT).show();
                    return false;
                }
            }

            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage message) {
                if (message.messageLevel() ==
                        android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                    Log.e(TAG, message.message() + " (" +
                            message.sourceId() + ":" + message.lineNumber() + ")");
                }
                return true;
            }
        });

        setContentView(webView);
        applyImmersiveMode();
        webView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);
        webView.loadUrl("https://" + ASSET_HOST + "/assets/www/index.html#dev");
    }

    private void applyImmersiveMode() {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        if (webView != null) webView.setSystemUiVisibility(flags);
    }

    private void installAndroidFileAndShareSupport() {
        String js = "(function(){"
                + "if(!window.AndroidObamify){return;}"
                + "async function transfer(file,share){"
                + " if(!file){throw new Error('GIF dosyası bulunamadı');}"
                + " const bytes=new Uint8Array(await file.arrayBuffer());"
                + " AndroidObamify.beginGifTransfer(file.name||'obamify.gif','obamification','made with obamify');"
                + " try{"
                + "  const chunkSize=24576;"
                + "  for(let offset=0;offset<bytes.length;offset+=chunkSize){"
                + "   const part=bytes.subarray(offset,Math.min(offset+chunkSize,bytes.length));"
                + "   let binary='';"
                + "   for(let i=0;i<part.length;i++){binary+=String.fromCharCode(part[i]);}"
                + "   AndroidObamify.writeGifChunk(btoa(binary));"
                + "  }"
                + "  if(share){AndroidObamify.finishGifShare();}"
                + "  else{AndroidObamify.finishGifDownload();}"
                + " }catch(error){AndroidObamify.cancelGifTransfer();throw error;}"
                + "}"
                + "try{"
                + " Object.defineProperty(navigator,'canShare',{configurable:true,value:function(data){"
                + "  return !!(data&&data.files&&data.files.length&&window.AndroidObamify);"
                + " }});"
                + " Object.defineProperty(navigator,'share',{configurable:true,value:async function(data){"
                + "  if(!data||!data.files||!data.files.length){throw new Error('Paylaşılacak dosya bulunamadı');}"
                + "  return transfer(data.files[0],true);"
                + " }});"
                + "}catch(e){console.error('Native share setup failed',e);}"
                + "document.addEventListener('click',function(event){"
                + " const target=event.target&&event.target.nodeType===1?event.target:event.target&&event.target.parentElement;"
                + " const link=target&&target.closest?target.closest('a[download]'):null;"
                + " if(!link||!link.href||!link.href.startsWith('blob:')){return;}"
                + " event.preventDefault();event.stopImmediatePropagation();"
                + " fetch(link.href).then(r=>r.blob()).then(blob=>transfer("
                + "  new File([blob],link.download||'obamify.gif',{type:'image/gif'}),false))"
                + " .catch(error=>{console.error(error);alert('GIF kaydedilemedi: '+error.message);});"
                + "},true);"
                + "})();";
        webView.evaluateJavascript(js, value ->
                Log.d(TAG, "Android file/share bridge initialized"));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == IMAGE_PICKER_REQUEST && pendingFileCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            if (results == null && resultCode == RESULT_OK &&
                    data != null && data.getData() != null) {
                results = new Uri[]{data.getData()};
            }
            pendingFileCallback.onReceiveValue(results);
            pendingFileCallback = null;
        }
    }

    private String sanitizeFileName(String value) {
        String name = value == null ? "obamify.gif" : value.trim();
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        if (name.isEmpty()) name = "obamify.gif";
        if (!name.toLowerCase(Locale.ROOT).endsWith(".gif")) name += ".gif";
        return name;
    }

    private Uri publishToDownloads(File source, String fileName) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, "image/gif");
            values.put(MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/Obamify");
            values.put(MediaStore.Downloads.IS_PENDING, 1);

            Uri uri = getContentResolver().insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("Downloads kaydı oluşturulamadı");

            boolean complete = false;
            try (InputStream input = new FileInputStream(source);
                 OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) throw new IOException("Dosya yazma akışı açılamadı");
                byte[] buffer = new byte[32 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }
                output.flush();
                ContentValues done = new ContentValues();
                done.put(MediaStore.Downloads.IS_PENDING, 0);
                getContentResolver().update(uri, done, null, null);
                complete = true;
                return uri;
            } finally {
                if (!complete) getContentResolver().delete(uri, null, null);
            }
        }

        File external = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (external == null) throw new IOException("İndirme klasörü kullanılamıyor");
        File folder = new File(external, "Obamify");
        if (!folder.exists() && !folder.mkdirs()) {
            throw new IOException("İndirme klasörü oluşturulamadı");
        }
        File destination = new File(folder, fileName);
        try (InputStream input = new FileInputStream(source);
             OutputStream output = new FileOutputStream(destination)) {
            byte[] buffer = new byte[32 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
        }
        return FileProvider.getUriForFile(
                this, getPackageName() + ".fileprovider", destination);
    }

    private void finishTransfer(boolean share) {
        final File completedFile;
        final String fileName;
        final String title;
        final String text;

        synchronized (transferLock) {
            if (transferStream == null || transferFile == null) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Kaydedilecek GIF bulunamadı.", Toast.LENGTH_SHORT).show());
                return;
            }
            try {
                transferStream.flush();
                transferStream.close();
            } catch (IOException e) {
                Log.e(TAG, "GIF temp file close failed", e);
            }
            transferStream = null;
            completedFile = transferFile;
            transferFile = null;
            fileName = transferName;
            title = transferTitle;
            text = transferText;
        }

        try {
            Uri uri = publishToDownloads(completedFile, fileName);
            completedFile.delete();
            runOnUiThread(() -> {
                Toast.makeText(this,
                        "GIF Downloads/Obamify klasörüne kaydedildi.",
                        Toast.LENGTH_LONG).show();
                if (share) launchShareChooser(uri, title, text);
            });
        } catch (Exception e) {
            completedFile.delete();
            Log.e(TAG, "GIF save failed", e);
            runOnUiThread(() -> Toast.makeText(this,
                    "GIF kaydedilemedi: " + e.getMessage(),
                    Toast.LENGTH_LONG).show());
        }
    }

    private void launchShareChooser(Uri uri, String title, String text) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/gif");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, title);
            send.putExtra(Intent.EXTRA_TEXT, text);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newUri(getContentResolver(), "Obamify GIF", uri));
            startActivity(Intent.createChooser(send, "GIF'i paylaş"));
        } catch (Exception e) {
            Toast.makeText(this,
                    "Paylaşım menüsü açılamadı.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) webView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
            applyImmersiveMode();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersiveMode();
    }

    @Override
    protected void onDestroy() {
        if (pendingFileCallback != null) {
            pendingFileCallback.onReceiveValue(null);
            pendingFileCallback = null;
        }
        synchronized (transferLock) {
            cancelTransferLocked();
        }
        if (webView != null) {
            webView.removeJavascriptInterface("AndroidObamify");
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private void cancelTransferLocked() {
        try {
            if (transferStream != null) transferStream.close();
        } catch (IOException ignored) {
        }
        transferStream = null;
        if (transferFile != null) transferFile.delete();
        transferFile = null;
    }

    private final class NativeBridge {
        @JavascriptInterface
        public void beginGifTransfer(String name, String title, String text) {
            synchronized (transferLock) {
                cancelTransferLocked();
                try {
                    File folder = new File(getCacheDir(), "gif-transfer");
                    if (!folder.exists() && !folder.mkdirs()) {
                        throw new IOException("Geçici klasör oluşturulamadı");
                    }
                    transferFile = File.createTempFile("obamify-", ".gif", folder);
                    transferStream = new FileOutputStream(transferFile);
                    transferName = sanitizeFileName(name);
                    transferTitle = title == null ? "obamification" : title;
                    transferText = text == null ? "made with obamify" : text;
                } catch (IOException e) {
                    cancelTransferLocked();
                    throw new RuntimeException(e);
                }
            }
        }

        @JavascriptInterface
        public void writeGifChunk(String base64Chunk) {
            synchronized (transferLock) {
                if (transferStream == null) {
                    throw new IllegalStateException("GIF aktarımı başlatılmadı");
                }
                try {
                    transferStream.write(Base64.decode(base64Chunk, Base64.DEFAULT));
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        }

        @JavascriptInterface
        public void finishGifShare() {
            finishTransfer(true);
        }

        @JavascriptInterface
        public void finishGifDownload() {
            finishTransfer(false);
        }

        @JavascriptInterface
        public void cancelGifTransfer() {
            synchronized (transferLock) {
                cancelTransferLocked();
            }
        }
    }
}
