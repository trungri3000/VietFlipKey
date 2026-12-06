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
import android.os.HandlerThread;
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
import android.view.animation.DecelerateInterpolator;
import android.widget.Toast;

import java.util.List;

/**
 * Chạy song song với Sogou:
 *  - Sogou hiện ở màn hình ngoài  -> bàn phím VietFlip trượt lên, phủ đúng khung Sogou
 *    (app vẫn tự đẩy ô nhập lên vì Sogou thật sự đang mở bên dưới)
 *  - Sogou ẩn                     -> VietFlip trượt xuống theo
 *  - Xong                          -> đóng Sogou bằng phím Back
 *  - ✕                             -> tạm dùng Sogou tới lần mở sau
 * Chữ được điền thẳng vào ô nhập bằng ACTION_SET_TEXT trên luồng nền (không cần root).
 */
public class VietKeyService extends AccessibilityService implements KeyboardPanel.Listener {

    private static final String TAG = "VietFlipKey";
    private static final int ANIM_IN_MS = 140;
    private static final int ANIM_FAST_MS = 90;
    // Khớp với tốc độ Sogou trượt xuống để không lộ Sogou bên dưới
    private static final int ANIM_OUT_MS = 260;

    private final Handler handler = new Handler(Looper.getMainLooper());

    // Luồng nền xử lý phím: đọc ô nhập thật, sửa quanh con trỏ, ghi lại (xem Composer)
    private HandlerThread ioThread;
    private Handler io;
    private final Composer composer = new Composer();          // chỉ dùng trên luồng nền
    private final java.util.concurrent.ConcurrentLinkedQueue<Composer.Event> keyQueue =
            new java.util.concurrent.ConcurrentLinkedQueue<>();
    private final java.util.concurrent.atomic.AtomicBoolean drainScheduled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicLong seq = new java.util.concurrent.atomic.AtomicLong();
    private volatile long lastEnqueuedSeq = 0;
    private volatile AccessibilityNodeInfo ioTarget;            // bản riêng của luồng nền
    private long lastFailToast = 0;
    private boolean vietnamese = true;

    private AccessibilityNodeInfo target;                       // dùng trên luồng giao diện

    private int overlayDisplay = -1;
    private WindowManager wm;
    private Context wctx;
    private KeyboardPanel panel;          // đang hiện
    private KeyboardPanel cachedPanel;    // giữ lại để lần sau mở nhanh hơn
    private int cachedW, cachedH;
    private WindowManager.LayoutParams panelLp;

    /** Người dùng bấm ✕: tạm không phủ cho tới khi Sogou đóng. */
    private boolean pausedUntilImeCloses = false;
    /** Sau khi bấm Xong, chờ Sogou đóng hẳn, không bật lại bàn phím trong lúc Sogou đang trượt xuống. */
    private long suppressUntil = 0;

    /** Ô nhập đã từng nằm phía trên bàn phím (app có đẩy lên) - dùng để phát hiện Sogou vừa đóng. */
    private volatile boolean fieldWasAbove = false;
    private volatile boolean quickPending = false;
    private volatile int panelTopY = -1;
    private int belowCount = 0;                                  // chỉ dùng trên luồng nền
    private final Runnable quickCheck = this::quickCheck;

