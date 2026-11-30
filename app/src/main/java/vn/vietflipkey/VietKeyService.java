package vn.vietflipkey;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Toast;

import java.util.List;

/**
 * Chạy song song với Sogou:
 *  - Sogou hiện ở màn hình ngoài  -> bàn phím VietFlip phủ đúng lên khung Sogou
 *    (app vẫn tự đẩy ô nhập lên vì Sogou thật sự đang mở bên dưới)
 *  - Sogou ẩn                     -> VietFlip ẩn theo
 *  - Bấm Xong / ✕                 -> đóng Sogou bằng phím Back, VietFlip ẩn theo
 * Chữ được điền thẳng vào ô nhập bằng ACTION_SET_TEXT (không cần root).
 */
public class VietKeyService extends AccessibilityService implements KeyboardPanel.Listener {

    private static final String TAG = "VietFlipKey";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final VietEngine engine = new VietEngine();

    private AccessibilityNodeInfo target;
    private String baseText = "";
    private boolean directOk = true;

    private int overlayDisplay = -1;
    private WindowManager wm;
    private Context wctx;
    private KeyboardPanel panel;
    private WindowManager.LayoutParams panelLp;

    /** Người dùng bấm "dùng Sogou": tạm không phủ cho tới khi Sogou đóng. */
    private boolean pausedUntilImeCloses = false;

