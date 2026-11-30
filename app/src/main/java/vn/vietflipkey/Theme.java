package vn.vietflipkey;

import android.graphics.Color;

/** Bảng màu giao diện bàn phím. */
public final class Theme {
    public final String name;
    public final int bg, key, keySpecial, text, textDim, accent, pressed;

    private Theme(String name, String bg, String key, String keySpecial, String text,
                  String textDim, String accent, String pressed) {
        this.name = name;
        this.bg = Color.parseColor(bg);
        this.key = Color.parseColor(key);
        this.keySpecial = Color.parseColor(keySpecial);
        this.text = Color.parseColor(text);
        this.textDim = Color.parseColor(textDim);
        this.accent = Color.parseColor(accent);
        this.pressed = Color.parseColor(pressed);
    }

    public static final Theme[] ALL = {
            new Theme("Tối", "#1C1C1E", "#3A3A3C", "#2C2C2E", "#FFFFFF", "#E0E0E0", "#1A73E8", "#5A5A5E"),
            new Theme("Sáng", "#E8EAED", "#FFFFFF", "#CED2D9", "#202124", "#3C4043", "#1A73E8", "#B0B5BD"),
            new Theme("Đen AMOLED", "#000000", "#1A1A1A", "#111111", "#FFFFFF", "#D0D0D0", "#1A73E8", "#3A3A3A"),
            new Theme("Hồng", "#3D0F2A", "#6B1E4A", "#521639", "#FFFFFF", "#F8D7E8", "#FF4F9A", "#8E3366"),
            new Theme("Xanh biển", "#0D2137", "#1B3F66", "#14304F", "#FFFFFF", "#D6E9FF", "#4FC3F7", "#2B5A8A"),
            new Theme("Nâu Gboard", "#2A211C", "#3D322B", "#4A3B32", "#F5E9E0", "#E6D5C8", "#D9A27A", "#5E4D42"),
    };

    public static Theme get(int i) {
        return ALL[(i < 0 || i >= ALL.length) ? 0 : i];
    }
}
