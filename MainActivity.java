package com.boia.local;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewClientCompat;

import java.io.OutputStream;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private WebView webView;
    private ValueCallback<Uri[]> fileChooserCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.rgb(8, 19, 33));
        getWindow().setNavigationBarColor(Color.rgb(8, 19, 33));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(8, 19, 33));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setTextZoom(100);

        webView.addJavascriptInterface(new BoiaNativeBridge(), "BoiaNative");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view,
                    ValueCallback<Uri[]> filePathCallback,
                    FileChooserParams fileChooserParams) {
                if (MainActivity.this.fileChooserCallback != null) {
                    MainActivity.this.fileChooserCallback.onReceiveValue(null);
                }
                MainActivity.this.fileChooserCallback = filePathCallback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(intent, "Seleccionar imágenes"),
                            FILE_CHOOSER_REQUEST);
                } catch (Exception e) {
                    MainActivity.this.fileChooserCallback = null;
                    filePathCallback.onReceiveValue(null);
                    Toast.makeText(MainActivity.this, "No se pudo abrir la galería.", Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });

        WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        webView.setWebViewClient(new WebViewClientCompat() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String host = uri.getHost();
                if ("appassets.androidplatform.net".equals(host)) return false;
                String scheme = uri.getScheme();
                if ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme)) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (Exception ignored) { }
                    return true;
                }
                return true;
            }
        });

        setContentView(webView);
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }

    private class BoiaNativeBridge {
        private OutputStream pendingImageStream;
        private Uri pendingImageUri;
        private java.io.File pendingLegacyFile;

        @JavascriptInterface
        public synchronized void beginImageSave(String fileName, String mimeType) {
            try {
                closePendingImage();
                String safeName = (fileName == null || fileName.trim().isEmpty())
                        ? "boia-imagen.png" : fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, safeName);
                    values.put(MediaStore.Downloads.MIME_TYPE,
                            mimeType == null ? "image/png" : mimeType);
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BOIA");
                    values.put(MediaStore.Downloads.IS_PENDING, 1);
                    pendingImageUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (pendingImageUri == null) throw new IllegalStateException("No se pudo crear el archivo.");
                    pendingImageStream = getContentResolver().openOutputStream(pendingImageUri);
                } else {
                    java.io.File dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                    if (dir == null) throw new IllegalStateException("No hay carpeta de almacenamiento.");
                    pendingLegacyFile = new java.io.File(dir, safeName);
                    pendingImageStream = new java.io.FileOutputStream(pendingLegacyFile);
                }
                if (pendingImageStream == null) throw new IllegalStateException("No se pudo abrir el archivo.");
            } catch (Exception e) {
                closePendingImage();
                showSaveError(e.getMessage());
            }
        }

        @JavascriptInterface
        public synchronized void appendImageChunk(String base64Chunk) {
            try {
                if (pendingImageStream == null) throw new IllegalStateException("No hay una imagen abierta.");
                byte[] bytes = Base64.decode(base64Chunk, Base64.DEFAULT);
                pendingImageStream.write(bytes);
            } catch (Exception e) {
                closePendingImage();
                showSaveError(e.getMessage());
            }
        }

        @JavascriptInterface
        public synchronized void finishImageSave() {
            try {
                if (pendingImageStream == null) throw new IllegalStateException("No se recibió la imagen.");
                pendingImageStream.flush();
                pendingImageStream.close();
                pendingImageStream = null;
                if (pendingImageUri != null && android.os.Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.IS_PENDING, 0);
                    getContentResolver().update(pendingImageUri, values, null, null);
                }
                pendingImageUri = null;
                pendingLegacyFile = null;
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                        "Imagen guardada en Descargas/BOIA.", Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                closePendingImage();
                showSaveError(e.getMessage());
            }
        }

        private void closePendingImage() {
            try { if (pendingImageStream != null) pendingImageStream.close(); } catch (Exception ignored) { }
            pendingImageStream = null;
            if (pendingImageUri != null && android.os.Build.VERSION.SDK_INT >= 29) {
                try { getContentResolver().delete(pendingImageUri, null, null); } catch (Exception ignored) { }
            }
            pendingImageUri = null;
            if (pendingLegacyFile != null) {
                try { pendingLegacyFile.delete(); } catch (Exception ignored) { }
            }
            pendingLegacyFile = null;
        }

        private void showSaveError(String message) {
            final String detail = message == null ? "Error desconocido." : message;
            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                    "No se pudo guardar la imagen: " + detail, Toast.LENGTH_LONG).show());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST) {
            if (fileChooserCallback == null) return;
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    ArrayList<Uri> selected = new ArrayList<>();
                    for (int i = 0; i < count; i++) selected.add(data.getClipData().getItemAt(i).getUri());
                    results = selected.toArray(new Uri[0]);
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            fileChooserCallback.onReceiveValue(results);
            fileChooserCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (fileChooserCallback != null) {
            fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = null;
        }
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.clearHistory();
            webView.removeAllViews();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
