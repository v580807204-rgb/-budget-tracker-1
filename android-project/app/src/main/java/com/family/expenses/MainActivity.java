package com.family.expenses;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {

    private static final int FILE_CHOOSER_REQUEST_CODE = 51;
    private static final int CAMERA_PERMISSION_REQUEST = 52;

    // Holds the WebView's pending file-chooser callback between onShowFileChooser()
    // and onActivityResult() — the WebView is blocked on this until we call it.
    private ValueCallback<Uri[]> pendingFileCallback;
    // Holds the URI we asked the camera app to write the photo to (ACTION_IMAGE_CAPTURE
    // doesn't reliably return the URI in the result Intent, so we remember it ourselves).
    private Uri pendingCaptureUri;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WebView webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);

        // Keep navigation inside the WebView (don't hand off to an external browser).
        webView.setWebViewClient(new WebViewClient());

        // Required for <input type="file"> (including the receipt-scan camera button) to do
        // anything at all — without a WebChromeClient, tapping a file input silently does
        // nothing, which was the root cause of the earlier "camera button doesn't work" issue.
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback,
                                              FileChooserParams fileChooserParams) {
                // If a previous chooser is somehow still pending, cancel it first.
                if (pendingFileCallback != null) {
                    pendingFileCallback.onReceiveValue(null);
                }
                pendingFileCallback = filePathCallback;
                pendingCaptureUri = null;

                Intent galleryIntent = new Intent(Intent.ACTION_GET_CONTENT);
                galleryIntent.addCategory(Intent.CATEGORY_OPENABLE);
                galleryIntent.setType("image/*");

                Intent chooserIntent = new Intent(Intent.ACTION_CHOOSER);
                chooserIntent.putExtra(Intent.EXTRA_INTENT, galleryIntent);
                chooserIntent.putExtra(Intent.EXTRA_TITLE, "בחירת תמונת קבלה");

                // Only offer the camera as an option if we actually have permission for it;
                // otherwise just fall back to the gallery picker (never leave the user stuck).
                if (hasCameraPermission()) {
                    Uri captureUri = createCaptureUri();
                    if (captureUri != null) {
                        pendingCaptureUri = captureUri;
                        Intent cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                        cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, captureUri);
                        chooserIntent.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{cameraIntent});
                    }
                } else {
                    requestPermissions(new String[]{android.Manifest.permission.CAMERA}, CAMERA_PERMISSION_REQUEST);
                }

                startActivityForResult(chooserIntent, FILE_CHOOSER_REQUEST_CODE);
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    private boolean hasCameraPermission() {
        return checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    /** Creates a fresh content:// URI in MediaStore for the camera app to write the photo into.
     *  Using MediaStore this way avoids needing a FileProvider/manifest <provider> entry. */
    private Uri createCaptureUri() {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "receipt_" + System.currentTimeMillis() + ".jpg");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        return getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != FILE_CHOOSER_REQUEST_CODE || pendingFileCallback == null) return;

        Uri[] results = null;
        if (resultCode == Activity.RESULT_OK) {
            if (data != null && data.getData() != null) {
                // A gallery pick returns the file in the result Intent itself.
                results = new Uri[]{data.getData()};
            } else if (pendingCaptureUri != null) {
                // A camera capture writes to the URI we supplied up front instead.
                results = new Uri[]{pendingCaptureUri};
            }
        }
        pendingFileCallback.onReceiveValue(results);
        pendingFileCallback = null;
        pendingCaptureUri = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // Nothing to do here beyond letting the OS record the answer — the *next* tap on the
        // camera/receipt button will simply re-check hasCameraPermission() and behave accordingly.
    }
}
