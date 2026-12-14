package vn.vietflipkey;

import java.text.BreakIterator;

/**
 * Bộ gõ tiếng Việt cho bàn phím hệ thống (IME), dùng InputConnection.
 *
 * Khác với {@link Composer} (dùng cho dịch vụ trợ năng, ghi đè cả ô nhập), lớp này dùng
 * cách chuẩn của IME: hiển thị từ đang gõ bằng "composing text", chốt lại khi hết từ.
 * Không bao giờ đọc hay ghi đè toàn bộ ô nhập, nên không có chuyện ghi lại tin cũ.
 *
 * Tách giao tiếp với ô nhập ra interface {@link Ic} để chạy thử được bằng Java thường.
 */
final class ImeComposer {

    /** Cầu nối tới ô nhập (thật: InputConnection; test: giả lập). */
    interface Ic {
        void setComposing(String text);      // setComposingText(text, 1)
        void finishComposing();              // finishComposingText()
        void commit(String text);            // commitText(text, 1)
        CharSequence textBefore(int n);      // getTextBeforeCursor(n, 0)
        void deleteBefore(int units);        // deleteSurroundingText(units, 0)
    }

    volatile int method = VietEngine.TELEX;
    volatile boolean vietnamese = true;
    volatile boolean autoRestore = true;
    volatile boolean doubleSpace = true;

    private final StringBuilder raw = new StringBuilder();   // phím thô của từ đang gõ
    private long lastSpace = 0;

    boolean hasComposing() { return raw.length() > 0; }

    /** Con trỏ nhảy chỗ / đổi ô nhập: chốt từ đang gõ (nếu có) và quên nó đi. */
    void reset(Ic ic) {
        if (raw.length() > 0) {
            try { ic.finishComposing(); } catch (Exception ignored) {}
        }
        raw.setLength(0);
        lastSpace = 0;
    }

    /** Quên từ đang gõ mà không đụng tới ô nhập (hệ thống đã tự xử lý composing). */
    void forget() {
        raw.setLength(0);
        lastSpace = 0;
    }

    private boolean isWordChar(char c) {
        if (!vietnamese) return false;
        if (Character.isLetter(c)) return true;
        return method == VietEngine.VNI && c >= '0' && c <= '9' && raw.length() > 0;
    }

    void onChar(Ic ic, char c, long time) {
        if (isWordChar(c)) {
            raw.append(c);
            ic.setComposing(VietEngine.render(raw.toString(), method));
            lastSpace = 0;
            return;
        }
        finishWord(ic);
        if (c == ' ' && doubleSpace && lastSpace > 0 && time - lastSpace < 450) {
            CharSequence b = ic.textBefore(2);
            if (b != null && b.length() == 2 && b.charAt(1) == ' ' && Character.isLetterOrDigit(b.charAt(0))) {
                ic.deleteBefore(1);
                ic.commit(". ");
                lastSpace = 0;
                return;
            }
        }
        ic.commit(String.valueOf(c));
        lastSpace = c == ' ' ? time : 0;
    }

    void onText(Ic ic, String s, boolean smartSpace) {
        if (s == null || s.isEmpty()) return;
        finishWord(ic);
        if (smartSpace) {
            CharSequence b = ic.textBefore(1);
            if (b != null && b.length() == 1 && !Character.isWhitespace(b.charAt(0))) s = " " + s;
        }
        ic.commit(s);
        lastSpace = 0;
    }

    void onBackspace(Ic ic) {
        lastSpace = 0;
        if (raw.length() > 0) {
            String cur = VietEngine.render(raw.toString(), method);
            if (cur.isEmpty()) { raw.setLength(0); ic.finishComposing(); return; }
            String out = cur.substring(0, cur.offsetByCodePoints(cur.length(), -1));
            if (out.isEmpty()) {
                raw.setLength(0);
                ic.setComposing("");
                ic.finishComposing();
                return;
            }
            String keys = VietEngine.decompose(out, method);
            if (VietEngine.render(keys, method).equals(out)) {
                raw.setLength(0);
                raw.append(keys);
                ic.setComposing(out);
            } else {
                raw.setLength(0);
                ic.setComposing(out);
                ic.finishComposing();
            }
            return;
        }
        // Không đang gõ: xoá trọn một ký tự hiển thị (emoji, cờ, chữ có dấu)
        CharSequence b = ic.textBefore(16);
        int units = 1;
        if (b != null && b.length() > 0) {
            int n = b.length();
            units = n - graphemeStart(b.toString(), n);
            if (units <= 0) units = 1;
        }
        ic.deleteBefore(units);
    }

    /** Hết từ (dấu cách, dấu câu): tự khôi phục từ tiếng Anh gõ sai dấu rồi chốt. */
    private void finishWord(Ic ic) {
        if (raw.length() == 0) return;
        String keys = raw.toString();
        String out = VietEngine.render(keys, method);
        if (autoRestore && !out.equals(keys) && !VietEngine.isValidSyllable(out)) {
            ic.setComposing(keys);
        }
        ic.finishComposing();
        raw.setLength(0);
    }

    static int graphemeStart(String s, int end) {
        try {
            BreakIterator bi = BreakIterator.getCharacterInstance();
            bi.setText(s);
            int p = bi.preceding(end);
            if (p != BreakIterator.DONE && p < end) return p;
        } catch (Exception ignored) {}
        int n = end;
        while (n > 0 && s.charAt(n - 1) == '️') n--;
        return n == 0 ? 0 : s.offsetByCodePoints(n, -1);
    }
}
