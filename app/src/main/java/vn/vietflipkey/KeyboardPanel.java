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
 * Bàn phím tự vẽ. Thanh trên cùng giống Gboard: menu, dán, emoji, GIF, cài đặt, micro, ẩn. Phím phản hồi ngay khi chạm (ACTION_DOWN) cho cảm giác mượt.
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
        void onPaste();
        void onOpenSettings();
        void onUseSogou();       // micro / GIF: tạm nhường cho Sogou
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

    private static final String[] KAOMOJI = {
            "(^_^)", "(^o^)", "(≧▽≦)", "(╥_╥)", "(T_T)", "(>_<)", "(¬_¬)", "(•‿•)",
            "(◕‿◕)", "(｡♥‿♥｡)", "(づ｡◕‿‿◕｡)づ", "ʕ•ᴥ•ʔ", "(ㆆ_ㆆ)", "¯\\_(ツ)_/¯", "(╯°□°)╯︵ ┻━┻", "(ง •̀_•́)ง",
            "(～￣▽￣)～", "(⌐■_■)", "(o_O)", "(-_-;)", "(^_−)☆", "(っ˘ω˘ς )", "♡", "★"
    };

    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout keyArea;
    private final TextView methodBtn;
    private TextView langBtn;
    private float keyTextPx;

    private enum Mode { LETTERS, SYMBOLS, EMOJI, KAOMOJI, MENU }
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

        // Thanh trên giống Gboard: [⊞ menu] [📋 dán] [😊 emoji] [GIF] [⚙]  ...  [🎤] [⌄ ẩn]
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(toolButton("⊞", v -> toggleMode(Mode.MENU)), toolParams());
        top.addView(toolButton("📋", v -> listener.onPaste()), toolParams());
        top.addView(toolButton("😊", v -> toggleMode(Mode.EMOJI)), toolParams());
        top.addView(toolButton("GIF", v -> listener.onUseSogou()), toolParams());
        top.addView(toolButton("⚙", v -> listener.onOpenSettings()), toolParams());
        top.addView(new View(ctx), new LayoutParams(0, 1, 1f));
        top.addView(toolButton("🎤", v -> listener.onUseSogou()), toolParams());
        top.addView(toolButton("⌄", v -> listener.onDone()), toolParams());
        methodBtn = new TextView(ctx); // nhãn Telex/VNI hiển thị trong menu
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

    public void setMethodLabel(String s) {
        methodLabel = s;
        methodBtn.setText(s);
        if (mode == Mode.MENU) buildKeys();
    }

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
        if (mode == Mode.EMOJI || mode == Mode.KAOMOJI) { buildEmoji(); return; }
        if (mode == Mode.MENU) { buildMenu(); return; }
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

    private void toggleMode(Mode m) {
        mode = mode == m ? Mode.LETTERS : m;
        buildKeys();
    }

    private void buildEmoji() {
        // Thẻ chọn: Emoji | Kaomoji | GIF (GIF dùng kho của Sogou)
        LinearLayout tabs = newRow();
        tabs.addView(tab("😀 Emoji", mode == Mode.EMOJI, v -> { mode = Mode.EMOJI; buildKeys(); }), weight(1f));
        tabs.addView(tab("(^_^) Kaomoji", mode == Mode.KAOMOJI, v -> { mode = Mode.KAOMOJI; buildKeys(); }), weight(1f));
        tabs.addView(tab("GIF", false, v -> listener.onUseSogou()), weight(1f));
        keyArea.addView(tabs, new LayoutParams(LayoutParams.MATCH_PARENT, dp(32)));

        ScrollView sv = new ScrollView(getContext());
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(VERTICAL);
        boolean kao = mode == Mode.KAOMOJI;
        String[] items = kao ? KAOMOJI : EMOJI;
        int cols = kao ? 3 : 8;
        float size = kao ? Math.max(keyTextPx * 0.6f, dp(12)) : Math.max(keyTextPx * 1.1f, dp(18));
        int rowH = kao ? (int) (size * 2.6f) : (int) (size * 1.9f);
        for (int i = 0; i < items.length; i += cols) {
            LinearLayout row = newRow();
            for (int c = 0; c < cols; c++) {
                if (i + c < items.length) {
                    TextView t = emojiKey(items[i + c], 0);
                    t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                    if (kao) t.setTextColor(Color.WHITE);
                    row.addView(t, new LayoutParams(0, rowH, 1f));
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

    /** Menu ứng dụng (nút ⊞): các chức năng dạng ô lớn. */
    private void buildMenu() {
        String[][] items = {
                {"⌨", "Kiểu gõ: " + methodLabel},
                {"🌐", vietnamese ? "Tiếng Việt" : "English"},
                {"😊", "Emoji"},
                {"📋", "Dán"},
                {"#", "Ký hiệu"},
                {"🎤", "Giọng nói (Sogou)"},
                {"⚙", "Cài đặt"},
                {"⌄", "Ẩn bàn phím"},
        };
        View.OnClickListener[] actions = {
                v -> { listener.onToggleMethod(); buildKeys(); },
                v -> { listener.onToggleLanguage(); buildKeys(); },
                v -> { mode = Mode.EMOJI; buildKeys(); },
                v -> { mode = Mode.LETTERS; buildKeys(); listener.onPaste(); },
                v -> { mode = Mode.SYMBOLS; buildKeys(); },
                v -> listener.onUseSogou(),
                v -> listener.onOpenSettings(),
                v -> listener.onDone(),
        };
        for (int r = 0; r < 2; r++) {
            LinearLayout row = newRow();
            for (int c = 0; c < 4; c++) {
                int i = r * 4 + c;
                row.addView(menuTile(items[i][0], items[i][1], actions[i]), weight(1f));
            }
            keyArea.addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 2f));
        }
        keyArea.addView(bottomRow(), rowParams());
    }

    private TextView menuTile(String icon, String label, View.OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(icon + "\n" + label);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(keyTextPx * 0.55f, dp(11)));
        t.setBackground(keyBackground(KEY_SPECIAL));
        t.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            click.onClick(v);
        });
        return t;
    }

    private TextView tab(String label, boolean selected, View.OnClickListener click) {
        TextView t = smallButton(label, click);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        if (selected) t.setTextColor(ACCENT);
        return t;
    }

    private TextView toolButton(String label, View.OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextColor(Color.parseColor("#E0E0E0"));
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, label.length() > 2 ? 13 : 18);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(Color.TRANSPARENT));
        t.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            click.onClick(v);
        });
        return t;
    }

    private LayoutParams toolParams() {
        LayoutParams lp = new LayoutParams(dp(40), dp(36));
        lp.rightMargin = dp(2);
        return lp;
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
        if (mode == Mode.EMOJI || mode == Mode.KAOMOJI) last.addView(backspaceKey(), weight(1.2f));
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
