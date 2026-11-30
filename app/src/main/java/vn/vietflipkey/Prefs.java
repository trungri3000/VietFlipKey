package vn.vietflipkey;

import android.content.Context;
import android.content.SharedPreferences;

/** Cài đặt dùng chung giữa màn hình cài đặt và dịch vụ trợ năng. */
public final class Prefs {
    private static final String NAME = "vfk";

    public static final String METHOD = "method";              // 0 Telex, 1 VNI
    public static final String COVER_ONLY = "cover_only";      // chỉ hiện ở màn hình gần vuông
    public static final String HIDE_SYS_IME = "hide_sys_ime";  // ẩn Sogou khi ở màn hình ngoài
    public static final String AUTO_OPEN = "auto_open";        // tự mở bàn phím khi chạm ô nhập
    public static final String HEIGHT_PCT = "height_pct";      // chiều cao bàn phím (% màn hình)
    public static final String PUSH_UP = "push_up";            // đè lên Sogou để app tự đẩy ô nhập lên
    public static final String FORCE_IME = "force_ime";        // thử chuyển bàn phím hệ thống
    public static final String FORCE_IME_ID = "force_ime_id";

    private Prefs() {}

    public static SharedPreferences get(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static int method(Context c) { return get(c).getInt(METHOD, VietEngine.TELEX); }
    public static boolean coverOnly(Context c) { return get(c).getBoolean(COVER_ONLY, true); }
    public static boolean hideSysIme(Context c) { return get(c).getBoolean(HIDE_SYS_IME, true); }
    public static boolean autoOpen(Context c) { return get(c).getBoolean(AUTO_OPEN, true); }
    public static int heightPct(Context c) { return get(c).getInt(HEIGHT_PCT, 52); }
    public static boolean pushUp(Context c) { return get(c).getBoolean(PUSH_UP, true); }
    public static boolean forceIme(Context c) { return get(c).getBoolean(FORCE_IME, false); }
    public static String forceImeId(Context c) {
        return get(c).getString(FORCE_IME_ID, "com.vng.inputmethod.labankey/.LatinIME");
    }
}