    private final Runnable sync = this::sync;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            sync();
            if (panel != null) handler.postDelayed(this, 1000);
        }
    };

    // ---------------- vòng đời ----------------

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        try { getSoftKeyboardController().setShowMode(SHOW_MODE_AUTO); } catch (Exception ignored) {}
        ioThread = new HandlerThread("vfk-io");
        ioThread.start();
        io = new Handler(ioThread.getLooper());
        Log.i(TAG, "service connected");
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        hidePanel(false);
        if (ioThread != null) ioThread.quitSafely();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        handler.postDelayed(sync, 150);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null) return;
        CharSequence pkg = e.getPackageName();
        if (pkg != null && getPackageName().contentEquals(pkg)) return;
        int type = e.getEventType();
        boolean windowEvent = type == AccessibilityEvent.TYPE_WINDOWS_CHANGED
                || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        if (type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                || type == AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED) {
            // Bố cục app thay đổi: kiểm tra nhanh xem Sogou đã đóng chưa (ô nhập tụt xuống)
            if (panel != null && !quickPending && io != null) {
                quickPending = true;
                io.postDelayed(quickCheck, 40);
            }
            if (panel != null || type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return;
        }
        if (type == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            AccessibilityNodeInfo src = e.getSource();
            if (src != null && src.isEditable()) {   // chạm lại ô nhập: mở lại VietFlip
                pausedUntilImeCloses = false;
                suppressUntil = 0;
            }
        }
        if (panel != null) {
            // Đang gõ: chỉ theo dõi Sogou bật/tắt và ô nhập đổi
            if (!windowEvent && type != AccessibilityEvent.TYPE_VIEW_FOCUSED) return;
        }
        handler.removeCallbacks(sync);
        if (windowEvent) handler.post(sync);          // Sogou bật/tắt: phản ứng ngay
        else handler.postDelayed(sync, 40);
    }

    /**
     * Phát hiện Sogou đã đóng ngay khi ô nhập tụt xuống, không chờ hệ thống báo cửa sổ đóng.
     * Chạy trên luồng nền; phải thấy ô nhập tụt xuống 2 lần liên tiếp mới ẩn (tránh ẩn nhầm).
     */
    private void quickCheck() {
        quickPending = false;
        AccessibilityNodeInfo n = ioTarget;
        int top = panelTopY;
        if (n == null || top < 0) return;
        Rect r = new Rect();
        try {
            if (!n.refresh()) return;
            n.getBoundsInScreen(r);
        } catch (Exception e) { return; }
        if (r.bottom <= top + dp(4)) {
            fieldWasAbove = true;
            belowCount = 0;
        } else if (fieldWasAbove && r.top >= top - dp(4)) {
            if (++belowCount >= 2) {
                belowCount = 0;
                handler.post(() -> { if (panel != null) closedByApp(); });
            } else {
                io.postDelayed(quickCheck, 80);
            }
        } else {
            belowCount = 0;
        }
    }

    /** Sogou đã đóng (app tự đóng, vuốt Back...): ẩn ngay, không trượt chậm, không bật lại. */
    private void closedByApp() {
        Log.i(TAG, "keyboard closed by app -> hide fast");
        pausedUntilImeCloses = true;
        hidePanel(ANIM_FAST_MS);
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
            suppressUntil = 0;
            hidePanel(true);
            return;
        }
        if (android.os.SystemClock.uptimeMillis() < suppressUntil) {
            handler.postDelayed(sync, suppressUntil - android.os.SystemClock.uptimeMillis() + 20);
            return;
        }
        if (pausedUntilImeCloses || !displayAllowed(ime.display)) {
            hidePanel(true);
            return;
        }
        AccessibilityNodeInfo f = (target != null && panel != null) ? refreshed(target) : null;
        if (f == null || !f.isFocused()) f = findInputFocus();
        if (f == null || !f.isEditable() || isOwn(f) || f.isPassword()) {
            hidePanel(true);       // ô mật khẩu: để Sogou gõ
            return;
        }
        if (panel == null || target == null || !f.equals(target)) startEditing(f);
        else target = f;
        showPanel(ime);
    }

    private AccessibilityNodeInfo refreshed(AccessibilityNodeInfo n) {
        try { return n.refresh() ? n : null; } catch (Exception e) { return null; }
    }

    /** Ô nhập mới (hoặc mở lại bàn phím): không chụp lại nội dung, chỉ đổi ô đích và bỏ từ đang gõ. */
    @SuppressWarnings("deprecation")
    private void startEditing(AccessibilityNodeInfo f) {
        target = f;
        fieldWasAbove = false;
        ioTarget = AccessibilityNodeInfo.obtain(f);
        applyComposerSettings();
        enqueue(Composer.Event.reset(seq.incrementAndGet()));
    }

    private void applyComposerSettings() {
        composer.method = Prefs.method(this);
        composer.autoRestore = Prefs.autoRestore(this);
        composer.doubleSpace = Prefs.doubleSpace(this);
        composer.vietnamese = vietnamese;
        VietEngine.modernTone = Prefs.modernTone(this);
    }

    /** Tự viết hoa: bật shift khi con trỏ ở đầu ô nhập hoặc sau . ! ? và dấu cách. */
    private void updateAutoShift(Composer.Result r) {
        if (panel == null || r == null || r.beforeCursor == null) return;
        if (!Prefs.autoCap(this) || r.composing) { panel.setAutoShift(false); return; }
        String text = r.beforeCursor;
        boolean want;
        int n = text.length();
        if (text.trim().isEmpty()) want = true;
        else if (text.charAt(n - 1) == '\n') want = true;
        else if (text.charAt(n - 1) == ' ') {
            int i = n - 1;
            while (i >= 0 && text.charAt(i) == ' ') i--;
            want = i >= 0 && ".!?".indexOf(text.charAt(i)) >= 0;
        } else want = false;
        panel.setAutoShift(want);
    }

    // ---------------- hàng đợi phím (luồng nền) ----------------

    private void enqueue(Composer.Event e) {
        if (io == null) return;
        keyQueue.add(e);
        lastEnqueuedSeq = e.seq;
        if (drainScheduled.compareAndSet(false, true)) io.post(this::drain);
    }

    /** Lấy hết phím đang chờ, áp dụng vào ô nhập trong một lượt. */
    private void drain() {
        drainScheduled.set(false);
        java.util.List<Composer.Event> batch = new java.util.ArrayList<>();
        Composer.Event e;
        while ((e = keyQueue.poll()) != null) batch.add(e);
        if (batch.isEmpty()) return;
        final long lastSeq = batch.get(batch.size() - 1).seq;
        AccessibilityNodeInfo n = ioTarget;
        if (n == null) return;
        Composer.Result r;
        try {
            r = composer.apply(new NodeField(n), batch);
            if (!r.ok) {
                // Ô nhập có thể vừa được app tạo lại (vd sau khi gửi tin): tìm lại rồi thử lại một lần
                AccessibilityNodeInfo fresh = findInputFocus();
                if (fresh != null && fresh.isEditable() && !fresh.isPassword() && !isOwn(fresh)) {
                    ioTarget = fresh;
                    r = composer.apply(new NodeField(fresh), batch);
                }
            }
        } catch (Exception ex) {
            Log.e(TAG, "drain", ex);
            composer.clearComposing();
            r = new Composer.Result(false, null, false);
        }
        final Composer.Result res = r;
        handler.post(() -> afterDrain(res, lastSeq));
    }

    private void afterDrain(Composer.Result r, long lastSeq) {
        if (!r.ok) {
            long now = android.os.SystemClock.uptimeMillis();
            if (panel != null && now - lastFailToast > 5000) {
                lastFailToast = now;
                toast("Chưa điền được chữ vào ô này. Chạm lại vào ô nhập rồi gõ tiếp.");
            }
            return;
        }
        if (lastSeq < lastEnqueuedSeq) return;   // còn phím mới đang chờ: đợi kết quả sau
        updateAutoShift(r);
    }

    /** Ô nhập thật của app, đọc/ghi qua dịch vụ trợ năng. */
    private static final class NodeField implements Composer.Field {
        private final AccessibilityNodeInfo n;
        NodeField(AccessibilityNodeInfo n) { this.n = n; }

        @Override public Composer.Snapshot read() {
            if (!n.refresh()) return null;
            CharSequence t = n.getText();
            String text = t == null ? "" : t.toString();
            int a = n.getTextSelectionStart(), b = n.getTextSelectionEnd();
            if (n.isShowingHintText()) text = "";
            else {
                CharSequence h = n.getHintText();
                if (h != null && text.contentEquals(h) && a <= 0 && b <= 0) text = "";
            }
            if (text.isEmpty()) { a = 0; b = 0; }
            return new Composer.Snapshot(text, a, b);
        }

        @Override public boolean write(String text, int cursor) {
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
            if (!n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return false;
            if (cursor != text.length()) {
                Bundle sel = new Bundle();
                sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor);
                sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor);
                n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel);
            }
            return true;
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
                    if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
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
        Point p = displaySize(displayId);
        float ratio = (float) Math.min(p.x, p.y) / Math.max(p.x, p.y);
        return ratio >= 0.7f;
    }

    // ---------------- cửa sổ phủ ----------------

    private boolean ensureOverlay(int displayId) {
        if (wm != null && overlayDisplay == displayId) return true;
        AccessibilityNodeInfo keep = target;
        hidePanel(false);
        target = keep;
        cachedPanel = null;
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

    /** Khung Sogou; khi cầm dọc thì cắt theo bề ngang cửa sổ app. */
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

    private WindowManager.LayoutParams params(Rect r) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                r.width(), r.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = r.left;
        lp.y = r.top;
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.windowAnimations = 0;
        return lp;
    }

    private void showPanel(Ime ime) {
        if (!ensureOverlay(ime.display)) return;
        Rect r = panelBounds(ime);
        WindowManager.LayoutParams lp = params(r);

        if (panel == null && cachedPanel != null && cachedPanel.getParent() != null) {
            // Bàn phím cũ đang trượt xuống: kéo nó lên lại, không tạo bàn phím thứ hai
            KeyboardPanel p = cachedPanel;
            p.animate().cancel();
            panel = p;
            lp.type = panelLp != null ? panelLp.type : lp.type;
            panelLp = lp;
            try { wm.updateViewLayout(p, lp); } catch (Exception ignored) {}
            p.setAlpha(1f);
            panelTopY = lp.y;
            p.animate().translationY(0).setDuration(ANIM_IN_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
            handler.removeCallbacks(poll);
            handler.postDelayed(poll, 1000);
            return;
        }
        if (panel == null) {
            KeyboardPanel p;
            if (cachedPanel != null && cachedPanel.getParent() == null) {
                p = cachedPanel;
                if (cachedW != r.width() || cachedH != r.height()) p.resizeFor(r.width(), r.height());
                p.resetLayout();
                p.reloadSettings();   // có thể đã đổi giao diện/cài đặt ở màn hình cài đặt
            } else {
                p = new KeyboardPanel(wctx, this, r.width(), r.height());
            }
            cachedPanel = p;
            cachedW = r.width();
            cachedH = r.height();
            p.setMethodLabel(Prefs.method(this) == VietEngine.VNI ? "VNI" : "Telex");
            p.setVietnamese(vietnamese);
            p.animate().cancel();
            p.setAlpha(1f);
            p.setTranslationY(r.height());
            if (!add(p, lp)) return;
            panel = p;
            panelLp = lp;
            p.animate().translationY(0).setDuration(ANIM_IN_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
            panelTopY = lp.y;
            Log.i(TAG, "panel shown ime=" + ime.bounds + " -> " + r);
            handler.removeCallbacks(poll);
            handler.postDelayed(poll, 1000);
            return;
        }
        if (panelLp != null && panelLp.x == lp.x && panelLp.y == lp.y
                && panelLp.width == lp.width && panelLp.height == lp.height) return;
        lp.type = panelLp != null ? panelLp.type : lp.type;
        panelLp = lp;
        panelTopY = lp.y;
        cachedW = r.width();
        cachedH = r.height();
        panel.resizeFor(r.width(), r.height());
        try { wm.updateViewLayout(panel, lp); } catch (Exception ignored) {}
    }

    /** Ẩn bàn phím; animate = trượt xuống cùng nhịp với Sogou. */
    private void hidePanel(boolean animate) {
        hidePanel(animate ? ANIM_OUT_MS : 0);
    }

    private void hidePanel(int durationMs) {
        stopRecognizer();
        handler.removeCallbacks(poll);
        if (io != null) io.removeCallbacks(quickCheck);
        quickPending = false;
        panelTopY = -1;
        final KeyboardPanel p = panel;
        final WindowManager w = wm;
        panel = null;
        target = null;
        if (p == null || w == null) return;
        p.animate().cancel();
        if (durationMs <= 0 || p.getHeight() == 0) {
            try { w.removeViewImmediate(p); } catch (Exception ignored) {}
            return;
        }
        boolean fast = durationMs <= ANIM_FAST_MS;
        p.animate().translationY(fast ? p.getHeight() * 0.35f : p.getHeight())
                .alpha(fast ? 0f : 1f)
                .setDuration(durationMs)
                .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
                .withEndAction(() -> {
                    if (panel != p) {
                        try { w.removeViewImmediate(p); } catch (Exception ignored) {}
                    }
                }).start();
    }

    private boolean add(View v, WindowManager.LayoutParams lp) {
        if (v.getParent() != null) {
            try { wm.removeViewImmediate(v); } catch (Exception ignored) {}
        }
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
        enqueue(Composer.Event.ch(c, android.os.SystemClock.uptimeMillis(), seq.incrementAndGet()));
    }

    @Override
    public void onText(String s) {
        enqueue(Composer.Event.text(s, false, seq.incrementAndGet()));
    }

    @Override
    public void onBackspace() {
        enqueue(Composer.Event.backspace(seq.incrementAndGet()));
    }

    /** Xong: đóng Sogou (phím Back); VietFlip trượt xuống cùng lúc. */
    @Override
    public void onDone() {
        suppressUntil = android.os.SystemClock.uptimeMillis() + 700;
        // Gửi Back trước để Sogou và app bắt đầu hạ xuống cùng lúc với VietFlip
        if (panel != null) performGlobalAction(GLOBAL_ACTION_BACK);
        hidePanel(true);
    }

    /** 📋: nhờ app tự dán từ bộ nhớ tạm (chạy sau các phím đang chờ). */
    @Override
    public void onPaste() {
        if (io == null) return;
        io.post(() -> {
            AccessibilityNodeInfo n = ioTarget;
            if (n == null) return;
            composer.clearComposing();
            boolean ok;
            try { ok = n.performAction(AccessibilityNodeInfo.ACTION_PASTE); } catch (Exception e) { ok = false; }
            if (!ok) handler.post(() -> toast("App này không cho dán từ bàn phím."));
        });
    }

    /** ⚙: mở màn hình cài đặt ngay trên màn hình ngoài. */
    @Override
    public void onOpenSettings() {
        int display = overlayDisplay;
        onDone();
        try {
            android.content.Intent i = new android.content.Intent(this, MainActivity.class)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
            if (display >= 0) o.setLaunchDisplayId(display);
            startActivity(i, o.toBundle());
        } catch (Exception ex) {
            Log.e(TAG, "open settings", ex);
        }
    }

    /** Người dùng đổi cài đặt trong bàn phím. */
    @Override
    public void onSettingsChanged() {
        applyComposerSettings();
        enqueue(Composer.Event.reset(seq.incrementAndGet()));   // tính lại tự viết hoa
    }

    // ---------------- GIF riêng ----------------

    /**
     * Chèn GIF: chép ảnh vào bộ nhớ tạm rồi nhờ app dán (Messenger, Telegram... nhận ảnh dán).
     * Nếu app dán ra đường dẫn chữ thì hoàn tác và chuyển sang gửi bằng chia sẻ.
     * share = true: gửi thẳng bằng chia sẻ vào app đang mở.
     */
    @Override
    public void onGif(String asset, boolean share) {
        try {
            java.io.File dir = new java.io.File(getCacheDir(), "gifs");
            dir.mkdirs();
            java.io.File f = new java.io.File(dir, asset.substring(asset.lastIndexOf('/') + 1));
            if (!f.exists()) {
                try (java.io.InputStream in = getAssets().open(asset);
                     java.io.OutputStream out = new java.io.FileOutputStream(f)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
            }
            insertGifFile(f, share);
        } catch (Exception ex) {
            Log.e(TAG, "gif", ex);
            toast("Không mở được GIF.");
        }
    }

    /** GIF từ GIPHY: tải bản gửi (downsized) về bộ nhớ đệm rồi chèn. */
    @Override
    public void onGifUrl(Giphy.Gif gif, boolean share) {
        if (io == null) return;
        toast("Đang tải GIF...");
        io.post(() -> {
            try {
                java.io.File f = Giphy.download(gif.sendUrl, new java.io.File(getCacheDir(), "gifs"),
                        "giphy_" + gif.id + ".gif");
                handler.post(() -> insertGifFile(f, share));
            } catch (Exception ex) {
                Log.e(TAG, "giphy download", ex);
                handler.post(() -> toast("Không tải được GIF."));
            }
        });
    }

    /**
     * Chèn GIF: chép ảnh vào bộ nhớ tạm rồi nhờ app dán (Messenger, Telegram... nhận ảnh dán).
     * Nếu app dán ra đường dẫn chữ thì hoàn tác và chuyển sang gửi bằng chia sẻ.
     * share = true: gửi thẳng bằng chia sẻ vào app đang mở.
     */
    private void insertGifFile(java.io.File f, boolean share) {
        final AccessibilityNodeInfo t = ioTarget;
        if (t == null || io == null) return;
        android.net.Uri uri;
        try {
            uri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".files", f);
        } catch (Exception ex) {
            Log.e(TAG, "gif uri", ex);
            toast("Không mở được GIF.");
            return;
        }
        CharSequence pkg = t.getPackageName();
        if (pkg != null) grantUriPermission(pkg.toString(), uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (share) { shareGif(uri, pkg); return; }

        ClipData clip = new ClipData("GIF", new String[]{"image/gif"}, new ClipData.Item(uri));
        getSystemService(ClipboardManager.class).setPrimaryClip(clip);
        final android.net.Uri u = uri;
        io.post(() -> { try {
            composer.clearComposing();
            t.refresh();
            CharSequence before = t.getText();
            boolean ok = t.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            try { Thread.sleep(350); } catch (InterruptedException ignored) {}
            t.refresh();
            CharSequence after = t.getText();
            boolean pastedAsText = after != null && after.toString().contains("content://");
            if (pastedAsText) {
                Bundle args = new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        before == null || t.isShowingHintText() ? "" : before);
                t.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
            }
            handler.post(() -> {
                if (!ok || pastedAsText) {
                    shareGif(u, pkg);
                } else if (!gifHintShown) {
                    gifHintShown = true;
                    toast("Đã dán GIF. Nếu app không hiện ảnh, nhấn giữ GIF để gửi bằng chia sẻ.");
                }
            });
        } catch (Exception ex) {
            Log.e(TAG, "gif paste", ex);
            handler.post(() -> shareGif(u, pkg));
        } });
    }

    private boolean gifHintShown = false;

    private void shareGif(android.net.Uri uri, CharSequence pkg) {
        android.content.Intent send = new android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("image/gif")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        send.setClipData(ClipData.newRawUri("GIF", uri));
        android.app.ActivityOptions o = android.app.ActivityOptions.makeBasic();
        if (overlayDisplay >= 0) o.setLaunchDisplayId(overlayDisplay);
        try {
            if (pkg != null) {
                android.content.Intent direct = new android.content.Intent(send).setPackage(pkg.toString());
                if (direct.resolveActivity(getPackageManager()) != null) {
                    startActivity(direct, o.toBundle());
                    return;
                }
            }
            android.content.Intent chooser = android.content.Intent.createChooser(send, "Gửi GIF")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(chooser, o.toBundle());
        } catch (Exception ex) {
            Log.e(TAG, "share gif", ex);
            toast("App này không nhận GIF.");
        }
    }

    // ---------------- giọng nói riêng ----------------

    private android.speech.SpeechRecognizer recognizer;

    @Override
    public void onVoiceStart() {
        if (panel == null) return;
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast("Mở app VietFlipKey và cấp quyền micro để dùng giọng nói.");
            onOpenSettings();
            return;
        }
        if (!android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            toast("Máy chưa có dịch vụ nhận dạng giọng nói (cần app Google).");
            return;
        }
        stopRecognizer();
        recognizer = android.speech.SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new android.speech.RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { if (panel != null) panel.setVoiceText("Đang nghe... hãy nói tiếng Việt", true); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float v) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() { if (panel != null) panel.setVoiceText("Đang xử lý...", false); }
            @Override public void onError(int error) {
                String msg = error == android.speech.SpeechRecognizer.ERROR_NO_MATCH
                        || error == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        ? "Không nghe rõ, thử lại nhé." : "Lỗi giọng nói (" + error + ").";
                toast(msg);
                finishVoice();
            }
            @Override public void onResults(Bundle b) {
                java.util.ArrayList<String> r = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && !r.get(0).trim().isEmpty()) {
                    enqueue(Composer.Event.text(r.get(0).trim(), true, seq.incrementAndGet()));
                }
                finishVoice();
            }
            @Override public void onPartialResults(Bundle b) {
                java.util.ArrayList<String> r = b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty() && panel != null) panel.setVoiceText(r.get(0), true);
            }
            @Override public void onEvent(int t, Bundle b) {}
        });
        android.content.Intent i = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
                .putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        panel.showVoice();
        recognizer.startListening(i);
    }

    @Override
    public void onVoiceStop() {
        // Dừng thu âm; kết quả vẫn được chèn khi nhận dạng xong
        if (recognizer != null) {
            recognizer.stopListening();
            handler.postDelayed(() -> { if (recognizer != null) finishVoice(); }, 4000);
        } else finishVoice();
    }

    private void finishVoice() {
        stopRecognizer();
        if (panel != null) panel.hideVoice();
    }

    private void stopRecognizer() {
        if (recognizer != null) {
            try { recognizer.cancel(); recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
    }

    /** 🎤 / GIF: tạm nhường cho Sogou (giọng nói, GIF, biểu cảm) tới lần mở bàn phím sau. */
    @Override
    public void onUseSogou() {
        onClose();
    }

    /** ✕: tạm dùng Sogou cho tới khi Sogou đóng. */
    @Override
    public void onClose() {
        pausedUntilImeCloses = true;
        hidePanel(true);
    }

    /**
     * 🏦 Tắt cho ngân hàng: tắt hẳn dịch vụ trợ năng để app ngân hàng chạy được.
     * App ngân hàng chặn khi có dịch vụ trợ năng đang bật, nên chỉ tắt hẳn mới dùng được.
     * Bật lại bằng phím tắt trợ năng (giữ 2 phím âm lượng) hoặc trong Cài đặt → Trợ năng.
     */
    @Override
    public void onDisableForBanking() {
        hidePanel(false);
        toast("VietFlipKey đã tắt. Mở lại bằng phím tắt trợ năng (giữ 2 phím âm lượng) hoặc Cài đặt → Trợ năng.");
        handler.postDelayed(() -> {
            try { disableSelf(); } catch (Exception ex) { Log.e(TAG, "disableSelf", ex); }
        }, 300);
    }

    @Override
    public void onToggleMethod() {
        int m = Prefs.method(this) == VietEngine.TELEX ? VietEngine.VNI : VietEngine.TELEX;
        Prefs.get(this).edit().putInt(Prefs.METHOD, m).apply();
        applyComposerSettings();
        enqueue(Composer.Event.reset(seq.incrementAndGet()));
        if (panel != null) panel.setMethodLabel(m == VietEngine.TELEX ? "Telex" : "VNI");
    }

    @Override
    public void onToggleLanguage() {
        vietnamese = !vietnamese;
        applyComposerSettings();
        enqueue(Composer.Event.reset(seq.incrementAndGet()));
        if (panel != null) panel.setVietnamese(vietnamese);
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
