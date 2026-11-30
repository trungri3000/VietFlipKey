package vn.vietflipkey;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ gõ tiếng Việt Telex / VNI thuần Java (không phụ thuộc Android).
 * Giữ phím thô (raw) của từ đang gõ, mỗi lần gõ thì dựng lại toàn bộ từ.
 */
public final class VietEngine {

    public static final int TELEX = 0;
    public static final int VNI = 1;

    private static final String[] TABLE = {
            "aáàảãạ", "âấầẩẫậ", "ăắằẳẵặ",
            "eéèẻẽẹ", "êếềểễệ",
            "iíìỉĩị",
            "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ",
            "uúùủũụ", "ưứừửữự",
            "yýỳỷỹỵ"
    };
    // base + mark cho từng dòng của TABLE (mark: 0 không, 1 mũ, 2 móc/trăng)
    private static final char[] T_BASE = {'a', 'a', 'a', 'e', 'e', 'i', 'o', 'o', 'o', 'u', 'u', 'y'};
    private static final int[] T_MARK = {0, 1, 2, 0, 1, 0, 0, 1, 2, 0, 2, 0};

    private int method = TELEX;
    private boolean vietnamese = true;
    private final StringBuilder committed = new StringBuilder();
    private final StringBuilder raw = new StringBuilder();

    // ---------- API ----------

    public void setMethod(int m) { commitWord(); method = m; }
    public int getMethod() { return method; }
    public void setVietnamese(boolean v) { commitWord(); vietnamese = v; }
    public boolean isVietnamese() { return vietnamese; }

    public void reset() { committed.setLength(0); raw.setLength(0); }

    public boolean isEmpty() { return committed.length() == 0 && raw.length() == 0; }

    public String getText() { return committed + render(raw.toString(), method); }

    public void type(char c) {
        if (!vietnamese) { commitWord(); committed.append(c); return; }
        boolean wordChar = Character.isLetter(c)
                || (method == VNI && c >= '0' && c <= '9' && raw.length() > 0);
        if (wordChar) raw.append(c);
        else { commitWord(); committed.append(c); }
    }

    /** Chèn nguyên chuỗi (emoji, ký hiệu) mà không bỏ dấu. */
    public void typeText(String t) {
        commitWord();
        committed.append(t);
    }

    /** Xoá 1 ký tự. Trả về false nếu không còn gì để xoá. */
    public boolean backspace() {
        if (raw.length() > 0) {
            String out = render(raw.toString(), method);
            out = out.substring(0, out.length() - 1);
            raw.setLength(0);
            raw.append(decompose(out, method));
            return true;
        }
        if (committed.length() == 0) return false;
        int n = committed.length();
        // Xoá theo ký tự hiển thị: bỏ cả cặp surrogate của emoji và ký tự biến thể U+FE0F
        while (n > 0 && committed.charAt(n - 1) == '\uFE0F') n--;
        int start = committed.offsetByCodePoints(n, -1);
        committed.setLength(start);
        reopenLastWord();
        return true;
    }

    // ---------- nội bộ ----------

    private void commitWord() {
        if (raw.length() > 0) {
            committed.append(render(raw.toString(), method));
            raw.setLength(0);
        }
    }

    /** Sau khi xoá dấu cách, cho phép sửa tiếp từ phía trước. */
    private void reopenLastWord() {
        if (!vietnamese) return;
        int i = committed.length();
        while (i > 0 && Character.isLetter(committed.charAt(i - 1))) i--;
        if (i == committed.length()) return;
        String word = committed.substring(i);
        String r = decompose(word, method);
        if (render(r, method).equals(word)) {
            committed.setLength(i);
            raw.append(r);
        }
    }

    private static final class L {
        char base; int mark; boolean upper;
        L(char b, int m, boolean u) { base = b; mark = m; upper = u; }
    }

    private static boolean isVowel(char b) { return "aeiouy".indexOf(b) >= 0; }

