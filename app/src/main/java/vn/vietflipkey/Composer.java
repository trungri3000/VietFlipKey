package vn.vietflipkey;

import java.text.BreakIterator;
import java.util.List;

/**
 * Bộ soạn chữ: áp dụng phím bấm vào ô nhập của app.
 *
 * Nguyên tắc: ô nhập của app là nguồn sự thật. Mỗi lần xử lý, đọc nội dung và vị trí con trỏ
 * thật trong ô, sửa quanh con trỏ, rồi ghi lại. Không giữ bản chụp cũ của ô nhập, nên khi app
 * tự xoá ô (sau khi gửi tin) hay người dùng đổi chỗ con trỏ, chữ cũ không bao giờ bị ghi lại.
 *
 * Chỉ giữ một trạng thái nhỏ: "từ đang gõ" (các phím thô của từ cuối cùng) cùng vị trí của nó.
 * Trước khi dùng, luôn kiểm tra từ đó vẫn còn nguyên trong ô ngay trước con trỏ; nếu không thì bỏ.
 *
 * Lớp này không dùng API Android để chạy thử được bằng Java thường. Chỉ gọi từ một luồng.
 */
final class Composer {

    /** Ô nhập (thật: AccessibilityNodeInfo; giả lập: trong bài test). */
    interface Field {
        /** Đọc nội dung hiện tại; null nếu không đọc được. */
        Snapshot read();
        /** Ghi toàn bộ nội dung và đặt con trỏ; false nếu app từ chối. */
        boolean write(String text, int cursor);
    }

    static final class Snapshot {
        final String text;
        final int selStart, selEnd;
        Snapshot(String text, int selStart, int selEnd) {
            this.text = text == null ? "" : text;
            int n = this.text.length();
            int a = selStart < 0 || selStart > n ? n : selStart;
            int b = selEnd < 0 || selEnd > n ? a : selEnd;
            this.selStart = Math.min(a, b);
            this.selEnd = Math.max(a, b);
        }
    }

    static final int CHAR = 1, TEXT = 2, BACKSPACE = 3, RESET = 4;

    static final class Event {
        final int type;
        final char c;
        final String s;
        final long time;
        final boolean smartSpace;   // TEXT: tự thêm dấu cách phía trước nếu cần (giọng nói)
        final long seq;
        Event(int type, char c, String s, long time, boolean smartSpace, long seq) {
            this.type = type; this.c = c; this.s = s; this.time = time; this.smartSpace = smartSpace; this.seq = seq;
        }
        static Event ch(char c, long time, long seq) { return new Event(CHAR, c, null, time, false, seq); }
        static Event text(String s, boolean smartSpace, long seq) { return new Event(TEXT, '\0', s, 0, smartSpace, seq); }
        static Event backspace(long seq) { return new Event(BACKSPACE, '\0', null, 0, false, seq); }
        static Event reset(long seq) { return new Event(RESET, '\0', null, 0, false, seq); }
    }

    static final class Result {
        final boolean ok;            // false: không đọc/ghi được ô nhập
        final String beforeCursor;   // chữ trước con trỏ sau khi áp dụng (để tự viết hoa)
        final boolean composing;     // đang gõ dở một từ
        Result(boolean ok, String beforeCursor, boolean composing) {
            this.ok = ok; this.beforeCursor = beforeCursor; this.composing = composing;
        }
    }

    // Cài đặt (đặt từ luồng giao diện)
    volatile int method = VietEngine.TELEX;
    volatile boolean vietnamese = true;
    volatile boolean autoRestore = true;
    volatile boolean doubleSpace = true;

    // Từ đang gõ
    private final StringBuilder raw = new StringBuilder();
    private int compStart = -1;
    private String composing = "";
    private long lastSpaceTime = 0;

    // Nội dung đang xử lý trong một lượt
    private StringBuilder t;
    private int cur;

    boolean hasComposing() { return raw.length() > 0; }

    void clearComposing() {
        raw.setLength(0);
        compStart = -1;
        composing = "";
    }

    /** Áp dụng một loạt phím: đọc ô nhập một lần, sửa, ghi một lần. */
    Result apply(Field field, List<Event> events) {
        Snapshot s = field.read();
        if (s == null) { clearComposing(); return new Result(false, null, false); }
        t = new StringBuilder(s.text);
        cur = s.selEnd;
        int selStart = s.selStart;

        // Từ đang gõ phải còn nguyên ngay trước con trỏ, nếu không thì ô đã bị thay đổi từ bên ngoài
        if (raw.length() > 0) {
            boolean intact = selStart == cur && compStart >= 0
                    && compStart + composing.length() == cur
                    && s.text.regionMatches(compStart, composing, 0, composing.length());
            if (!intact) clearComposing();
        }

        String before = s.text;
        for (Event e : events) {
            if (e.type == RESET) { clearComposing(); lastSpaceTime = 0; continue; }
            if (selStart != cur) {           // đang bôi đen: phím đầu tiên thay thế vùng chọn
                t.delete(selStart, cur);
                cur = selStart;
                clearComposing();
                if (e.type == BACKSPACE) { selStart = cur; continue; }
            }
            switch (e.type) {
                case CHAR: onChar(e.c, e.time); break;
                case TEXT: onText(e.s, e.smartSpace); break;
                case BACKSPACE: onBackspace(); break;
                default: break;
            }
            selStart = cur;
        }

        String after = t.toString();
        if (!after.equals(before) || selStart != s.selStart || cur != s.selEnd) {
            if (!field.write(after, cur)) {
                clearComposing();
                return new Result(false, null, false);
            }
        }
        return new Result(true, after.substring(0, cur), raw.length() > 0);
    }

