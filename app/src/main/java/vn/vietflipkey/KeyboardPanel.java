package vn.vietflipkey;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bàn phím tự vẽ (không phải IME của hệ thống) nên HyperOS không ép sang Sogou được. */
@SuppressLint("ViewConstructor")
public final class KeyboardPanel extends LinearLayout {

    public interface Listener {
        void onChar(char c);
        void onBackspace();
        void onDone();
        void onClose();
        void onToggleMethod();
        void onToggleLanguage();
    }

    private static final int BG = Color.parseColor("#1C1C1E");
    private static final int KEY = Color.parseColor("#3A3A3C");
    private static final int KEY_SPECIAL = Color.parseColor("#2C2C2E");
    private static final int ACCENT = Color.parseColor("#1A73E8");

    private static final String[][] LETTERS = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"q", "w", "e", "r", "t", "y", "u", "i", "o", "p"},
            {"a", "s", "d", "f", "g", "h", "j", "k", "l"},
            {"z", "x", "c", "v", "b", "n", "m"},
    };
    private static final String[][] SYMBOLS = {
            {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
            {"@", "#", "$", "%", "&", "*", "-", "+", "(", ")"},
            {"!", "\"", "'", ":", ";", "/", "?", "_", "="},
            {"~", "<", ">", "[", "]", "{", "}"},
    };

    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout keyArea;
    private final TextView preview;
    private final TextView status;
    private final TextView methodBtn;
    private TextView langBtn;

    private boolean symbols = false;
    private boolean shift = false;
    private boolean capsLock = false;
    private long lastShiftTap = 0;
    private String methodLabel = "Telex";
    private boolean vietnamese = true;

    /** Cỡ chữ phím (px), tính theo chiều cao bàn phím để vừa màn hình ngoài như Sogou. */
    private float keyTextPx;

    public KeyboardPanel(Context ctx, Listener l, int panelWidthPx, int panelHeightPx) {
        super(ctx);
        listener = l;
        keyTextPx = textSizeFor(panelWidthPx, panelHeightPx);
        setOrientation(VERTICAL);
        setBackgroundColor(BG);
        int p = dp(4);
        setPadding(p, p, p, p);

        // Thanh trên: xem trước + Telex/VNI + đóng
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        preview = new TextView(ctx);
        preview.setTextColor(Color.WHITE);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        preview.setSingleLine(true);
        preview.setEllipsize(TextUtils.TruncateAt.START);
        preview.setPadding(dp(8), 0, dp(8), 0);
        preview.setHint("Gõ tiếng Việt...");
        preview.setHintTextColor(Color.GRAY);
        top.addView(preview, new LayoutParams(0, dp(36), 1f));
        methodBtn = smallButton(ctx, methodLabel, v -> listener.onToggleMethod());
        top.addView(methodBtn, new LayoutParams(dp(64), dp(32)));
        TextView close = smallButton(ctx, "✕", v -> listener.onClose());
        LayoutParams clp = new LayoutParams(dp(40), dp(32));
        clp.leftMargin = dp(4);
        top.addView(close, clp);
        addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        status = new TextView(ctx);
        status.setTextColor(Color.parseColor("#FFB74D"));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        status.setPadding(dp(8), 0, dp(8), dp(2));
        status.setVisibility(GONE);
        addView(status);

        keyArea = new LinearLayout(ctx);
        keyArea.setOrientation(VERTICAL);
        addView(keyArea, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        buildKeys();
    }

    /** Cỡ chữ theo cả chiều cao hàng phím lẫn chiều rộng phím (10 phím/hàng). */
    private float textSizeFor(int w, int h) {
        float rowH = Math.max(1, (h - dp(48)) / 5f);
        float keyW = Math.max(1, w / 10f);
        return Math.min(rowH * 0.42f, keyW * 0.5f);
    }

    /** Gọi khi khung app đổi kích thước (xoay màn hình, đổi kích thước cửa sổ). */
    public void resizeFor(int w, int h) {
        float n = textSizeFor(w, h);
        if (Math.abs(n - keyTextPx) > 0.5f) { keyTextPx = n; buildKeys(); }
    }

    public void setPreview(String text) { preview.setText(text); }

    public void setStatus(String s) {
        status.setText(s);
        status.setVisibility(s == null ? GONE : VISIBLE);
    }

    public void setMethodLabel(String s) { methodLabel = s; methodBtn.setText(s); }

    public void setVietnamese(boolean v) {
        vietnamese = v;
        if (langBtn != null) langBtn.setText(v ? "VI" : "EN");
    }

    private void buildKeys() {
        keyArea.removeAllViews();
        String[][] rows = symbols ? SYMBOLS : LETTERS;
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = newRow();
            if (r == 2) row.setPadding(dp(14), 0, dp(14), 0); // hàng giữa lùi vào như bàn phím thật
            if (r == 3) {
                TextView sh = key(symbols ? "…" : (capsLock ? "⇪" : "⇧"), KEY_SPECIAL, v -> {
                    if (symbols) { listener.onChar('…'); return; }
                    onShift();
                });
                if (shift || capsLock) sh.setTextColor(ACCENT);
                row.addView(sh, weight(1.5f));
            }
            for (String s : rows[r]) {
                String label = (!symbols && (shift || capsLock)) ? s.toUpperCase() : s;
                row.addView(key(label, KEY, v -> {
                    listener.onChar(label.charAt(0));
                    if (shift && !capsLock) { shift = false; buildKeys(); }
                }), weight(1f));
            }
            if (r == 3) {
                TextView bs = key("⌫", KEY_SPECIAL, null);
                attachRepeat(bs);
                row.addView(bs, weight(1.5f));
            }
            keyArea.addView(row, rowParams());
        }
        // Hàng cuối
        LinearLayout last = newRow();
        last.addView(key(symbols ? "ABC" : "?123", KEY_SPECIAL, v -> { symbols = !symbols; buildKeys(); }), weight(1.4f));
        langBtn = key(vietnamese ? "VI" : "EN", KEY_SPECIAL, v -> listener.onToggleLanguage());
        last.addView(langBtn, weight(1f));
        last.addView(key(",", KEY, v -> listener.onChar(',')), weight(0.8f));
        last.addView(key("dấu cách", KEY, v -> listener.onChar(' ')), weight(3.5f));
        last.addView(key(".", KEY, v -> listener.onChar('.')), weight(0.8f));
        TextView done = key("Xong", ACCENT, v -> listener.onDone());
        last.addView(done, weight(1.6f));
        keyArea.addView(last, rowParams());
    }

    private void onShift() {
        long now = System.currentTimeMillis();
        if (now - lastShiftTap < 350) { capsLock = true; shift = false; }
        else if (capsLock) { capsLock = false; shift = false; }
        else shift = !shift;
        lastShiftTap = now;
        buildKeys();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachRepeat(View v) {
        final Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            listener.onBackspace();
            handler.postDelayed(repeat[0], 60);
        };
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.setPressed(true);
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    listener.onBackspace();
                    handler.postDelayed(repeat[0], 450);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.setPressed(false);
                    handler.removeCallbacks(repeat[0]);
                    return true;
            }
            return true;
        });
    }

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        return row;
    }

    private LayoutParams rowParams() {
        return new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
    }

    private LayoutParams weight(float w) {
        LayoutParams lp = new LayoutParams(0, LayoutParams.MATCH_PARENT, w);
        int m = dp(2);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private TextView key(String label, int color, View.OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.length() > 2 ? keyTextPx * 0.7f : keyTextPx);
        t.setTypeface(Typeface.DEFAULT);
        t.setIncludeFontPadding(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(6));
        t.setBackground(bg);
        if (click != null) {
            t.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                click.onClick(v);
            });
        }
        return t;
    }

    private TextView smallButton(Context ctx, String label, View.OnClickListener click) {
        TextView t = key(label, KEY_SPECIAL, click);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setMinWidth(0);
        return t;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