    static String render(String keys, int method) {
        List<L> w = new ArrayList<>();
        int tone = 0;
        for (int k = 0; k < keys.length(); k++) {
            char c = keys.charAt(k);
            char lc = Character.toLowerCase(c);
            boolean up = Character.isUpperCase(c);
            boolean hasVowel = false;
            for (L l : w) if (isVowel(l.base)) { hasVowel = true; break; }

            if (method == TELEX) {
                int t = "sfrxj".indexOf(lc) + 1;
                if (t > 0 && hasVowel) {
                    if (tone == t) { tone = 0; w.add(new L(lc, 0, up)); } else tone = t;
                    continue;
                }
                if (lc == 'z' && hasVowel && tone != 0) { tone = 0; continue; }
                if (lc == 'd' && !w.isEmpty() && w.get(0).base == 'd') {
                    L d = w.get(0);
                    if (d.mark == 0) { d.mark = 3; continue; }
                    if (d.mark == 3) { d.mark = 0; w.add(new L('d', 0, up)); continue; }
                }
                if (lc == 'a' || lc == 'e' || lc == 'o') {
                    if (circumflex(w, lc, up)) continue;
                    w.add(new L(lc, 0, up));
                    continue;
                }
                if (lc == 'w') {
                    if (horn(w, true)) continue;
                    if (!hasVowel) { w.add(new L('u', 2, up)); continue; }
                    w.add(new L('w', 0, up));
                    continue;
                }
                w.add(new L(lc, 0, up));
            } else { // VNI
                if (lc >= '0' && lc <= '9') {
                    int d = lc - '0';
                    if (d >= 1 && d <= 5 && hasVowel) {
                        if (tone == d) { tone = 0; w.add(new L(lc, 0, false)); } else tone = d;
                        continue;
                    }
                    if (d == 0 && hasVowel && tone != 0) { tone = 0; continue; }
                    if (d == 6 && circumflexAny(w)) continue;
                    if (d == 7 && horn(w, false)) continue;
                    if (d == 8 && breve(w)) continue;
                    if (d == 9 && !w.isEmpty() && w.get(0).base == 'd') {
                        L dd = w.get(0);
                        if (dd.mark == 0) { dd.mark = 3; continue; }
                        if (dd.mark == 3) { dd.mark = 0; w.add(new L(lc, 0, false)); continue; }
                    }
                    w.add(new L(lc, 0, false));
                    continue;
                }
                w.add(new L(lc, 0, up));
            }
        }
        return build(w, tone);
    }

    /** Telex: aa/ee/oo. Trả về true nếu phím đã được dùng. */
    private static boolean circumflex(List<L> w, char v, boolean up) {
        for (int i = w.size() - 1; i >= 0; i--) {
            L l = w.get(i);
            if (!isVowel(l.base)) { if (i < w.size() - 3) break; continue; }
            if (l.base == v) {
                if (l.mark == 1) { l.mark = 0; w.add(new L(v, 0, up)); return true; }
                l.mark = 1; return true;
            }
        }
        return false;
    }

    /** VNI 6: mũ cho a/e/o gần nhất. */
    private static boolean circumflexAny(List<L> w) {
        for (int i = w.size() - 1; i >= 0; i--) {
            L l = w.get(i);
            if (l.base == 'a' || l.base == 'e' || l.base == 'o') {
                if (l.mark == 1) { l.mark = 0; w.add(new L('6', 0, false)); return true; }
                l.mark = 1; return true;
            }
        }
        return false;
    }

    /** VNI 8: trăng cho a. */
    private static boolean breve(List<L> w) {
        for (int i = w.size() - 1; i >= 0; i--) {
            L l = w.get(i);
            if (l.base == 'a') {
                if (l.mark == 2) { l.mark = 0; w.add(new L('8', 0, false)); return true; }
                l.mark = 2; return true;
            }
        }
        return false;
    }

