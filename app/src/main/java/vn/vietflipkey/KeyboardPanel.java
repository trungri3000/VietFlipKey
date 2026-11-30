package vn.vietflipkey;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Bàn phím tự vẽ. Thanh trên cùng là dải emoji dùng nhanh + nút mở bảng emoji,
 * Telex/VNI và ✕. Phím phản hồi ngay khi chạm (ACTION_DOWN) cho cảm giác mượt.
 */
@SuppressLint("ViewConstructor")
public final class KeyboardPanel extends LinearLayout {

    public interface Listener {
        void onChar(char c);
        void onText(String s);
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
    private static final int PRESSED = Color.parseColor("#5A5A5E");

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

    /** Emoji dùng nhanh trên thanh trên cùng. */
    private static final String[] QUICK = {
            "😂", "❤️", "😍", "🥰", "😘", "👍", "🙏", "😭", "🤣", "😊", "😆", "🥲", "😅", "🔥", "🎉", "👏"
    };

    /** Bảng emoji đầy đủ hơn. */
    private static final String[] EMOJI = {
            "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "😉", "😊", "😇", "🥰", "😍", "🤩", "😘",
            "😗", "😚", "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🤫", "🤔", "🤐", "🤨", "😐", "😑",
            "😶", "😏", "😒", "🙄", "😬", "😌", "😔", "😪", "🤤", "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🥵",
            "🥶", "🥴", "😵", "🤯", "🤠", "🥳", "😎", "🤓", "🧐", "😕", "😟", "🙁", "😮", "😯", "😲", "😳",
            "🥺", "😦", "😧", "😨", "😰", "😥", "😢", "😭", "😱", "😖", "😣", "😞", "😓", "😩", "😫", "🥱",
            "😤", "😡", "😠", "🤬", "😈", "👿", "💀", "💩", "🤡", "👻", "👽", "🤖", "😺", "😸", "😹", "😻",
            "👍", "👎", "👌", "✌️", "🤞", "🤟", "🤙", "👋", "👏", "🙌", "👐", "🤲", "🙏", "💪", "👀", "💋",
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "💔", "💕", "💞", "💓", "💗", "💖", "💘", "💯",
            "🔥", "✨", "⭐", "🌟", "🎉", "🎊", "🎁", "🎂", "🌹", "🌸", "🌺", "🌻", "☀️", "🌙", "⚡", "☔",
            "🍜", "🍚", "🍲", "🍕", "🍔", "🍟", "🍰", "🍺", "☕", "🧋", "🍉", "🥭", "🚗", "🏍️", "✈️", "🏠",
            "📱", "💻", "📷", "🎵", "⚽", "🏆", "💰", "📌", "✅", "❌", "❓", "❗", "🆗", "🆘", "🇻🇳", "💤"
    };

    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout keyArea;
    private final TextView methodBtn;
    private TextView langBtn;
    private float keyTextPx;

    private enum Mode { LETTERS, SYMBOLS, EMOJI }
    private Mode mode = Mode.LETTERS;
    private boolean shift = false;
    private boolean capsLock = false;
    private long lastShiftTap = 0;
    private String methodLabel = "Telex";
    private boolean vietnamese = true;

    public KeyboardPanel(Context ctx, Listener l, int panelWidthPx, int panelHeightPx) {
        super(ctx);
        listener = l;
        keyTextPx = textSizeFor(panelWidthPx, panelHeightPx);
        setOrientation(VERTICAL);
        setBackgroundColor(BG);
        setClickable(true);
        int p = dp(4);
        setPadding(p, p, p, p);
        setLayerType(LAYER_TYPE_HARDWARE, null);

        // Thanh trên: [😀] [dải emoji nhanh ...] [Telex] [✕]  (giữ nguyên chiều cao cũ)
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView emojiBtn = smallButton("😀", v -> {
            mode = mode == Mode.EMOJI ? Mode.LETTERS : Mode.EMOJI;
            buildKeys();
        });
        top.addView(emojiBtn, new LayoutParams(dp(40), dp(32)));

        HorizontalScrollView strip = new HorizontalScrollView(ctx);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout quick = new LinearLayout(ctx);
        quick.setOrientation(HORIZONTAL);
        for (String e : QUICK) {
            TextView t = emojiKey(e, 20);
            quick.addView(t, new LayoutParams(dp(38), dp(36)));
        }
        strip.addView(quick);
        LayoutParams slp = new LayoutParams(0, dp(36), 1f);
        slp.leftMargin = dp(2);
        slp.rightMargin = dp(4);
        top.addView(strip, slp);

        methodBtn = smallButton(methodLabel, v -> listener.onToggleMethod());
        top.addView(methodBtn, new LayoutParams(dp(60), dp(32)));
        TextView close = smallButton("✕", v -> listener.onClose());
        LayoutParams clp = new LayoutParams(dp(40), dp(32));
        clp.leftMargin = dp(4);
        top.addView(close, clp);
        addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        keyArea = new LinearLayout(ctx);
        keyArea.setOrientation(VERTICAL);
        addView(keyArea, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        buildKeys();
    }

    // ---------------- API ----------------

    private float textSizeFor(int w, int h) {
        float rowH = Math.max(1, (h - dp(48)) / 5f);
        float keyW = Math.max(1, w / 10f);
        return Math.min(rowH * 0.42f, keyW * 0.5f);
    }

    /** Khung app đổi kích thước (xoay màn hình...). */
    public void resizeFor(int w, int h) {
        float n = textSizeFor(w, h);
        if (Math.abs(n - keyTextPx) > 0.5f) { keyTextPx = n; buildKeys(); }
    }

    public void setMethodLabel(String s) { methodLabel = s; methodBtn.setText(s); }

    public void setVietnamese(boolean v) {
        vietnamese = v;
        if (langBtn != null) langBtn.setText(v ? "VI" : "EN");
    }

    /** Về lại bàn phím chữ mỗi lần mở. */
    public void resetLayout() {
        if (mode != Mode.LETTERS || shift) { mode = Mode.LETTERS; shift = false; buildKeys(); }
    }

    // ---------------- dựng phím ----------------

    private void buildKeys() {
        keyArea.removeAllViews();
        if (mode == Mode.EMOJI) { buildEmoji(); return; }
        String[][] rows = mode == Mode.SYMBOLS ? SYMBOLS : LETTERS;
        boolean upper = mode == Mode.LETTERS && (shift || capsLock);
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = newRow();
            if (r == 2) row.setPadding(dp(14), 0, dp(14), 0);
            if (r == 3) {
                TextView sh = key(mode == Mode.SYMBOLS ? "…" : (capsLock ? "⇪" : "⇧"), KEY_SPECIAL, v -> {
                    if (mode == Mode.SYMBOLS) { listener.onChar('…'); return; }
                    onShift();
                });
                if (shift || capsLock) sh.setTextColor(ACCENT);
                row.addView(sh, weight(1.5f));
            }
            for (String s : rows[r]) {
                String label = upper ? s.toUpperCase() : s;
                row.addView(key(label, KEY, v -> {
                    listener.onChar(label.charAt(0));
                    if (shift && !capsLock) { shift = false; buildKeys(); }
                }), weight(1f));
            }
            if (r == 3) row.addView(backspaceKey(), weight(1.5f));
            keyArea.addView(row, rowParams());
        }
        keyArea.addView(bottomRow(), rowParams());
    }

