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
        void onSettingsChanged();
        void onGif(String asset, boolean share);   // share = gửi bằng chia sẻ thay vì dán
        void onVoiceStart();
        void onVoiceStop();
    }

    // Màu lấy từ giao diện đang chọn (Theme)
    private int BG, KEY, KEY_SPECIAL, ACCENT, PRESSED, TEXT, TEXT_DIM;
    private boolean haptic = true;
    private boolean numberRow = true;

    private void loadSettings() {
        Theme t = Theme.get(Prefs.theme(getContext()));
        BG = t.bg; KEY = t.key; KEY_SPECIAL = t.keySpecial; ACCENT = t.accent;
        PRESSED = t.pressed; TEXT = t.text; TEXT_DIM = t.textDim;
        haptic = Prefs.haptic(getContext());
        numberRow = Prefs.numberRow(getContext());
    }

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
    private final LinearLayout top;
    private TextView langBtn;
    private float keyTextPx;

    private enum Mode { LETTERS, SYMBOLS, EMOJI, KAOMOJI, GIF, MENU, SETTINGS, VOICE }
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
        loadSettings();
        setOrientation(VERTICAL);
        setBackgroundColor(BG);
        setClickable(true);
        int p = dp(4);
        setPadding(p, p, p, p);
        setLayerType(LAYER_TYPE_HARDWARE, null);

        top = new LinearLayout(ctx);
        top.setOrientation(HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        methodBtn = new TextView(ctx); // nhãn Telex/VNI hiển thị trong menu
        buildTop();
        addView(top, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        keyArea = new LinearLayout(ctx);
        keyArea.setOrientation(VERTICAL);
        addView(keyArea, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));
        buildKeys();
    }

    /** Thanh trên giống Gboard: [⊞ menu] [📋 dán] [😊 emoji] [GIF] [⚙]  ...  [🎤] [⌄ ẩn] */
    private void buildTop() {
        top.removeAllViews();
        top.addView(toolButton("⊞", v -> toggleMode(Mode.MENU)), toolParams());
        top.addView(toolButton("📋", v -> listener.onPaste()), toolParams());
        top.addView(toolButton("😊", v -> toggleMode(Mode.EMOJI)), toolParams());
        top.addView(toolButton("GIF", v -> toggleMode(Mode.GIF)), toolParams());
        top.addView(toolButton("⚙", v -> toggleMode(Mode.SETTINGS)), toolParams());
        top.addView(new View(getContext()), new LayoutParams(0, 1, 1f));
        top.addView(toolButton("🎤", v -> listener.onVoiceStart()), toolParams());
        top.addView(toolButton("⌄", v -> listener.onDone()), toolParams());
    }

    /** Đọc lại cài đặt (giao diện, hàng số, rung) và vẽ lại bàn phím. */
    public void reloadSettings() {
        loadSettings();
        setBackgroundColor(BG);
        buildTop();
        buildKeys();
    }

    /** Tự viết hoa: dịch vụ báo khi con trỏ đang ở đầu câu. */
    public void setAutoShift(boolean want) {
        if (capsLock || mode != Mode.LETTERS || shift == want) return;
        shift = want;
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

    private final java.util.List<android.graphics.drawable.AnimatedImageDrawable> playing = new java.util.ArrayList<>();

    private void stopGifs() {
        for (android.graphics.drawable.AnimatedImageDrawable a : playing) a.stop();
        playing.clear();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopGifs();
    }

    private void buildKeys() {
        stopGifs();
        keyArea.removeAllViews();
        if (mode == Mode.EMOJI || mode == Mode.KAOMOJI) { buildEmoji(); return; }
        if (mode == Mode.MENU) { buildMenu(); return; }
        if (mode == Mode.SETTINGS) { buildSettings(); return; }
        if (mode == Mode.GIF) { buildGif(); return; }
        if (mode == Mode.VOICE) { buildVoice(); return; }
        String[][] rows = mode == Mode.SYMBOLS ? SYMBOLS : LETTERS;
        boolean upper = mode == Mode.LETTERS && (shift || capsLock);
        int first = (mode == Mode.LETTERS && !numberRow) ? 1 : 0;
        for (int r = first; r < rows.length; r++) {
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
                    boolean was = shift && !capsLock;
                    if (was) shift = false;
                    listener.onChar(label.charAt(0));   // dịch vụ có thể bật lại shift (đầu câu)
                    if (was && !shift) buildKeys();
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
        tabs.addView(tab("GIF", mode == Mode.GIF, v -> { mode = Mode.GIF; buildKeys(); }), weight(1f));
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
                    if (kao) t.setTextColor(TEXT);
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

    /** Bảng GIF riêng của VietFlip (vẽ sẵn trong app, không cần mạng). Chạm = dán, giữ = chia sẻ. */
    private void buildGif() {
        LinearLayout tabs = newRow();
        tabs.addView(tab("😀 Emoji", false, v -> { mode = Mode.EMOJI; buildKeys(); }), weight(1f));
        tabs.addView(tab("(^_^) Kaomoji", false, v -> { mode = Mode.KAOMOJI; buildKeys(); }), weight(1f));
        tabs.addView(tab("GIF", true, v -> {}), weight(1f));
        keyArea.addView(tabs, new LayoutParams(LayoutParams.MATCH_PARENT, dp(32)));

        ScrollView sv = new ScrollView(getContext());
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout grid = new LinearLayout(getContext());
        grid.setOrientation(VERTICAL);
        String[] names;
        try { names = getContext().getAssets().list("gifs"); } catch (Exception e) { names = new String[0]; }
        if (names == null) names = new String[0];
        java.util.Arrays.sort(names);
        int cols = 4;
        int cell = Math.max(dp(56), (getWidth() > 0 ? getWidth() : dp(320)) / cols - dp(6));
        for (int i = 0; i < names.length; i += cols) {
            LinearLayout row = newRow();
            for (int c = 0; c < cols; c++) {
                if (i + c >= names.length) { row.addView(new View(getContext()), new LayoutParams(0, 1, 1f)); continue; }
                final String asset = "gifs/" + names[i + c];
                android.widget.ImageView iv = new android.widget.ImageView(getContext());
                iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                iv.setPadding(dp(3), dp(3), dp(3), dp(3));
                iv.setBackground(keyBackground(Color.TRANSPARENT));
                try {
                    android.graphics.drawable.Drawable dr = android.graphics.ImageDecoder.decodeDrawable(
                            android.graphics.ImageDecoder.createSource(getContext().getAssets(), asset));
                    iv.setImageDrawable(dr);
                    if (dr instanceof android.graphics.drawable.AnimatedImageDrawable) {
                        android.graphics.drawable.AnimatedImageDrawable a = (android.graphics.drawable.AnimatedImageDrawable) dr;
                        a.start();
                        playing.add(a);
                    }
                } catch (Exception ignored) {}
                iv.setOnClickListener(v -> { tap(v); listener.onGif(asset, false); });
                iv.setOnLongClickListener(v -> { tap(v); listener.onGif(asset, true); return true; });
                row.addView(iv, new LayoutParams(0, cell, 1f));
            }
            grid.addView(row);
        }
        sv.addView(grid);
        keyArea.addView(sv, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 4f));
        keyArea.addView(bottomRow(), rowParams());
    }

    // ---------------- giọng nói ----------------

    private TextView voiceText;
    private View voiceDot;

    /** Dịch vụ gọi khi bắt đầu nghe. */
    public void showVoice() {
        mode = Mode.VOICE;
        buildKeys();
    }

    public void setVoiceText(String s, boolean listening) {
        if (voiceText != null) voiceText.setText(s);
        if (voiceDot != null) voiceDot.setAlpha(listening ? 1f : 0.4f);
    }

    public void hideVoice() {
        if (mode == Mode.VOICE) { mode = Mode.LETTERS; buildKeys(); }
    }

    private void buildVoice() {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(VERTICAL);
        box.setGravity(Gravity.CENTER);
        TextView mic = new TextView(getContext());
        mic.setText("🎤");
        mic.setGravity(Gravity.CENTER);
        mic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(ACCENT);
        mic.setBackground(g);
        box.addView(mic, new LayoutParams(dp(76), dp(76)));
        voiceDot = mic;
        mic.animate().scaleX(1.12f).scaleY(1.12f).setDuration(600).withEndAction(new Runnable() {
            boolean up = false;
            @Override public void run() {
                if (!mic.isAttachedToWindow()) return;
                float s = up ? 1.12f : 1f; up = !up;
                mic.animate().scaleX(s).scaleY(s).setDuration(600).withEndAction(this).start();
            }
        }).start();
        voiceText = new TextView(getContext());
        voiceText.setText("Đang nghe... hãy nói tiếng Việt");
        voiceText.setTextColor(TEXT);
        voiceText.setGravity(Gravity.CENTER);
        voiceText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        voiceText.setPadding(dp(12), dp(12), dp(12), dp(4));
        box.addView(voiceText);
        keyArea.addView(box, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 4f));
        LinearLayout row = newRow();
        row.addView(key("Dừng nói", ACCENT, v -> listener.onVoiceStop()), weight(1f));
        keyArea.addView(row, rowParams());
    }

    /** Menu ứng dụng (nút ⊞): các chức năng dạng ô lớn. */
    private void buildMenu() {
        String[][] items = {
                {"⌨", "Kiểu gõ: " + methodLabel},
                {"🌐", vietnamese ? "Tiếng Việt" : "English"},
                {"中", "Bàn phím Sogou"},
                {"📋", "Dán"},
                {"#", "Ký hiệu"},
                {"🎤", "Giọng nói"},
                {"⚙", "Cài đặt"},
                {"⌄", "Ẩn bàn phím"},
        };
        View.OnClickListener[] actions = {
                v -> { listener.onToggleMethod(); buildKeys(); },
                v -> { listener.onToggleLanguage(); buildKeys(); },
                v -> listener.onUseSogou(),
                v -> { mode = Mode.LETTERS; buildKeys(); listener.onPaste(); },
                v -> { mode = Mode.SYMBOLS; buildKeys(); },
                v -> listener.onVoiceStart(),
                v -> { mode = Mode.SETTINGS; buildKeys(); },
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
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(keyTextPx * 0.55f, dp(11)));
        t.setBackground(keyBackground(KEY_SPECIAL));
        t.setOnClickListener(v -> {
            tap(v);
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
        t.setTextColor(TEXT_DIM);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, label.length() > 2 ? 13 : 18);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(Color.TRANSPARENT));
        t.setOnClickListener(v -> {
            tap(v);
            click.onClick(v);
        });
        return t;
    }

    private LayoutParams toolParams() {
        LayoutParams lp = new LayoutParams(dp(40), dp(36));
        lp.rightMargin = dp(2);
        return lp;
    }

    /** Trang cài đặt ngay trong bàn phím: giao diện, kiểu gõ, các chế độ tự động. */
    private void buildSettings() {
        android.content.SharedPreferences sp = Prefs.get(getContext());
        ScrollView sv = new ScrollView(getContext());
        sv.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(getContext());
        list.setOrientation(VERTICAL);
        list.setPadding(dp(6), 0, dp(6), dp(6));

        list.addView(sectionTitle("Giao diện"));
        LinearLayout swatches = newRow();
        int cur = Prefs.theme(getContext());
        for (int i = 0; i < Theme.ALL.length; i++) {
            final int idx = i;
            swatches.addView(swatch(Theme.ALL[i], i == cur, v -> {
                sp.edit().putInt(Prefs.THEME, idx).apply();
                reloadSettings();
                listener.onSettingsChanged();
            }), new LayoutParams(0, dp(58), 1f));
        }
        list.addView(swatches);

        list.addView(sectionTitle("Kiểu gõ"));
        LinearLayout methods = newRow();
        boolean telex = methodLabel.equals("Telex");
        methods.addView(pill("Telex", telex, v -> { if (!methodLabel.equals("Telex")) listener.onToggleMethod(); buildKeys(); }), weight(1f));
        methods.addView(pill("VNI", !telex, v -> { if (!methodLabel.equals("VNI")) listener.onToggleMethod(); buildKeys(); }), weight(1f));
        list.addView(methods, new LayoutParams(LayoutParams.MATCH_PARENT, dp(38)));

        list.addView(sectionTitle("Tự động"));
        for (Object[] t : Prefs.TOGGLES) {
            final String key = (String) t[0];
            boolean on = sp.getBoolean(key, (Boolean) t[2]);
            list.addView(toggleRow((String) t[1], on, v -> {
                sp.edit().putBoolean(key, !sp.getBoolean(key, (Boolean) t[2])).apply();
                reloadSettings();          // vẽ lại (hàng số, rung) và giữ nguyên trang cài đặt
                listener.onSettingsChanged();
            }));
        }

        TextView more = toggleRow("Mở cài đặt đầy đủ  ›", false, v -> listener.onOpenSettings());
        list.addView(more);

        sv.addView(list);
        keyArea.addView(sv, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 4f));
        keyArea.addView(bottomRow(), rowParams());
    }

    private TextView sectionTitle(String s) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(ACCENT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setPadding(dp(4), dp(8), 0, dp(4));
        return t;
    }

    private TextView toggleRow(String label, boolean on, View.OnClickListener click) {
        TextView t = new TextView(getContext());
        boolean link = label.endsWith("›");
        t.setText(link ? label : label + "\n" + (on ? "● Bật" : "○ Tắt"));
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t.setPadding(dp(10), dp(8), dp(10), dp(8));
        t.setBackground(keyBackground(on ? KEY : KEY_SPECIAL));
        if (on) t.setCompoundDrawablePadding(dp(4));
        t.setOnClickListener(v -> { tap(v); click.onClick(v); });
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(2), 0, dp(2));
        t.setLayoutParams(lp);
        if (on) {
            // tô màu chữ "● Bật"
            android.text.SpannableString ss = new android.text.SpannableString(t.getText());
            int i = ss.toString().lastIndexOf("● Bật");
            if (i >= 0) ss.setSpan(new android.text.style.ForegroundColorSpan(ACCENT), i, ss.length(), 0);
            t.setText(ss);
        }
        return t;
    }

    private TextView pill(String label, boolean selected, View.OnClickListener click) {
        TextView t = smallButton(label, click);
        if (selected) {
            t.setBackground(keyBackground(ACCENT));
            t.setTextColor(Color.WHITE);
        }
        return t;
    }

    private View swatch(Theme th, boolean selected, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(VERTICAL);
        box.setGravity(Gravity.CENTER);
        View color = new View(getContext());
        GradientDrawable g = new GradientDrawable();
        g.setColor(th.bg);
        g.setCornerRadius(dp(8));
        g.setStroke(dp(selected ? 3 : 1), selected ? ACCENT : th.key);
        color.setBackground(g);
        box.addView(color, new LayoutParams(dp(34), dp(28)));
        TextView name = new TextView(getContext());
        name.setText(th.name);
        name.setTextColor(selected ? ACCENT : TEXT_DIM);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        box.addView(name);
        box.setOnClickListener(v -> { tap(v); click.onClick(v); });
        return box;
    }

    private void tap(View v) {
        if (haptic) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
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
        if (mode == Mode.EMOJI || mode == Mode.KAOMOJI || mode == Mode.GIF) last.addView(backspaceKey(), weight(1.2f));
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
                    tap(view);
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
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.length() > 2 ? keyTextPx * 0.7f : keyTextPx);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(color));
        if (action != null) {
            t.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        tap(v);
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
            tap(v);
            listener.onText(e);
        });
        return t;
    }

    private TextView smallButton(String label, View.OnClickListener click) {
        TextView t = new TextView(getContext());
        t.setText(label);
        t.setTextColor(TEXT);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setIncludeFontPadding(false);
        t.setBackground(keyBackground(KEY_SPECIAL));
        t.setOnClickListener(v -> {
            tap(v);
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