    /** Telex w / VNI 7: ư, ơ, ươ (Telex còn có ă). */
    private static boolean horn(List<L> w, boolean telex) {
        char lit = telex ? 'w' : '7';
        for (int i = 0; i + 1 < w.size(); i++) {
            L u = w.get(i), o = w.get(i + 1);
            if (u.base == 'u' && o.base == 'o' && !(i > 0 && w.get(i - 1).base == 'q')) {
                if (u.mark == 2 && o.mark == 2) {
                    u.mark = 0; o.mark = 0; w.add(new L(lit, 0, false)); return true;
                }
                u.mark = 2; o.mark = 2; return true;
            }
        }
        for (int i = w.size() - 1; i >= 0; i--) {
            L l = w.get(i);
            boolean ok = l.base == 'o' || l.base == 'u' || (telex && l.base == 'a');
            if (!ok) continue;
            if (l.base == 'u' && i > 0 && w.get(i - 1).base == 'q') continue;
            if (l.mark == 2) { l.mark = 0; w.add(new L(lit, 0, false)); return true; }
            l.mark = 2; return true;
        }
        return false;
    }

    private static String build(List<L> w, int tone) {
        int pos = tone == 0 ? -1 : tonePos(w);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.size(); i++) {
            L l = w.get(i);
            char c = l.base;
            if (l.mark == 3 && c == 'd') c = 'đ';
            else if (isVowel(c)) c = vowel(c, l.mark, i == pos ? tone : 0);
            sb.append(l.upper ? Character.toUpperCase(c) : c);
        }
        return sb.toString();
    }

    private static char vowel(char base, int mark, int tone) {
        for (int r = 0; r < TABLE.length; r++)
            if (T_BASE[r] == base && T_MARK[r] == mark) return TABLE[r].charAt(tone);
        return base;
    }

    private static int tonePos(List<L> w) {
        int n = w.size();
        int start = -1;
        for (int i = 0; i < n; i++) if (isVowel(w.get(i).base)) { start = i; break; }
        if (start < 0) return -1;
        // qu, gi: u/i thuộc phụ âm đầu nếu sau nó còn nguyên âm
        if (start > 0 && start + 1 < n && isVowel(w.get(start + 1).base)) {
            char p = w.get(start - 1).base, b = w.get(start).base;
            if ((p == 'q' && b == 'u') || (p == 'g' && b == 'i')) start++;
        }
        int end = start;
        while (end + 1 < n && isVowel(w.get(end + 1).base)) end++;
        for (int i = end; i >= start; i--) if (w.get(i).mark == 1 || w.get(i).mark == 2) return i;
        int len = end - start + 1;
        if (len == 1) return start;
        if (len >= 3) return start + 1;
        boolean finalConsonant = end + 1 < n;
        return finalConsonant ? end : start;
    }

    /** Chuyển chữ đã có dấu về chuỗi phím để sửa tiếp. */
    static String decompose(String word, int method) {
        StringBuilder r = new StringBuilder();
        int tone = 0;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            boolean up = Character.isUpperCase(c);
            char lc = Character.toLowerCase(c);
            if (lc == 'đ') { r.append(up ? 'D' : 'd').append(method == TELEX ? 'd' : '9'); continue; }
            boolean found = false;
            for (int row = 0; row < TABLE.length && !found; row++) {
                int t = TABLE[row].indexOf(lc);
                if (t < 0) continue;
                found = true;
                if (t > 0) tone = t;
                char b = T_BASE[row];
                r.append(up ? Character.toUpperCase(b) : b);
                int m = T_MARK[row];
                if (method == TELEX) {
                    if (m == 1) r.append(b);
                    else if (m == 2) r.append('w');
                } else {
                    if (m == 1) r.append('6');
                    else if (m == 2) r.append(b == 'a' ? '8' : '7');
                }
            }
            if (!found) r.append(c);
        }
        if (tone > 0) r.append(method == TELEX ? "sfrxj".charAt(tone - 1) : (char) ('0' + tone));
        return r.toString();
    }
}
