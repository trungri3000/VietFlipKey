package vn.vietflipkey;

import android.content.ClipDescription;
import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.inputmethod.EditorInfoCompat;
import androidx.core.view.inputmethod.InputConnectionCompat;
import androidx.core.view.inputmethod.InputContentInfoCompat;

import java.io.File;

/**
 * Bàn phím hệ thống (IME) của VietFlip.
 *
 * Đây là cách chuẩn, nằm trong sandbox: chỉ thấy ô đang gõ, không đọc màn hình, không chạm
 * app khác. Vì vậy **app ngân hàng không chặn**. Dùng lại giao diện {@link KeyboardPanel} và
 * bộ gõ {@link ImeComposer} (qua InputConnection). Hệ thống tự quyết định hiện ở màn hình nào —
 * mục đích bản này là thử xem màn ngoài Mix Flip có cho bàn phím bên thứ ba hiện hay không.
 */
public class VietImeService extends InputMethodService implements KeyboardPanel.Listener {

    private static final String TAG = "VietFlipKey";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ImeComposer composer = new ImeComposer();
    private KeyboardPanel panel;
    private EditorInfo editor;
    private boolean vietnamese = true;

    private final ImeComposer.Ic ic = new ImeComposer.Ic() {
        @Override public void setComposing(String text) {
            InputConnection c = getCurrentInputConnection();
            if (c != null) c.setComposingText(text, 1);
        }
        @Override public void finishComposing() {
            InputConnection c = getCurrentInputConnection();
            if (c != null) c.finishComposingText();
        }
        @Override public void commit(String text) {
            InputConnection c = getCurrentInputConnection();
            if (c != null) c.commitText(text, 1);
        }
        @Override public CharSequence textBefore(int n) {
            InputConnection c = getCurrentInputConnection();
            CharSequence s = c == null ? null : c.getTextBeforeCursor(n, 0);
            return s == null ? "" : s;
        }
        @Override public void deleteBefore(int units) {
            InputConnection c = getCurrentInputConnection();
            if (c != null) c.deleteSurroundingText(units, 0);
        }
    };

    // ---------------- vòng đời ----------------

    @Override
    public View onCreateInputView() {
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = keyboardHeight();
        panel = new KeyboardPanel(this, this, w, h);
        panel.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
        panel.setMethodLabel(Prefs.method(this) == VietEngine.VNI ? "VNI" : "Telex");
        panel.setVietnamese(vietnamese);
        applySettings();
        return panel;
    }

