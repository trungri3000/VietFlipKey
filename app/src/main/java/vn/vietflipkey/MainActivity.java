package vn.vietflipkey;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** Màn hình cài đặt: 2 thẻ Chủ đề / Cài đặt, phong cách Material 3. */
public class MainActivity extends AppCompatActivity {

    private static final int REQ_MIC = 7;
    private static final int TAB_THEMES = 1, TAB_SETTINGS = 2;

    private FrameLayout content;
    private BottomNavigationView nav;
    private SharedPreferences sp;
    private int tab = TAB_SETTINGS;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = Prefs.get(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(color(com.google.android.material.R.attr.colorSurface));

        // Tiêu đề
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(8));
        TextView title = text("VietFlipKey", 28, color(com.google.android.material.R.attr.colorOnSurface));
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title);
        header.addView(text("Bàn phím tiếng Việt cho màn hình ngoài", 14,
                color(com.google.android.material.R.attr.colorOnSurfaceVariant)));
        root.addView(header);

        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        nav = new BottomNavigationView(this);
        nav.getMenu().add(0, TAB_THEMES, 0, "Chủ đề bàn phím").setIcon(R.drawable.ic_palette);
        nav.getMenu().add(0, TAB_SETTINGS, 1, "Cài đặt").setIcon(R.drawable.ic_settings);
        nav.setSelectedItemId(TAB_SETTINGS);
        nav.setOnItemSelectedListener(item -> {
            tab = item.getItemId();
            render();
            return true;
        });
        root.addView(nav);
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            header.setPadding(dp(20), bars.top + dp(18), dp(20), dp(8));
            nav.setPadding(0, 0, 0, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        content.removeAllViews();
        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(4), dp(16), dp(24));
        sv.addView(list);
        content.addView(sv);
        if (tab == TAB_THEMES) buildThemes(list); else buildSettings(list);
    }

    // =============== THẺ CÀI ĐẶT ===============

    private void buildSettings(LinearLayout list) {
        list.addView(statusCard());

        section(list, "Kiểu gõ");
        LinearLayout g1 = group(list);
        String m = Prefs.method(this) == VietEngine.VNI ? "VNI" : "Telex";
        g1.addView(row("⌨️", "#E8F0FE", "Kiểu gõ", m, null, v -> pickMethod()));
        g1.addView(switchRow("🔤", "#FCE8E6", "Bỏ dấu kiểu mới", "hoà, khoẻ, thuỷ thay vì hòa, khỏe, thủy",
                Prefs.MODERN_TONE, false));

        section(list, "Gõ tự động");
        LinearLayout g2 = group(list);
        g2.addView(switchRow("🅰️", "#E6F4EA", "Tự động viết hoa", "Viết hoa chữ đầu câu và sau dấu . ! ?",
                Prefs.AUTO_CAP, true));
        g2.addView(switchRow("✨", "#FEF7E0", "Tự động sửa từ gõ sai dấu",
                "Giữ nguyên từ tiếng Anh: gõ \"case\" không thành \"cáe\"", Prefs.AUTO_RESTORE, true));
        g2.addView(switchRow("⏺️", "#F3E8FD", "Nhấn đúp dấu cách", "Tự thêm dấu chấm và dấu cách",
                Prefs.DOUBLE_SPACE, true));

        section(list, "Bàn phím");
        LinearLayout g3 = group(list);
        g3.addView(switchRow("🔢", "#E8F0FE", "Hàng phím số", "Hiện hàng số 1-0 trên cùng", Prefs.NUMBER_ROW, true));
        g3.addView(switchRow("📳", "#FCE8E6", "Rung khi gõ", "Phản hồi rung nhẹ mỗi lần chạm phím", Prefs.HAPTIC, true));
        g3.addView(row("🎨", "#E6F4EA", "Chủ đề bàn phím", Theme.get(Prefs.theme(this)).name, null,
                v -> nav.setSelectedItemId(TAB_THEMES)));

        section(list, "Giọng nói và GIF");
        LinearLayout g4 = group(list);
        boolean mic = checkMic();
        g4.addView(row("🎤", "#FEF7E0", "Nhập bằng giọng nói",
                mic ? "Đã cấp quyền micro - bấm 🎤 trên bàn phím" : "Chạm để cấp quyền micro",
                null, v -> { if (!checkMic()) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC); }));
        String key = Prefs.giphyKey(this);
        g4.addView(row("🎞️", "#F3E8FD", "Thư viện GIF (GIPHY)",
                key.isEmpty() ? "Chưa có API key - chạm để nhập (miễn phí)" : "Đã có API key ••••" + key.substring(Math.max(0, key.length() - 4)),
                null, v -> editGiphyKey()));
        g4.addView(row("⭐", "#E6F4EA", "Sticker riêng của VietFlip",
                "16 sticker có sẵn, không cần mạng (thẻ ⭐ VietFlip trong bảng GIF)", null, null));

        section(list, "Ngân hàng");
        LinearLayout gb = group(list);
        gb.addView(row("🏦", "#FEF7E0", "Dùng app ngân hàng",
                "App ngân hàng chặn khi dịch vụ trợ năng đang bật. Mở bàn phím, bấm ⊞ → 🏦 Tắt cho ngân hàng, rồi dùng ngân hàng.",
                null, null));
        gb.addView(row("⚡", "#E6F4EA", "Phím tắt bật/tắt nhanh",
                "Đặt phím tắt để giữ 2 phím âm lượng là bật/tắt VietFlipKey — bật lại sau khi xong ngân hàng", null,
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));

        section(list, "Nâng cao");
        LinearLayout g5 = group(list);
        g5.addView(switchRow("📱", "#E8F0FE", "Chỉ dùng ở màn hình ngoài",
                "Tắt để dùng VietFlip cả ở màn hình trong", Prefs.COVER_ONLY, true));
        g5.addView(row("♿", "#E6F4EA", "Cài đặt trợ năng", "Bật hoặc tắt dịch vụ VietFlipKey", null,
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        g5.addView(row("🪟", "#FCE8E6", "Hiển thị trên ứng dụng khác",
                Settings.canDrawOverlays(this) ? "Đã cho phép (dự phòng)" : "Dự phòng khi màn hình chặn bàn phím", null,
                v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())))));

        section(list, "Thử gõ");
        TextInputLayout til = new TextInputLayout(this, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        til.setHint("Chạm vào đây ở màn hình ngoài để thử");
        TextInputEditText et = new TextInputEditText(til.getContext());
        til.addView(et);
        list.addView(til);

        TextView about = text("VietFlipKey 2.3 · chỉ dùng mạng để tải GIF từ GIPHY, không gửi chữ bạn gõ đi đâu", 12,
                color(com.google.android.material.R.attr.colorOnSurfaceVariant));
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(20), 0, 0);
        list.addView(about);
    }

    private View statusCard() {
        boolean on = isServiceOn();
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(20));
        card.setCardElevation(0);
        card.setStrokeWidth(0);
        card.setCardBackgroundColor(on ? Color.parseColor("#1A73E8") : Color.parseColor("#F9AB00"));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setPadding(dp(20), dp(18), dp(20), dp(18));
        TextView t = text(on ? "✓  Bàn phím đang hoạt động" : "Bàn phím chưa được bật", 18, Color.WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        in.addView(t);
        TextView d = text(on
                ? "Chạm vào ô nhập ở màn hình ngoài, VietFlip sẽ tự hiện thay cho Sogou."
                : "Bật dịch vụ trợ năng VietFlipKey để bắt đầu gõ tiếng Việt ở màn hình ngoài.", 14, Color.WHITE);
        d.setPadding(0, dp(6), 0, 0);
        in.addView(d);
        if (!on) {
            MaterialButton btn = new MaterialButton(this);
            btn.setText("Bật ngay");
            btn.setBackgroundColor(Color.WHITE);
            btn.setTextColor(Color.parseColor("#B06000"));
            btn.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            in.addView(btn, lp);
        }
        card.addView(in);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        card.setLayoutParams(lp);
        return card;
    }

    private void pickMethod() {
        String[] items = {"Telex  (aa → â, s → sắc)", "VNI  (a6 → â, 1 → sắc)"};
        int cur = Prefs.method(this) == VietEngine.VNI ? 1 : 0;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Kiểu gõ")
                .setSingleChoiceItems(items, cur, (d, which) -> {
                    sp.edit().putInt(Prefs.METHOD, which == 1 ? VietEngine.VNI : VietEngine.TELEX).apply();
                    d.dismiss();
                    render();
                })
                .show();
    }

    /** Hộp thoại nhập API key GIPHY, kèm hướng dẫn lấy key miễn phí. */
    private void editGiphyKey() {
        TextInputLayout til = new TextInputLayout(this, null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        til.setHint("GIPHY API key");
        TextInputEditText et = new TextInputEditText(til.getContext());
        et.setSingleLine(true);
        et.setText(Prefs.giphyKey(this));
        til.addView(et);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(text("1. Mở developers.giphy.com và đăng ký (miễn phí)\n"
                + "2. Chọn Create an API Key → chọn API → đặt tên bất kỳ\n"
                + "3. Sao chép key và dán vào ô dưới đây", 14,
                color(com.google.android.material.R.attr.colorOnSurfaceVariant)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        box.addView(til, lp);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Thư viện GIF GIPHY")
                .setView(box)
                .setPositiveButton("Lưu", (d, w) -> {
                    CharSequence v = et.getText();
                    sp.edit().putString(Prefs.GIPHY_KEY, v == null ? "" : v.toString().trim()).apply();
                    render();
                })
                .setNeutralButton("Mở GIPHY", (d, w) -> startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://developers.giphy.com/dashboard/"))))
                .setNegativeButton("Huỷ", null)
                .show();
    }

    private boolean checkMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        render();
    }

    // =============== THẺ CHỦ ĐỀ ===============

    private void buildThemes(LinearLayout list) {
        section(list, "Chọn chủ đề cho bàn phím");
        int cur = Prefs.theme(this);
        LinearLayout row = null;
        for (int i = 0; i < Theme.ALL.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                list.addView(row);
            }
            final int idx = i;
            View card = themeCard(Theme.ALL[i], i == cur, v -> {
                sp.edit().putInt(Prefs.THEME, idx).apply();
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            row.addView(card, lp);
        }
        TextView hint = text("Chủ đề cũng đổi được ngay trên bàn phím: bấm ⚙ ở thanh trên cùng.", 13,
                color(com.google.android.material.R.attr.colorOnSurfaceVariant));
        hint.setPadding(dp(6), dp(12), dp(6), 0);
        list.addView(hint);
    }

    /** Thẻ xem trước: bàn phím thu nhỏ đúng màu của chủ đề. */
    private View themeCard(Theme th, boolean selected, View.OnClickListener click) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(16));
        card.setCardElevation(0);
        card.setStrokeWidth(dp(selected ? 3 : 1));
        card.setStrokeColor(selected ? color(androidx.appcompat.R.attr.colorPrimary)
                : color(com.google.android.material.R.attr.colorOutlineVariant));
        card.setOnClickListener(click);
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);

        LinearLayout kb = new LinearLayout(this);
        kb.setOrientation(LinearLayout.VERTICAL);
        kb.setBackgroundColor(th.bg);
        kb.setPadding(dp(6), dp(8), dp(6), dp(8));
        int[] counts = {10, 9, 9, 5};
        for (int r = 0; r < counts.length; r++) {
            LinearLayout keys = new LinearLayout(this);
            keys.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < counts[r]; k++) {
                View key = new View(this);
                GradientDrawable g = new GradientDrawable();
                boolean special = (r == 2 && (k == 0 || k == counts[r] - 1)) || (r == 3 && k != 2);
                boolean accent = r == 3 && k == counts[r] - 1;
                g.setColor(accent ? th.accent : special ? th.keySpecial : th.key);
                g.setCornerRadius(dp(2));
                key.setBackground(g);
                float w = (r == 3 && k == 2) ? 4f : 1f;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(12), w);
                lp.setMargins(dp(1), dp(1), dp(1), dp(1));
                keys.addView(key, lp);
            }
            kb.addView(keys);
        }
        in.addView(kb);

        LinearLayout label = new LinearLayout(this);
        label.setOrientation(LinearLayout.HORIZONTAL);
        label.setGravity(Gravity.CENTER_VERTICAL);
        label.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView name = text(th.name, 14, color(com.google.android.material.R.attr.colorOnSurface));
        label.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (selected) label.addView(text("✓", 16, color(androidx.appcompat.R.attr.colorPrimary)));
        in.addView(label);
        card.addView(in);
        return card;
    }

    // =============== khối giao diện dùng chung ===============

    private void section(LinearLayout list, String s) {
        TextView t = text(s, 14, color(androidx.appcompat.R.attr.colorPrimary));
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(dp(8), dp(22), 0, dp(8));
        list.addView(t);
    }

    /** Nhóm các dòng cài đặt trong một thẻ bo góc. */
    private LinearLayout group(LinearLayout list) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(20));
        card.setCardElevation(0);
        card.setStrokeWidth(0);
        card.setCardBackgroundColor(color(com.google.android.material.R.attr.colorSurfaceContainer));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        card.addView(in);
        list.addView(card);
        return in;
    }

    private View row(String icon, String iconBg, String title, String sub, View trailing, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(14), dp(16), dp(14));
        r.setMinimumHeight(dp(64));
        if (click != null) {
            TypedValue tv = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            r.setBackgroundResource(tv.resourceId);
            r.setOnClickListener(click);
        }

        TextView ic = text(icon, 18, Color.BLACK);
        ic.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Color.parseColor(iconBg));
        ic.setBackground(g);
        r.addView(ic, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(16), 0, dp(8), 0);
        texts.addView(text(title, 16, color(com.google.android.material.R.attr.colorOnSurface)));
        if (!TextUtils.isEmpty(sub)) {
            texts.addView(text(sub, 13, color(com.google.android.material.R.attr.colorOnSurfaceVariant)));
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (trailing != null) r.addView(trailing);
        else if (click != null) r.addView(text("›", 22, color(com.google.android.material.R.attr.colorOnSurfaceVariant)));
        return r;
    }

    private View switchRow(String icon, String iconBg, String title, String sub, String key, boolean def) {
        MaterialSwitch sw = new MaterialSwitch(this);
        sw.setChecked(sp.getBoolean(key, def));
        sw.setOnCheckedChangeListener((b, on) -> sp.edit().putBoolean(key, on).apply());
        return row(icon, iconBg, title, sub, sw, v -> sw.toggle());
    }

    private boolean isServiceOn() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName me = new ComponentName(this, VietKeyService.class);
        for (String s : enabled.split(":")) {
            if (me.equals(ComponentName.unflattenFromString(s))) return true;
        }
        return false;
    }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    private int color(int attr) {
        return MaterialColors.getColor(this, attr, Color.GRAY);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }
}