    private void buildEmoji() {
        ScrollView sv = new ScrollView(getContext());
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(VERTICAL);
        int cols = 8;
        float size = Math.max(keyTextPx * 1.1f, dp(18));
        for (int i = 0; i < EMOJI.length; i += cols) {
            LinearLayout row = newRow();
            for (int c = 0; c < cols; c++) {
                if (i + c < EMOJI.length) {
                    TextView t = emojiKey(EMOJI[i + c], 0);
                    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                    row.addView(t, new LayoutParams(0, (int) (size * 1.9f), 1f));
                } else {
                    row.addView(new View(getContext()), new LayoutParams(0, 1, 1f));
                }
            }
            grid.addView(row);
        }
        sv.addView(grid);
        keyArea.addView(sv, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 4f));
        keyArea.addView(bottomRow(), rowParams());
    }

    private LinearLayout bottomRow() {
        LinearLayout last = newRow();
        String sw = mode == Mode.LETTERS ? "?123" : "ABC";
        last.addView(key(sw, KEY_SPECIAL, v -> {
            mode = mode == Mode.LETTERS ? Mode.SYMBOLS : Mode.LETTERS;
            buildKeys();
        }), weight(1.4f));
        langBtn = key(vietnamese ? "VI" : "EN", KEY_SPECIAL, v -> listener.onToggleLanguage());
        last.addView(langBtn, weight(1f));
        last.addView(key(",", KEY, v -> listener.onChar(',')), weight(0.8f));
        last.addView(key("dấu cách", KEY, v -> listener.onChar(' ')), weight(3.5f));
        if (mode == Mode.EMOJI) last.addView(backspaceKey(), weight(1.2f));
        else last.addView(key(".", KEY, v -> listener.onChar('.')), weight(0.8f));
        last.addView(key("Xong", ACCENT, v -> listener.onDone()), weight(1.6f));
        return last;
    }

    private void onShift() {
        long now = System.currentTimeMillis();
        if (now - lastShiftTap < 350) { capsLock = true; shift = false; }
        else if (capsLock) { capsLock = false; shift = false; }
        else shift = !shift;
        lastShiftTap = now;
        buildKeys();
    }

    // ---------------- phím ----------------

    @SuppressLint("ClickableViewAccessibility")
    private TextView backspaceKey() {
        TextView bs = key("⌫", KEY_SPECIAL, null);
        final Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            listener.onBackspace();
            handler.postDelayed(repeat[0], 55);
        };
        bs.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.setPressed(true);
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    listener.onBackspace();
                    handler.postDelayed(repeat[0], 400);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.setPressed(false);
                    handler.removeCallbacks(repeat[0]);
                    return true;
            }
            return true;
        });
        return bs;
    }

    /** Phím gửi ký tự ngay lúc chạm xuống (không chờ nhấc tay) để gõ nhanh không bị trễ. */
    @SuppressLint("ClickableViewAccessibility")
    private TextView key(String label, int color, View.OnClickListener action) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.length() > 2 ? keyTextPx * 0.7f : keyTextPx);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(color));
        if (action != null) {
            t.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        action.onClick(v);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        return true;
                }
                return true;
            });
        }
        return t;
    }

    private TextView emojiKey(String e, int sp) {
        TextView t = new TextView(getContext());
        t.setText(e);
        t.setGravity(Gravity.CENTER);
        if (sp > 0) t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(Color.TRANSPARENT));
        t.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            listener.onText(e);
        });
        return t;
    }

    private TextView smallButton(String label, View.OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(KEY_SPECIAL));
        t.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            click.onClick(v);
        });
        return t;
    }

    private android.graphics.drawable.Drawable keyBackground(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(6));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(6));
        return new RippleDrawable(ColorStateList.valueOf(PRESSED), bg, mask);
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

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