    private int keyboardHeight() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int h = (int) (dm.heightPixels * 0.45f);
        return Math.max(dp(200), Math.min(h, dp(340)));
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;   // không che hết màn hình khi nằm ngang
    }

    @Override
    public void onStartInput(EditorInfo info, boolean restarting) {
        super.onStartInput(info, restarting);
        editor = info;
        composer.forget();
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        editor = info;
        composer.forget();
        applySettings();
        if (panel != null) {
            panel.resetLayout();
            panel.reloadSettings();
            panel.setMethodLabel(Prefs.method(this) == VietEngine.VNI ? "VNI" : "Telex");
            panel.setVietnamese(vietnamese);
        }
        updateShift();
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd,
                                  int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd);
        // Con trỏ nhảy chỗ không phải do mình đang gõ: quên từ đang gõ để khỏi lẫn
        if (composer.hasComposing() && candidatesStart < 0) composer.forget();
        updateShift();
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();
        composer.forget();
        finishVoice();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        setInputView(onCreateInputView());   // dựng lại cho vừa màn hình mới (gập/mở, xoay)
    }

    private void applySettings() {
        composer.method = Prefs.method(this);
        composer.autoRestore = Prefs.autoRestore(this);
        composer.doubleSpace = Prefs.doubleSpace(this);
        composer.vietnamese = vietnamese;
        VietEngine.modernTone = Prefs.modernTone(this);
    }

    private void updateShift() {
        if (panel == null) return;
        if (!Prefs.autoCap(this) || composer.hasComposing()) { panel.setAutoShift(false); return; }
        InputConnection c = getCurrentInputConnection();
        int caps = (c != null && editor != null) ? c.getCursorCapsMode(editor.inputType) : 0;
        panel.setAutoShift(caps != 0);
    }

    // ---------------- KeyboardPanel.Listener ----------------

    @Override
    public void onChar(char c) {
        composer.onChar(ic, c, SystemClock.uptimeMillis());
        handler.post(this::updateShift);
    }

    @Override
    public void onText(String s) {
        composer.onText(ic, s, false);
    }

    @Override
    public void onBackspace() {
        composer.onBackspace(ic);
        handler.post(this::updateShift);
    }

    @Override
    public void onDone() {
        requestHideSelf(0);
    }

    @Override
    public void onClose() {
        requestHideSelf(0);
    }

    @Override
    public void onToggleMethod() {
        int m = Prefs.method(this) == VietEngine.TELEX ? VietEngine.VNI : VietEngine.TELEX;
        Prefs.get(this).edit().putInt(Prefs.METHOD, m).apply();
        composer.method = m;
        composer.forget();
        if (panel != null) panel.setMethodLabel(m == VietEngine.TELEX ? "Telex" : "VNI");
    }

    @Override
    public void onToggleLanguage() {
        vietnamese = !vietnamese;
        composer.vietnamese = vietnamese;
        composer.forget();
        if (panel != null) panel.setVietnamese(vietnamese);
    }

    @Override
    public void onPaste() {
        InputConnection c = getCurrentInputConnection();
        if (c != null) c.performContextMenuAction(android.R.id.paste);
    }

    @Override
    public void onOpenSettings() {
        try {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ex) { Log.e(TAG, "settings", ex); }
    }

    /** "Bàn phím Sogou": mở bảng chọn bàn phím để đổi tạm. */
    @Override
    public void onUseSogou() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showInputMethodPicker();
    }

    /** Bản IME không bị ngân hàng chặn nên không cần tắt. */
    @Override
    public void onDisableForBanking() {
        toast("Đây là bàn phím hệ thống, app ngân hàng không chặn — không cần tắt.");
    }

    @Override
    public void onSettingsChanged() {
        applySettings();
        updateShift();
    }

    // ---------------- GIF: gửi ảnh đúng cách của IME (commitContent) ----------------

    @Override
    public void onGif(String asset, boolean share) {
        try {
            File dir = new File(getCacheDir(), "gifs");
            dir.mkdirs();
            File f = new File(dir, asset.substring(asset.lastIndexOf('/') + 1));
            if (!f.exists()) {
                try (java.io.InputStream in = getAssets().open(asset);
                     java.io.OutputStream out = new java.io.FileOutputStream(f)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
            }
            commitGif(f, share);
        } catch (Exception ex) {
            Log.e(TAG, "gif", ex);
            toast("Không mở được GIF.");
        }
    }

    @Override
    public void onGifUrl(Giphy.Gif gif, boolean share) {
        new Thread(() -> {
            try {
                File f = Giphy.download(gif.sendUrl, new File(getCacheDir(), "gifs"), "giphy_" + gif.id + ".gif");
                handler.post(() -> commitGif(f, share));
            } catch (Exception ex) {
                Log.e(TAG, "giphy", ex);
                handler.post(() -> toast("Không tải được GIF."));
            }
        }).start();
    }

    private void commitGif(File f, boolean forceShare) {
        Uri uri;
        try {
            uri = FileProvider.getUriForFile(this, getPackageName() + ".files", f);
        } catch (Exception ex) { Log.e(TAG, "gif uri", ex); toast("Không mở được GIF."); return; }

        if (!forceShare && editor != null) {
            String[] accepted = EditorInfoCompat.getContentMimeTypes(editor);
            boolean supported = false;
            for (String m : accepted) {
                if (ClipDescription.compareMimeTypes(m, "image/gif") || ClipDescription.compareMimeTypes(m, "image/*")) {
                    supported = true;
                    break;
                }
            }
            InputConnection c = getCurrentInputConnection();
            if (supported && c != null) {
                InputContentInfoCompat content = new InputContentInfoCompat(
                        uri, new ClipDescription("GIF", new String[]{"image/gif"}), null);
                int flag = InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION;
                try {
                    if (InputConnectionCompat.commitContent(c, editor, content, flag, null)) return;
                } catch (Exception ex) { Log.w(TAG, "commitContent", ex); }
            }
        }
        shareGif(uri);
    }

    private void shareGif(Uri uri) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND).setType("image/gif")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(Intent.createChooser(send, "Gửi GIF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ex) { toast("App này không nhận GIF."); }
    }

    // ---------------- giọng nói ----------------

    private android.speech.SpeechRecognizer recognizer;

    @Override
    public void onVoiceStart() {
        if (panel == null) return;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast("Mở app VietFlipKey để cấp quyền micro.");
            onOpenSettings();
            return;
        }
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("Máy chưa có dịch vụ nhận dạng giọng nói.");
            return;
        }
        finishVoice();
        recognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new android.speech.RecognitionListener() {
            public void onReadyForSpeech(Bundle b) { if (panel != null) panel.setVoiceText("Đang nghe... hãy nói tiếng Việt", true); }
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float v) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() { if (panel != null) panel.setVoiceText("Đang xử lý...", false); }
            public void onError(int e) { toast(e == android.speech.SpeechRecognizer.ERROR_NO_MATCH ? "Không nghe rõ, thử lại nhé." : "Lỗi giọng nói (" + e + ")."); finishVoice(); }
            public void onResults(Bundle b) {
                java.util.ArrayList<String> r = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && !r.get(0).trim().isEmpty()) composer.onText(ic, r.get(0).trim(), true);
                finishVoice();
            }
            public void onPartialResults(Bundle b) {
                java.util.ArrayList<String> r = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && panel != null) panel.setVoiceText(r.get(0), true);
            }
            public void onEvent(int t, Bundle b) {}
        });
        Intent i = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        panel.showVoice();
        recognizer.startListening(i);
    }

    @Override
    public void onVoiceStop() {
        if (recognizer != null) recognizer.stopListening();
        handler.postDelayed(this::finishVoice, 3000);
    }

    private void finishVoice() {
        if (recognizer != null) {
            try { recognizer.cancel(); recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
        if (panel != null) panel.hideVoice();
    }

    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); } catch (Exception ignored) {}
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