    // ---------------- xử lý từng phím ----------------

    private boolean isWordChar(char c) {
        if (!vietnamese) return false;
        if (Character.isLetter(c)) return true;
        return method == VietEngine.VNI && c >= '0' && c <= '9' && raw.length() > 0;
    }

    private void onChar(char c, long time) {
        if (isWordChar(c)) {
            if (raw.length() == 0) reopenWordBeforeCursor();
            if (raw.length() == 0) { compStart = cur; composing = ""; }
            raw.append(c);
            replaceComposing(VietEngine.render(raw.toString(), method));
            lastSpaceTime = 0;
            return;
        }
        finishWord();
        if (c == ' ' && doubleSpace && lastSpaceTime > 0 && time - lastSpaceTime < 450
                && cur >= 2 && t.charAt(cur - 1) == ' ' && Character.isLetterOrDigit(t.charAt(cur - 2))) {
            t.replace(cur - 1, cur, ". ");
            cur += 1;
            lastSpaceTime = 0;
            return;
        }
        t.insert(cur, c);
        cur += 1;
        lastSpaceTime = c == ' ' ? time : 0;
    }

    private void onText(String s, boolean smartSpace) {
        if (s == null || s.isEmpty()) return;
        finishWord();
        if (smartSpace && cur > 0 && !Character.isWhitespace(t.charAt(cur - 1))) s = " " + s;
        t.insert(cur, s);
        cur += s.length();
        lastSpaceTime = 0;
    }

    private void onBackspace() {
        lastSpaceTime = 0;
        if (raw.length() > 0) {
            String out = composing.isEmpty() ? "" : composing.substring(0, composing.offsetByCodePoints(composing.length(), -1));
            String keys = VietEngine.decompose(out, method);
            if (!out.isEmpty() && VietEngine.render(keys, method).equals(out)) {
                raw.setLength(0);
                raw.append(keys);
                replaceComposing(out);
            } else {
                replaceComposing(out);
                clearComposing();
            }
            if (out.isEmpty()) clearComposing();
            return;
        }
        if (cur == 0) return;
        int start = graphemeBefore(t.toString(), cur);
        t.delete(start, cur);
        cur = start;
    }

    /** Thay vùng từ đang gõ bằng chữ mới. */
    private void replaceComposing(String w) {
        t.replace(compStart, compStart + composing.length(), w);
        cur = compStart + w.length();
        composing = w;
    }

    /** Kết thúc từ đang gõ (gặp dấu cách, dấu câu...): tự khôi phục từ tiếng Anh gõ sai dấu. */
    private void finishWord() {
        if (raw.length() > 0 && autoRestore) {
            String keys = raw.toString();
            if (!composing.equals(keys) && !VietEngine.isValidSyllable(composing)) replaceComposing(keys);
        }
        clearComposing();
    }

    /** Gõ tiếp ngay sau một từ đã có (vd sau khi xoá lùi): lấy lại từ đó để sửa dấu tiếp. */
    private void reopenWordBeforeCursor() {
        int i = cur;
        while (i > 0 && Character.isLetter(t.charAt(i - 1)) && cur - i < 12) i--;
        if (i == cur || (i > 0 && Character.isLetter(t.charAt(i - 1)))) return;
        String w = t.substring(i, cur);
        String keys = VietEngine.decompose(w, method);
        if (!VietEngine.render(keys, method).equals(w)) return;
        raw.setLength(0);
        raw.append(keys);
        compStart = i;
        composing = w;
    }

    /** Vị trí bắt đầu của ký tự hiển thị (emoji, cờ, chữ có dấu...) ngay trước con trỏ. */
    static int graphemeBefore(String s, int cur) {
        try {
            BreakIterator bi = BreakIterator.getCharacterInstance();
            bi.setText(s);
            int p = bi.preceding(cur);
            if (p != BreakIterator.DONE && p < cur) return p;
        } catch (Exception ignored) {}
        int n = cur;
        while (n > 0 && s.charAt(n - 1) == '️') n--;
        return n == 0 ? 0 : s.offsetByCodePoints(n, -1);
    }
}
