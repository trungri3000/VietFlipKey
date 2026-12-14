package vn.vietflipkey;

import java.util.Locale;

/** Chạy thử ImeComposer với một InputConnection giả lập (con trỏ luôn ở cuối). */
public class ImeComposerTest {

    static class FakeIc implements ImeComposer.Ic {
        StringBuilder field = new StringBuilder();
        int composing = 0;   // số ký tự composing ở cuối field
        public void setComposing(String text) {
            field.setLength(field.length() - composing);
            field.append(text);
            composing = text.length();
        }
        public void finishComposing() { composing = 0; }
        public void commit(String text) {
            field.setLength(field.length() - composing);
            composing = 0;
            field.append(text);
        }
        public CharSequence textBefore(int n) {
            int from = Math.max(0, field.length() - n);
            return field.substring(from);
        }
        public void deleteBefore(int units) {
            int d = Math.min(units, field.length());
            field.setLength(field.length() - d);
            composing = Math.max(0, composing - d);
        }
        String text() { return field.toString(); }
    }

    static int fails = 0, total = 0;
    static long clock = 1000;

    static void type(ImeComposer c, FakeIc f, String keys) {
        for (char k : keys.toCharArray()) {
            clock += 200;
            if (k == '⌫') c.onBackspace(f);
            else c.onChar(f, k, clock);
        }
    }

    static void check(String name, String got, String exp) {
        total++;
        if (!got.equals(exp)) { fails++; System.out.println("FAIL  " + name + "\n      được: [" + got + "]\n      cần : [" + exp + "]"); }
        else System.out.println("ok    " + name + "  ->  " + got);
    }

    public static void main(String[] a) {
        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "xin chaof cacs banj");
          check("câu bình thường", f.text(), "xin chào các bạn"); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "tieengs Vieetj nguwowif");
          check("tiếng Việt người", f.text(), "tiếng Việt người"); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "dduwowngf Hoaf quoocs");
          check("đường Hòa quốc", f.text(), "đường Hòa quốc"); }

        // Gửi tin: app xoá ô, IME nhận reset. Không được ghi lại tin cũ.
        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "ddi ddaau ");
          f.field.setLength(0); f.composing = 0;   // app xoá ô sau khi gửi
          c.reset(f);                               // onStartInput/onUpdateSelection
          type(c, f, "an cowm chuwa");
          check("gửi xong gõ tin mới", f.text(), "an cơm chưa"); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "case password facebook ok ");
          check("giữ nguyên từ tiếng Anh", f.text(), "case password facebook ok "); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "tieengs⌫g");
          check("xoá lùi trong từ", f.text(), "tiếng"); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "chaof");
          clock += 200; c.onChar(f, ' ', clock);
          clock += 150; c.onChar(f, ' ', clock);
          check("nhấn đúp dấu cách", f.text(), "chào. "); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "chaof ");
          c.onText(f, "😀", false); c.onText(f, "❤️", false);
          check("chèn emoji", f.text(), "chào 😀❤️");
          type(c, f, "⌫");
          check("xoá emoji ❤️", f.text(), "chào 😀");
          type(c, f, "⌫");
          check("xoá emoji 😀", f.text(), "chào "); }

        { ImeComposer c = new ImeComposer(); c.method = VietEngine.VNI; FakeIc f = new FakeIc();
          type(c, f, "Vie6t5 Nam d9u7o7ng2 so61 123");
          check("VNI", f.text(), "Việt Nam đường số 123"); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "Hoaf DDaf Nawngx");
          check("chữ hoa", f.text(), "Hòa Đà Nẵng"); }

        { ImeComposer c = new ImeComposer(); FakeIc f = new FakeIc();
          type(c, f, "chaof");
          c.onText(f, "bạn khỏe không", true);
          check("giọng nói tự thêm dấu cách", f.text(), "chào bạn khỏe không"); }

        { ImeComposer c = new ImeComposer(); c.vietnamese = false; FakeIc f = new FakeIc();
          type(c, f, "hoaf ddi");
          check("chế độ EN", f.text(), "hoaf ddi"); }

        { ImeComposer c = new ImeComposer(); VietEngine.modernTone = true; FakeIc f = new FakeIc();
          type(c, f, "hoaf khoer thuyr");
          check("bỏ dấu kiểu mới", f.text(), "hoà khoẻ thuỷ"); VietEngine.modernTone = false; }

        System.out.println();
        System.out.println(fails == 0 ? "TẤT CẢ " + total + " TÌNH HUỐNG ĐỀU ĐÚNG" : fails + "/" + total + " SAI");
    }
}
