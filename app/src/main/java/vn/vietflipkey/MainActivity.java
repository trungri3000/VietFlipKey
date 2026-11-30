package vn.vietflipkey;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.List;

/** Màn hình cài đặt (dựng bằng code, không cần file layout). */
public class MainActivity extends Activity {

    private TextView statusView;
    private LinearLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences sp = Prefs.get(this);

        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);
        scroll.addView(root);
        setContentView(scroll);
        scroll.setFitsSystemWindows(true);

        TextView title = text("VietFlipKey", 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        root.addView(text("Bàn phím tiếng Việt cho màn hình ngoài Xiaomi Mix Flip, không cần root, không thay Sogou.", 14));

        statusView = text("", 15);
        statusView.setPadding(0, dp(12), 0, dp(4));
        root.addView(statusView);

        Button open = new Button(this);
        open.setText("Mở Cài đặt Trợ năng");
        open.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(open);
        root.addView(text("Tìm \"VietFlipKey\" trong danh sách (thường nằm ở mục Ứng dụng đã tải xuống) và bật lên.", 13));

        Button overlay = new Button(this);
        overlay.setText("Cho phép hiển thị trên ứng dụng khác (dự phòng)");
        overlay.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:" + getPackageName()))));
        root.addView(overlay);

        section("Kiểu gõ");
        RadioGroup method = new RadioGroup(this);
        RadioButton telex = radio("Telex (aa → â, s → sắc...)", 1);
        RadioButton vni = radio("VNI (a6 → â, 1 → sắc...)", 2);
        method.addView(telex);
        method.addView(vni);
        method.check(Prefs.method(this) == VietEngine.VNI ? 2 : 1);
        method.setOnCheckedChangeListener((g, id) ->
                sp.edit().putInt(Prefs.METHOD, id == 2 ? VietEngine.VNI : VietEngine.TELEX).apply());
        root.addView(method);

        section("Giao diện");
        RadioGroup themes = new RadioGroup(this);
        for (int i = 0; i < Theme.ALL.length; i++) themes.addView(radio(Theme.ALL[i].name, 200 + i));
        themes.check(200 + Prefs.theme(this));
        themes.setOnCheckedChangeListener((g, id) -> sp.edit().putInt(Prefs.THEME, id - 200).apply());
        root.addView(themes);

        section("Tự động");
        for (Object[] t : Prefs.TOGGLES) {
            root.addView(check((String) t[1], (String) t[0], sp.getBoolean((String) t[0], (Boolean) t[2])));
        }
        root.addView(text("Các cài đặt này cũng chỉnh được ngay trên bàn phím: bấm ⚙ ở thanh trên cùng.", 13));

        section("Thử gõ");
        EditText test = new EditText(this);
        test.setHint("Chạm vào đây ở màn hình ngoài để thử");
        root.addView(test);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean on = isServiceOn();
        statusView.setText(on ? "✅ Dịch vụ đang BẬT" : "⚠️ Dịch vụ đang TẮT - bấm nút bên dưới để bật");
    }

    private boolean isServiceOn() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName me = new ComponentName(this, VietKeyService.class);
        for (String s : enabled.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (me.equals(c)) return true;
        }
        return false;
    }

    private void section(String s) {
        TextView t = text(s, 16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(20), 0, dp(4));
        root.addView(t);
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        return t;
    }

    private RadioButton radio(String s, int id) {
        RadioButton r = new RadioButton(this);
        r.setText(s);
        r.setId(id);
        return r;
    }

    private CheckBox check(String s, String key, boolean value) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setChecked(value);
        c.setOnCheckedChangeListener((v, on) -> Prefs.get(this).edit().putBoolean(key, on).apply());
        return c;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
