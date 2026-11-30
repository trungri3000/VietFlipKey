package vn.vietflipkey;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * Dịch vụ trợ năng:
 *  - phát hiện ô nhập chữ đang được chọn ở màn hình ngoài
 *  - hiện nút nổi "Vi"; bấm vào thì mở bàn phím tiếng Việt tự vẽ
 *  - điền chữ thẳng vào ô nhập bằng ACTION_SET_TEXT (không cần root)
 */
public class VietKeyService extends AccessibilityService implements KeyboardPanel.Listener {

    private static final String TAG = "VietFlipKey";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final VietEngine engine = new VietEngine();

    private AccessibilityNodeInfo target;
    private int overlayDisplay = -1;
    private WindowManager wm;
    private Context wctx;

    private TextView bubble;
    private WindowManager.LayoutParams bubbleLp;
    private int bubbleX = -1, bubbleY = -1;

    private KeyboardPanel panel;
    private WindowManager.LayoutParams panelLp;
    private String baseText = "";
    private boolean directOk = true;
    private boolean sysImeHidden = false;
    private AccessibilityNodeInfo lastForcedFor;
    private AccessibilityNodeInfo dismissedFor;

    private final Runnable check = this::checkFocus;
    private final Runnable relayout = this::relayoutPanel;

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        handler.postDelayed(relayout, 200);
    }

    // ---------------- vòng đời ----------------

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        Log.i(TAG, "service connected");
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        removeAll();
        restoreSysIme();
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null) return;
        CharSequence pkg = e.getPackageName();
        if (pkg != null && getPackageName().contentEquals(pkg)) return;

        if (panel != null) {
            // Người dùng chạm sang ô nhập khác thì đóng bàn phím để làm lại từ đầu
            if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
                AccessibilityNodeInfo src = e.getSource();
                if (src != null && src.isEditable() && target != null && !src.equals(target)) {
                    onDone();
                    return;
                }
            }
            if (e.getEventType() == AccessibilityEvent.TYPE_WINDOWS_CHANGED
                    || e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                handler.removeCallbacks(relayout);
                handler.postDelayed(relayout, 150);
            }
            return;
        }
        if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            AccessibilityNodeInfo src = e.getSource();
            if (src != null && src.isEditable()) dismissedFor = null; // chạm lại ô nhập thì mở lại bàn phím
        }
        handler.removeCallbacks(check);
        handler.postDelayed(check, 120);
    }

    // ---------------- tìm ô nhập ----------------

    private void checkFocus() {
        if (panel != null) return;
        AccessibilityNodeInfo f = findInputFocus();
        if (f == null || !f.isEditable() || isOwn(f)) {
            hideBubble();
            restoreSysIme();
            return;
        }
        int display = displayOf(f);
        Log.i(TAG, "focus in " + f.getPackageName() + " display=" + display + " allowed=" + displayAllowed(display));
        if (!displayAllowed(display)) {
            hideBubble();
            restoreSysIme();
            return;
        }
        target = f;
        maybeForceIme(f);
        if (!ensureOverlay(display)) {
            Log.e(TAG, "ensureOverlay failed for display " + display);
            restoreSysIme();
            return;
        }
        if (Prefs.autoOpen(this) && !f.equals(dismissedFor)) openPanel();
        else showBubble();
    }

    private AccessibilityNodeInfo findInputFocus() {
        AccessibilityNodeInfo f = null;
        try {
            f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        } catch (Exception ignored) {}
        if (f != null) return f;
        // Dự phòng: duyệt cửa sổ trên mọi màn hình
        try {
            android.util.SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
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

    private int displayOf(AccessibilityNodeInfo n) {
        AccessibilityWindowInfo w = n.getWindow();
        return w != null ? w.getDisplayId() : Display.DEFAULT_DISPLAY;
    }

    /** Màn hình ngoài của Mix Flip gần vuông (1208x1392), màn hình trong thì dài. */
    private boolean displayAllowed(int displayId) {
        if (!Prefs.coverOnly(this)) return true;
        Display d = getSystemService(DisplayManager.class).getDisplay(displayId);
        if (d == null) return false;
        Point p = new Point();
        d.getRealSize(p);
        float ratio = (float) Math.min(p.x, p.y) / Math.max(p.x, p.y);
        return ratio >= 0.7f;
    }

    // ---------------- cửa sổ nổi ----------------

    private boolean ensureOverlay(int displayId) {
        if (wm != null && overlayDisplay == displayId) return true;
        removeAll();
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

    @SuppressLint("ClickableViewAccessibility")
    private void showBubble() {
        if (wm == null) return;
        if (bubble == null) {
            bubble = new TextView(wctx);
            bubble.setText("Vi");
            bubble.setTextColor(Color.WHITE);
            bubble.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            bubble.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(Color.parseColor("#E61A73E8"));
            bubble.setBackground(bg);
            bubble.setElevation(dp(6));

            int size = dp(48);
            bubbleLp = baseParams(size, size);
            bubbleLp.gravity = Gravity.TOP | Gravity.START;
            Point s = displaySize();
            bubbleLp.x = bubbleX >= 0 ? bubbleX : s.x - size - dp(8);
            bubbleLp.y = bubbleY >= 0 ? bubbleY : s.y / 2;

            final float[] down = new float[4];
            final boolean[] moved = new boolean[1];
            bubble.setOnTouchListener((v, ev) -> {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        down[0] = ev.getRawX(); down[1] = ev.getRawY();
                        down[2] = bubbleLp.x; down[3] = bubbleLp.y;
                        moved[0] = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = ev.getRawX() - down[0], dy = ev.getRawY() - down[1];
                        if (Math.abs(dx) + Math.abs(dy) > dp(6)) moved[0] = true;
                        if (moved[0]) {
                            bubbleLp.x = (int) (down[2] + dx);
                            bubbleLp.y = (int) (down[3] + dy);
                            bubbleX = bubbleLp.x; bubbleY = bubbleLp.y;
                            safeUpdate(bubble, bubbleLp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved[0]) openPanel();
                        return true;
                }
                return false;
            });
        }
        if (bubble.getParent() == null) {
            if (safeAdd(bubble, bubbleLp)) { if (Prefs.hideSysIme(this)) hideSysIme(); }
            else restoreSysIme();
        }
    }

    private void hideBubble() {
        if (bubble != null && bubble.getParent() != null) safeRemove(bubble);
    }

    private void openPanel() {
        if (target == null || wm == null) return;
        target.refresh();
        CharSequence t = target.getText();
        baseText = (t == null || target.isShowingHintText()) ? "" : t.toString();
        directOk = true;
        engine.reset();
        engine.setMethod(Prefs.method(this));
        engine.setVietnamese(true);

        hideBubble();
        if (Prefs.pushUp(this)) {
            // Để Sogou hiện bên dưới: app sẽ tự đẩy ô nhập lên, bàn phím VietFlip phủ đúng lên Sogou
            restoreSysIme();
            if (findImeBounds() == null) {
                target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        } else {
            hideSysIme();
        }

        WindowManager.LayoutParams lp = panelParams();
        panel = new KeyboardPanel(wctx, this, lp.width, lp.height);
        panel.setMethodLabel(engine.getMethod() == VietEngine.TELEX ? "Telex" : "VNI");
        panel.setVietnamese(true);
        panelLp = lp;
        if (!safeAdd(panel, lp)) {
            panel = null;
            restoreSysIme();
            return;
        }
        panel.setPreview("");
        // Sogou hiện lên trễ một chút, canh lại vị trí cho khớp
        handler.postDelayed(relayout, 250);
        handler.postDelayed(relayout, 600);
        handler.postDelayed(relayout, 1200);
    }

    /**
     * Màn hình dọc: bàn phím nằm gọn trong khung cửa sổ của app (giống Sogou).
     * Màn hình ngang: trải hết chiều rộng màn hình.
     */
    private WindowManager.LayoutParams panelParams() {
        Point s = displaySize();
        boolean landscape = s.x > s.y;
        Rect r = new Rect(0, 0, s.x, s.y);
        if (!landscape && target != null) {
            AccessibilityWindowInfo w = target.getWindow();
            if (w != null) {
                Rect b = new Rect();
                w.getBoundsInScreen(b);
                if (b.width() > dp(120) && b.height() > dp(200)) r = b;
            }
        }
        if (Prefs.pushUp(this)) {
            Rect ime = findImeBounds();
            if (ime != null) {
                WindowManager.LayoutParams lp = baseParams(ime.width(), ime.height());
                lp.gravity = Gravity.BOTTOM | Gravity.START;
                lp.x = Math.max(0, ime.left);
                lp.y = Math.max(0, s.y - ime.bottom);
                Log.i(TAG, "panel over IME " + ime + " display=" + s.x + "x" + s.y);
                return lp;
            }
        }
        int pct = Prefs.heightPct(this);
        int h = Math.max(dp(180), Math.min(r.height(), s.y) * pct / 100);
        int width = landscape ? s.x : r.width();
        WindowManager.LayoutParams lp = baseParams(width, h);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.x = landscape ? 0 : Math.max(0, r.left);
        lp.y = landscape ? 0 : Math.max(0, s.y - r.bottom);
        Log.i(TAG, "panel bounds app=" + r + " display=" + s.x + "x" + s.y
                + " -> " + width + "x" + h + " at x=" + lp.x + " y=" + lp.y);
        return lp;
    }

    /** Khung cửa sổ bàn phím hệ thống (Sogou) trên màn hình đang dùng, nếu đang hiện. */
    private Rect findImeBounds() {
        try {
            android.util.SparseArray<List<AccessibilityWindowInfo>> all = getWindowsOnAllDisplays();
            List<AccessibilityWindowInfo> ws = all.get(overlayDisplay);
            if (ws == null) return null;
            for (AccessibilityWindowInfo w : ws) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                Rect b = new Rect();
                w.getBoundsInScreen(b);
                if (b.height() > dp(100) && b.width() > dp(100)) return b;
            }
        } catch (Exception ex) {
            Log.w(TAG, "findImeBounds", ex);
        }
        return null;
    }

    /** Khung app thay đổi (xoay màn hình, kéo widget...) thì đặt lại vị trí bàn phím. */
    private void relayoutPanel() {
        if (panel == null || panel.getParent() == null || wm == null) return;
        if (target != null) target.refresh();
        WindowManager.LayoutParams n = panelParams();
        if (panelLp != null && n.width == panelLp.width && n.height == panelLp.height
                && n.x == panelLp.x && n.y == panelLp.y) return;
        n.type = panelLp != null ? panelLp.type : n.type;
        panelLp = n;
        panel.resizeFor(n.width, n.height);
        safeUpdate(panel, n);
    }

    private void closePanel() {
        dismissedFor = target;
        if (panel != null) safeRemove(panel);
        panel = null;
        if (Prefs.pushUp(this)) hideSysIme();       // cất Sogou đang nằm bên dưới
        else if (!Prefs.hideSysIme(this)) restoreSysIme();
        handler.postDelayed(check, 300);
    }

    private WindowManager.LayoutParams baseParams(int w, int h) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                // Không lấy focus để ô nhập của app kia vẫn giữ con trỏ
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        return lp;
    }

    private Point displaySize() {
        Point p = new Point();
        Display d = getSystemService(DisplayManager.class).getDisplay(overlayDisplay);
        if (d != null) d.getRealSize(p);
        else { p.x = 1080; p.y = 1200; }
        return p;
    }

    /** Thêm cửa sổ nổi; nếu HyperOS chặn kiểu cửa sổ trợ năng thì thử kiểu "hiển thị trên ứng dụng khác". */
    private boolean safeAdd(View v, WindowManager.LayoutParams lp) {
        try {
            wm.addView(v, lp);
            Log.i(TAG, "addView OK type=" + lp.type + " display=" + overlayDisplay + " size=" + lp.width + "x" + lp.height);
            return true;
        } catch (Exception ex) {
            Log.e(TAG, "addView failed type=" + lp.type, ex);
        }
        if (lp.type != WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY && Settings.canDrawOverlays(this)) {
            try {
                Display d = getSystemService(DisplayManager.class).getDisplay(overlayDisplay);
                Context c = createWindowContext(d, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
                lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
                c.getSystemService(WindowManager.class).addView(v, lp);
                wm = c.getSystemService(WindowManager.class);
                Log.i(TAG, "addView OK with APPLICATION_OVERLAY");
                return true;
            } catch (Exception ex) {
                Log.e(TAG, "addView APPLICATION_OVERLAY failed", ex);
            }
        }
        toast("VietFlipKey không hiện được bàn phím trên màn hình này. Hãy gửi log cho người hỗ trợ.");
        return false;
    }

    private void safeUpdate(View v, WindowManager.LayoutParams lp) {
        try { wm.updateViewLayout(v, lp); } catch (Exception ignored) {}
    }

    private void safeRemove(View v) {
        try { wm.removeViewImmediate(v); } catch (Exception ignored) {}
    }

    private void removeAll() {
        if (wm != null) {
            if (bubble != null && bubble.getParent() != null) safeRemove(bubble);
            if (panel != null && panel.getParent() != null) safeRemove(panel);
        }
        bubble = null;
        panel = null;
        wm = null;
        wctx = null;
        overlayDisplay = -1;
    }

    // ---------------- bàn phím hệ thống ----------------

    private void hideSysIme() {
        try {
            getSoftKeyboardController().setShowMode(SHOW_MODE_HIDDEN);
            sysImeHidden = true;
        } catch (Exception ex) { Log.w(TAG, "hideSysIme", ex); }
    }

    private void restoreSysIme() {
        if (!sysImeHidden) return;
        try {
            getSoftKeyboardController().setShowMode(SHOW_MODE_AUTO);
        } catch (Exception ignored) {}
        sysImeHidden = false;
    }

    /** Thử nghiệm: yêu cầu hệ thống chuyển sang bàn phím khác (Laban/Gboard). */
    private void maybeForceIme(AccessibilityNodeInfo f) {
        if (!Prefs.forceIme(this)) return;
        if (f.equals(lastForcedFor)) return;
        lastForcedFor = f;
        try {
            boolean ok = getSoftKeyboardController().switchToInputMethod(Prefs.forceImeId(this));
            Log.i(TAG, "switchToInputMethod -> " + ok);
        } catch (Exception ex) { Log.w(TAG, "switchToInputMethod", ex); }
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
        closePanel();
    }

    @Override
    public void onClose() {
        closePanel();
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
        boolean ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (ok) {
            Bundle sel = new Bundle();
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, full.length());
            sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, full.length());
            target.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
        } else {
            directOk = false;
            if (panel != null) {
                panel.setStatus("App này không cho điền trực tiếp. Gõ xong bấm Xong để chép rồi dán.");
            }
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
