package vn.vietflipkey;

import android.content.Context;
import android.content.SharedPreferences;

/** Cài đặt dùng chung giữa màn hình cài đặt, bàn phím và dịch vụ trợ năng. */
public final class Prefs {
    private static final String NAME = "vfk";

    public static final String METHOD = "method";              // 0 Telex, 1 VNI
    public static final String COVER_ONLY = "cover_only";      // chỉ hiện ở màn hình gần vuông
    public static final String THEME = "theme";                // chỉ số trong Theme.ALL
    public static final String AUTO_CAP = "auto_cap";          // tự viết hoa đầu câu
    public static final String AUTO_RESTORE = "auto_restore";  // tự khôi phục từ gõ sai dấu (từ tiếng Anh)
    public static final String DOUBLE_SPACE = "double_space";  // nhấn đúp dấu cách -> ". "
    public static final String HAPTIC = "haptic";              // rung khi gõ
    public static final String NUMBER_ROW = "number_row";      // hiện hàng số
    public static final String MODERN_TONE = "modern_tone";    // bỏ dấu kiểu mới: hoà, khoẻ, thuỷ
    public static final String GIPHY_KEY = "giphy_key";        // API key GIPHY của người dùng

    // Các khoá cũ (giữ để không lỗi khi nâng cấp)
    public static final String HIDE_SYS_IME = "hide_sys_ime";
    public static final String AUTO_OPEN = "auto_open";
    public static final String HEIGHT_PCT = "height_pct";
    public static final String PUSH_UP = "push_up";
    public static final String FORCE_IME = "force_ime";
    public static final String FORCE_IME_ID = "force_ime_id";

    private Prefs() {}

    public static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static int method(Context c) { return get(c).getInt(METHOD, VietEngine.TELEX); }
    public static boolean coverOnly(Context c) { return get(c).getBoolean(COVER_ONLY, true); }
    public static int theme(Context c) { return get(c).getInt(THEME, 0); }
    public static boolean autoCap(Context c) { return get(c).getBoolean(AUTO_CAP, true); }
    public static boolean autoRestore(Context c) { return get(c).getBoolean(AUTO_RESTORE, true); }
    public static boolean doubleSpace(Context c) { return get(c).getBoolean(DOUBLE_SPACE, true); }
    public static boolean haptic(Context c) { return get(c).getBoolean(HAPTIC, true); }
    public static boolean numberRow(Context c) { return get(c).getBoolean(NUMBER_ROW, true); }
    public static boolean modernTone(Context c) { return get(c).getBoolean(MODERN_TONE, false); }
    public static String giphyKey(Context c) { return get(c).getString(GIPHY_KEY, "").trim(); }

    public static boolean hideSysIme(Context c) { return get(c).getBoolean(HIDE_SYS_IME, true); }
    public static boolean autoOpen(Context c) { return get(c).getBoolean(AUTO_OPEN, true); }
    public static int heightPct(Context c) { return get(c).getInt(HEIGHT_PCT, 52); }
    public static boolean pushUp(Context c) { return get(c).getBoolean(PUSH_UP, true); }
    public static boolean forceIme(Context c) { return get(c).getBoolean(FORCE_IME, false); }
    public static String forceImeId(Context c) {
        return get(c).getString(FORCE_IME_ID, "com.vng.inputmethod.labankey/.LatinIME");
    }

    /** Các tuỳ chọn bật/tắt hiển thị trong trang cài đặt (khoá, tên, mặc định). */
    public static final Object[][] TOGGLES = {
            {AUTO_CAP, "Tự động viết hoa đầu câu", true},
            {AUTO_RESTORE, "Tự động sửa từ gõ sai dấu (giữ nguyên từ tiếng Anh)", true},
            {DOUBLE_SPACE, "Nhấn đúp dấu cách để thêm dấu chấm", true},
            {MODERN_TONE, "Bỏ dấu kiểu mới (hoà, khoẻ, thuỷ)", false},
            {NUMBER_ROW, "Hiện hàng số", true},
            {HAPTIC, "Rung khi gõ phím", true},
            {COVER_ONLY, "Chỉ dùng ở màn hình ngoài", true},
    };
}