    private final Runnable sync = this::sync;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            sync();
            if (panel != null) handler.postDelayed(this, 700);
        }
    };

    // ---------------- vòng đời ----------------

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        // Bản cũ có thể đã ẩn bàn phím hệ thống: trả về bình thường
        try { getSoftKeyboardController().setShowMode(SHOW_MODE_AUTO); } catch (Exception ignored) {}
        Log.i(TAG, "service connected");
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        hidePanel();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        handler.postDelayed(sync, 200);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null) return;
        CharSequence pkg = e.getPackageName();
        if (pkg != null && getPackageName().contentEquals(pkg)) return;
        handler.removeCallbacks(sync);
        handler.postDelayed(sync, 60);
    }

    // ---------------- đồng bộ với Sogou ----------------

    private static final class Ime {
        final int display; final Rect bounds;
        Ime(int d, Rect b) { display = d; bounds = b; }
    }

    private void sync() {
        Ime ime = findIme();
        if (ime == null) {
            pausedUntilImeCloses = false;
            hidePanel();
            return;
        }
        if (pausedUntilImeCloses || !displayAllowed(ime.display)) {
            hidePanel();
            return;
        }
        AccessibilityNodeInfo f = findInputFocus();
        if (f == null || !f.isEditable() || isOwn(f)) {
            hidePanel();
            return;
        }
        if (target == null || !f.equals(target) || panel == null) {
            startEditing(f);
        } else {
            target = f;
        }
        showPanel(ime);
    }

    /** Ô nhập mới (hoặc mở lại): lấy chữ đang có làm gốc. */
    private void startEditing(AccessibilityNodeInfo f) {
        target = f;
        CharSequence t = f.getText();
        baseText = (t == null || f.isShowingHintText()) ? "" : t.toString();
        directOk = true;
        engine.reset();
        engine.setMethod(Prefs.method(this));
        engine.setVietnamese(true);
        if (panel != null) {
            panel.setPreview("");
            panel.setStatus(null);
        }
    }

    private Ime findIme() {
        try {
            SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            for (int i = 0; i < all.size(); i++) {
                for (AccessibilityWindowInfo w : all.valueAt(i)) {
                    if (w.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                    Rect b = new Rect();
                    w.getBoundsInScreen(b);
                    if (b.height() > dp(80) && b.width() > dp(80)) return new Ime(all.keyAt(i), b);
                }
            }
        } catch (Exception ex) {
            Log.w(TAG, "findIme", ex);
        }
        return null;
    }

    private AccessibilityNodeInfo findInputFocus() {
        try {
            AccessibilityNodeInfo f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (f != null) return f;
            SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            for (int i = 0; i < all.size(); i++) {
                for (AccessibilityWindowInfo w : all.valueAt(i)) {
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root == null) continue;
                    AccessibilityNodeInfo n = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (n != null && n.isEditable()) return n;
                }
            }
        } catch (Exception ex) {
            Log.w(TAG, "findInputFocus", ex);
        }
        return null;
    }

    private boolean isOwn(AccessibilityNodeInfo n) {
        CharSequence p = n.getPackageName();
        return p != null && getPackageName().contentEquals(p);
    }

    /** Màn hình ngoài của Mix Flip gần vuông; màn hình trong thì dài. */
    private boolean displayAllowed(int displayId) {
        if (!Prefs.coverOnly(this)) return true;
        Display d = getSystemService(DisplayManager.class).getDisplay(displayId);
        if (d == null) return false;
        Point p = new Point();
        d.getRealSize(p);
        float ratio = (float) Math.min(p.x, p.y) / Math.max(p.x, p.y);
        return ratio >= 0.7f;
    }

    // ---------------- cửa sổ phủ ----------------

    private boolean ensureOverlay(int displayId) {
        if (wm != null && overlayDisplay == displayId) return true;
        removePanelView();
        Display d = getSystemService(DisplayManager.class).getDisplay(displayId);
        if (d == null) return false;
        try {
            wctx = createWindowContext(d, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
            wm = wctx.getSystemService(WindowManager.class);
            overlayDisplay = displayId;
            return true;
        } catch (Exception ex) {
            Log.e(TAG, "ensureOverlay", ex);
            wm = null;
            return false;
        }
    }

    /**
     * Khung bàn phím = khung Sogou. Khi cầm dọc, cắt theo bề ngang của cửa sổ app
     * (Sogou thật chỉ vẽ trong phần app, phần còn lại của cửa sổ Sogou là trong suốt).
     */
    private Rect panelBounds(Ime ime) {
        Rect r = new Rect(ime.bounds);
        Point s = displaySize(ime.display);
        boolean landscape = s.x > s.y;
        if (!landscape && target != null) {
            AccessibilityWindowInfo w = target.getWindow();
            if (w != null) {
                Rect app = new Rect();
                w.getBoundsInScreen(app);
                if (app.width() > dp(120) && app.width() < r.width()) {
                    r.left = Math.max(r.left, app.left);
                    r.right = Math.min(r.right, app.right);
                }
            }
        }
        return r;
    }

    private void showPanel(Ime ime) {
        if (!ensureOverlay(ime.display)) return;
        Rect r = panelBounds(ime);
        Point s = displaySize(ime.display);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                r.width(), r.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                // Không lấy focus để ô nhập của app vẫn giữ con trỏ
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = r.left;
        lp.y = r.top;
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;

        if (panel == null) {
            panel = new KeyboardPanel(wctx, this, r.width(), r.height());
            panel.setMethodLabel(engine.getMethod() == VietEngine.TELEX ? "Telex" : "VNI");
            panel.setVietnamese(engine.isVietnamese());
            panel.setPreview(engine.getText());
            if (!add(panel, lp)) { panel = null; return; }
            panelLp = lp;
            Log.i(TAG, "panel shown ime=" + ime.bounds + " -> " + r + " display=" + s.x + "x" + s.y);
            handler.removeCallbacks(poll);
            handler.postDelayed(poll, 700);
            return;
        }
        if (panelLp != null && panelLp.x == lp.x && panelLp.y == lp.y
                && panelLp.width == lp.width && panelLp.height == lp.height) return;
        lp.type = panelLp != null ? panelLp.type : lp.type;
        panelLp = lp;
        panel.resizeFor(r.width(), r.height());
        try { wm.updateViewLayout(panel, lp); } catch (Exception ignored) {}
        Log.i(TAG, "panel moved -> " + r);
    }

    private void hidePanel() {
        removePanelView();
        target = null;
    }

    private void removePanelView() {
        handler.removeCallbacks(poll);
        if (panel != null && wm != null) {
            try { wm.removeViewImmediate(panel); } catch (Exception ignored) {}
        }
        panel = null;
        panelLp = null;
    }

    private boolean add(View v, WindowManager.LayoutParams lp) {
        try {
            wm.addView(v, lp);
            return true;
        } catch (Exception ex) {
            Log.e(TAG, "addView accessibility overlay failed", ex);
        }
        if (Settings.canDrawOverlays(this)) {
            try {
                Display d = getSystemService(DisplayManager.class).getDisplay(overlayDisplay);
                Context c = createWindowContext(d, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
                lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
                WindowManager w2 = c.getSystemService(WindowManager.class);
                w2.addView(v, lp);
                wm = w2;
                return true;
            } catch (Exception ex) {
                Log.e(TAG, "addView application overlay failed", ex);
            }
        }
        toast("VietFlipKey không phủ được lên bàn phím trên màn hình này.");
        return false;
    }

    private Point displaySize(int displayId) {
        Point p = new Point(1080, 1200);
        Display d = getSystemService(DisplayManager.class).getDisplay(displayId);
        if (d != null) d.getRealSize(p);
        return p;
    }

    // ---------------- KeyboardPanel.Listener ----------------

    @Override
    public void onChar(char c) {
        engine.type(c);
        push();
    }

    @Override
    public void onBackspace() {
        if (!engine.backspace() && !baseText.isEmpty()) {
            int cut = baseText.offsetByCodePoints(baseText.length(), -1);
            baseText = baseText.substring(0, cut);
        }
        push();
    }

    /** Xong: đóng Sogou (phím Back). VietFlip tự ẩn theo. */
    @Override
    public void onDone() {
        if (!directOk) {
            String text = engine.getText();
            if (!text.isEmpty()) {
                ClipboardManager cm = getSystemService(ClipboardManager.class);
                cm.setPrimaryClip(ClipData.newPlainText("VietFlipKey", text));
                toast("Đã chép chữ. Nhấn giữ ô nhập rồi chọn Dán.");
            }
        }
        hidePanel();
        if (findIme() != null) performGlobalAction(GLOBAL_ACTION_BACK);
    }

    /** ✕: tạm dùng Sogou cho tới khi Sogou đóng. */
    @Override
    public void onClose() {
        pausedUntilImeCloses = true;
        hidePanel();
    }

    @Override
    public void onToggleMethod() {
        int m = engine.getMethod() == VietEngine.TELEX ? VietEngine.VNI : VietEngine.TELEX;
        engine.setMethod(m);
        Prefs.get(this).edit().putInt(Prefs.METHOD, m).apply();
        if (panel != null) panel.setMethodLabel(m == VietEngine.TELEX ? "Telex" : "VNI");
    }

    @Override
    public void onToggleLanguage() {
        engine.setVietnamese(!engine.isVietnamese());
        if (panel != null) panel.setVietnamese(engine.isVietnamese());
    }

    private void push() {
        String typed = engine.getText();
        if (panel != null) panel.setPreview(typed);
        if (!directOk || target == null) return;
        String full = baseText + typed;
        target.refresh();
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, full);
        if (target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            Bundle sel = new Bundle();
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, full.length());
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, full.length());
            target.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
        } else {
            directOk = false;
            if (panel != null) panel.setStatus("App này không cho điền trực tiếp. Gõ xong bấm Xong để chép rồi dán.");
        }
    }

    private void toast(String s) {
        Context c = wctx != null ? wctx : this;
        try { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); } catch (Exception ignored) {}
    }

    private int dp(float v) {
        Context c = wctx != null ? wctx : this;
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }
}
