package com.deskaibuddy.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.Toast;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Desk AI Buddy: a full-screen shell around your Cloudflare Worker page.
 * It keeps the screen awake, allows the microphone, and gives the page a
 * working voice-recognition API using the phone's own speech service.
 */
public class MainActivity extends Activity {

    private static final String PREFS = "deskaibuddy";
    private static final String KEY_URL = "url";
    private static final int REQ_MIC = 7;
    private static final long RETRY_MS = 15000;

    private WebView webView;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String baseUrl;
    private boolean showingError = false;
    private String shimScript = "";
    private AlertDialog openDialog;

    private SpeechRecognizer recognizer;
    private int session = 0;

    private static final int REQ_FILE = 11;
    private ValueCallback<Uri[]> fileCallback;

    private final Runnable retryLoad = new Runnable() {
        @Override
        public void run() {
            if (showingError && baseUrl != null) {
                showingError = false;
                webView.loadUrl(baseUrl);
            }
        }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        shimScript = readAsset("speech-shim.js");

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        setContentView(webView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setupWebView();
        goFullscreen();

        if (!micGranted() && Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        }

        baseUrl = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_URL, null);
        if (baseUrl == null) {
            askForAddress(false);
        } else {
            webView.loadUrl(baseUrl);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        webView.onResume();
        goFullscreen();
    }

    @Override
    protected void onPause() {
        super.onPause();
        webView.onPause();
        destroyRecognizer();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goFullscreen();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacks(retryLoad);
        destroyRecognizer();
        if (webView != null) {
            ViewGroup parent = (ViewGroup) webView.getParent();
            if (parent != null) parent.removeView(webView);
            webView.destroy();
        }
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Inside the app, Back goes to the previous screen. On the home screen it opens the options menu.
        if (showingError) {
            showMenu();
        } else if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            showMenu();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    result = new Uri[n];
                    for (int i = 0; i < n; i++) {
                        result[i] = data.getClipData().getItemAt(i).getUri();
                    }
                } else if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
            }
            if (fileCallback != null) {
                fileCallback.onReceiveValue(result);
                fileCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // ------------------------------------------------------------------ web view

    @SuppressWarnings("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new SpeechBridge(), "DABSpeech");

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            Set<String> rules = new HashSet<>(Collections.singletonList("*"));
            WebViewCompat.addDocumentStartJavaScript(webView, shimScript, rules);
        }

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                // Backup for phones where the document-start script is not available.
                view.evaluateJavascript(shimScript, null);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (isInternal(url)) return false;
                openExternal(url);
                return true;
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (failingUrl != null && baseUrl != null && failingUrl.startsWith(baseUrl)) {
                    showOffline();
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        List<String> allowed = new ArrayList<>();
                        for (String r : request.getResources()) {
                            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r) && micGranted()) {
                                allowed.add(r);
                            }
                        }
                        if (allowed.isEmpty()) {
                            request.deny();
                        } else {
                            request.grant(allowed.toArray(new String[0]));
                        }
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                // Lets the Photos screen pick pictures from the phone.
                if (fileCallback != null) {
                    fileCallback.onReceiveValue(null);
                }
                fileCallback = callback;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(Intent.createChooser(pick, "Choose photos"), REQ_FILE);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    callback.onReceiveValue(null);
                    return false;
                }
                return true;
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                // Links that want a new tab (for example map directions) open in the phone's own app or browser.
                final WebView temp = new WebView(MainActivity.this);
                temp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        openExternal(url);
                        discard(v);
                        return true;
                    }

                    @Override
                    public void onPageStarted(WebView v, String url, Bitmap favicon) {
                        if (url != null && !url.startsWith("about:")) {
                            openExternal(url);
                            v.stopLoading();
                            discard(v);
                        }
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(temp);
                resultMsg.sendToTarget();
                return true;
            }
        });
    }

    private void discard(final WebView v) {
        main.post(new Runnable() {
            @Override
            public void run() {
                try {
                    v.destroy();
                } catch (Exception ignored) {
                }
            }
        });
    }

    private boolean isInternal(String url) {
        try {
            Uri u = Uri.parse(url);
            String scheme = u.getScheme();
            if (scheme == null || "about".equals(scheme) || "data".equals(scheme) || "blob".equals(scheme)) {
                return true;
            }
            Uri b = Uri.parse(baseUrl == null ? "" : baseUrl);
            return u.getHost() != null && u.getHost().equals(b.getHost());
        } catch (Exception e) {
            return true;
        }
    }

    private void openExternal(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException ignored) {
        }
    }

    private void showOffline() {
        if (showingError) return;
        showingError = true;
        String html = "<html><body style='margin:0;background:#05070d;color:#cbd5e1;"
                + "font-family:sans-serif;display:flex;align-items:center;justify-content:center;"
                + "height:100vh;text-align:center'><div>"
                + "<div style='font-size:28px'>Can&#39;t reach Desk AI Buddy</div>"
                + "<div style='margin-top:12px;opacity:.7'>Trying again in a few seconds.<br>"
                + "Press Back for options.</div></div></body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        main.postDelayed(retryLoad, RETRY_MS);
    }

    @SuppressWarnings("deprecation")
    private void goFullscreen() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    // ------------------------------------------------------------------ dialogs

    private void showMenu() {
        if (openDialog != null && openDialog.isShowing()) return;
        openDialog = new AlertDialog.Builder(this)
                .setTitle("Desk AI Buddy")
                .setItems(new String[]{"Reload", "Change address", "Exit app"},
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which == 0) {
                                    showingError = false;
                                    main.removeCallbacks(retryLoad);
                                    if (baseUrl != null) webView.loadUrl(baseUrl);
                                } else if (which == 1) {
                                    askForAddress(true);
                                } else {
                                    finish();
                                }
                            }
                        })
                .show();
    }

    private void askForAddress(boolean cancelable) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setSingleLine(true);
        input.setHint("your-worker.your-name.workers.dev");
        if (baseUrl != null) input.setText(baseUrl);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle("Desk AI Buddy address")
                .setMessage("Type the address of your Cloudflare Worker.")
                .setCancelable(cancelable)
                .setPositiveButton("Open", null);
        if (cancelable) b.setNegativeButton("Cancel", null);

        final AlertDialog d = b.create();
        d.setView(input, 40, 16, 40, 0);
        d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String u = normalizeUrl(input.getText().toString());
                if (u == null) {
                    Toast.makeText(MainActivity.this,
                            "That does not look like a web address", Toast.LENGTH_SHORT).show();
                    return;
                }
                baseUrl = u;
                SharedPreferences.Editor e = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
                e.putString(KEY_URL, u);
                e.apply();
                d.dismiss();
                showingError = false;
                main.removeCallbacks(retryLoad);
                webView.loadUrl(u);
            }
        });
        openDialog = d;
    }

    private String normalizeUrl(String raw) {
        String u = raw == null ? "" : raw.trim();
        if (u.isEmpty() || u.contains(" ")) return null;
        if (u.startsWith("http://")) u = "https://" + u.substring(7);
        if (!u.contains("://")) u = "https://" + u;
        Uri parsed = Uri.parse(u);
        String host = parsed.getHost();
        if (host == null || !host.contains(".")) return null;
        return u;
    }

    // ------------------------------------------------------------------ voice

    private boolean micGranted() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    /** Methods the page can call. They run on a background thread, so they hop to the main thread. */
    public class SpeechBridge {
        @JavascriptInterface
        public void start(final String lang, final boolean interim) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    startListening(lang, interim);
                }
            });
        }

        @JavascriptInterface
        public void stop() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (recognizer != null) recognizer.stopListening();
                }
            });
        }

        @JavascriptInterface
        public void abort() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    destroyRecognizer();
                }
            });
        }
    }

    private void startListening(String lang, boolean interim) {
        destroyRecognizer();
        if (!micGranted()) {
            if (Build.VERSION.SDK_INT >= 23) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            }
            emitEvent("error", "not-allowed");
            emitEvent("end", null);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            emitEvent("error", "service-not-allowed");
            emitEvent("end", null);
            return;
        }
        final int id = ++session;
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new Listener(id, interim));

        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, interim);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        recognizer.startListening(i);
    }

    private void destroyRecognizer() {
        session++;
        if (recognizer != null) {
            try {
                recognizer.cancel();
                recognizer.destroy();
            } catch (Exception ignored) {
            }
            recognizer = null;
        }
    }

    private class Listener implements RecognitionListener {
        private final int id;
        private final boolean interim;

        Listener(int id, boolean interim) {
            this.id = id;
            this.interim = interim;
        }

        private boolean live() {
            return id == session;
        }

        @Override
        public void onReadyForSpeech(Bundle params) {
            if (live()) emitEvent("start", null);
        }

        @Override
        public void onBeginningOfSpeech() {
            if (live()) emitEvent("speechstart", null);
        }

        @Override
        public void onRmsChanged(float rmsdB) {
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
        }

        @Override
        public void onEndOfSpeech() {
            if (live()) emitEvent("speechend", null);
        }

        @Override
        public void onError(int error) {
            if (!live()) return;
            emitEvent("error", mapError(error));
            emitEvent("end", null);
        }

        @Override
        public void onResults(Bundle results) {
            if (!live()) return;
            sendResult(results, true);
            emitEvent("end", null);
        }

        @Override
        public void onPartialResults(Bundle partialResults) {
            if (live() && interim) sendResult(partialResults, false);
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
        }
    }

    private String mapError(int e) {
        switch (e) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "no-speech";
            case SpeechRecognizer.ERROR_AUDIO:
                return "audio-capture";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "not-allowed";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
                return "network";
            case SpeechRecognizer.ERROR_CLIENT:
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "aborted";
            default:
                return "service-not-allowed";
        }
    }

    private void sendResult(Bundle b, boolean isFinal) {
        if (b == null) return;
        ArrayList<String> texts = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (texts == null || texts.isEmpty()) {
            if (isFinal) emitEvent("error", "no-speech");
            return;
        }
        float[] conf = b.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
        try {
            JSONObject o = new JSONObject();
            o.put("type", "result");
            o.put("final", isFinal);
            JSONArray t = new JSONArray();
            JSONArray c = new JSONArray();
            for (int k = 0; k < texts.size(); k++) {
                t.put(texts.get(k));
                double v = (conf != null && k < conf.length && conf[k] > 0) ? conf[k] : 0.9;
                c.put(v);
            }
            o.put("texts", t);
            o.put("confs", c);
            sendToPage(o);
        } catch (JSONException ignored) {
        }
    }

    private void emitEvent(String type, String error) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", type);
            if (error != null) o.put("error", error);
            sendToPage(o);
        } catch (JSONException ignored) {
        }
    }

    private void sendToPage(JSONObject o) {
        webView.evaluateJavascript(
                "window.__dabSpeechEvent&&window.__dabSpeechEvent(" + o.toString() + ")", null);
    }

    // ------------------------------------------------------------------ helpers

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (IOException e) {
            return "";
        }
    }
}
