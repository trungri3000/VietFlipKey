package vn.vietflipkey;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Chạy thử Composer với một ô nhập giả lập giống app chat. */
public class ComposerTest {

    /** Ô nhập giả: có thể bị app sửa từ bên ngoài, có thể từ chối ghi. */
    static class FakeField implements Composer.Field {
        String text = "";
        int selStart = 0, selEnd = 0;
        int failWrites = 0;
        int writes = 0;
        public Composer.Snapshot read() { return new Composer.Snapshot(text, selStart, selEnd); }
        public boolean write(String t, int cursor) {
            if (failWrites > 0) { failWrites--; return false; }
            text = t; selStart = selEnd = cursor; writes++;
            return true;
        }
        void appSets(String t) { text = t; selStart = selEnd = t.length(); }   // app tự đổi nội dung (vd: gửi tin xong xoá ô)
        void cursorAt(int p) { selStart = selEnd = p; }
        void select(int a, int b) { selStart = a; selEnd = b; }
    }

    static int fails = 0, total = 0;
    static long seq = 0, clock = 1000;

    static void type(Composer c, FakeField f, String keys) {
        // từng phím một, mỗi phím cách nhau 200ms (dấu ⌫ = xoá lùi)
        for (char k : keys.toCharArray()) {
            clock += 200;
            List<Composer.Event> ev = new ArrayList<>();
            ev.add(k == '⌫' ? Composer.Event.backspace(++seq) : Composer.Event.ch(k, clock, ++seq));
            c.apply(f, ev);
        }
    }

    static void typeBatch(Composer c, FakeField f, String keys) {
        // gõ thật nhanh: cả chuỗi phím được xử lý trong một lượt
        List<Composer.Event> ev = new ArrayList<>();
        for (char k : keys.toCharArray()) { clock += 30; ev.add(k == '⌫' ? Composer.Event.backspace(++seq) : Composer.Event.ch(k, clock, ++seq)); }
        c.apply(f, ev);
    }

    static void check(String name, String got, String exp) {
        total++;
        if (!got.equals(exp)) { fails++; System.out.println("FAIL  " + name + "\n      được: [" + got + "]\n      cần : [" + exp + "]"); }
        else System.out.println("ok    " + name + "  ->  " + got);
    }

    public static void main(String[] a) {
        // 1. Gõ thường
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "xin chaof cacs banj");
          check("gõ câu bình thường", f.text, "xin chào các bạn"); }

        // 2. LỖI CHÍNH: gửi tin xong app xoá ô, gõ tiếp không được ghi lại tin cũ
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "ddi ddaau dday ");
          f.appSets("");                       // bấm gửi: Messenger xoá ô nhập
          type(c, f, "an cowm chuwa");
          check("gửi tin rồi gõ tin mới", f.text, "an cơm chưa"); }

        // 3. Gửi khi đang gõ dở một từ
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "chao");
          f.appSets("");
          type(c, f, "f");
          check("gửi khi đang gõ dở từ", f.text, "f"); }

        // 4. Không gõ gì sau khi gửi: không có lần ghi nào, ô vẫn trống
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "hello");
          f.appSets("");
          int w = f.writes;
          c.apply(f, Arrays.asList(Composer.Event.reset(++seq)));
          check("không gõ gì thì không ghi lại tin cũ", f.text + "|" + (f.writes - w), "|0"); }

        // 5. Gõ nhanh: nhiều phím trong một lượt cho kết quả y như gõ từng phím
        { Composer c = new Composer(); FakeField f = new FakeField();
          typeBatch(c, f, "Hoom nay trowif ddepj quas!");
          check("gõ nhanh (gộp lượt)", f.text, "Hôm nay trời đẹp quá!"); }

        // 6. Gõ nhanh chia làm nhiều lượt cắt giữa từ
        { Composer c = new Composer(); FakeField f = new FakeField();
          typeBatch(c, f, "nguw"); typeBatch(c, f, "owif Vie"); typeBatch(c, f, "etj");
          check("gõ nhanh, lượt cắt giữa từ", f.text, "người Việt"); }

        // 7. Con trỏ ở giữa câu
        { Composer c = new Composer(); FakeField f = new FakeField();
          f.appSets("Xin  bạn"); f.cursorAt(4);
          type(c, f, "chaof");
          check("chèn giữa câu", f.text, "Xin chào bạn"); }

        // 8. Bôi đen rồi gõ đè
        { Composer c = new Composer(); FakeField f = new FakeField();
          f.appSets("hello world"); f.select(6, 11);
          type(c, f, "banj");
          check("gõ đè vùng bôi đen", f.text, "hello bạn"); }

        // 9. Xoá lùi qua dấu cách rồi thêm dấu cho từ trước
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "viet ⌫j");
          check("xoá lùi rồi thêm dấu", f.text, "viẹt"); }

        // 10. Xoá lùi trong từ đang gõ vẫn giữ dấu
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "tieengs⌫g");
          check("xoá lùi trong từ", f.text, "tiếng"); }

        // 11. Emoji: xoá một lần mất trọn emoji
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "chaof ");
          c.apply(f, Arrays.asList(Composer.Event.text("😀", false, ++seq), Composer.Event.text("❤️", false, ++seq)));
          type(c, f, "⌫");
          check("xoá emoji ❤️", f.text, "chào 😀");
          type(c, f, "⌫");
          check("xoá emoji 😀", f.text, "chào "); }

        // 12. Tự khôi phục từ tiếng Anh
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "case password facebook ok ");
          check("giữ nguyên từ tiếng Anh", f.text, "case password facebook ok "); }

        // 13. Nhấn đúp dấu cách
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "chaof");
          clock += 200; c.apply(f, Arrays.asList(Composer.Event.ch(' ', clock, ++seq)));
          clock += 150; c.apply(f, Arrays.asList(Composer.Event.ch(' ', clock, ++seq)));
          check("nhấn đúp dấu cách", f.text, "chào. ");
          clock += 900; c.apply(f, Arrays.asList(Composer.Event.ch(' ', clock, ++seq)));
          check("dấu cách thứ 3 (chậm) là dấu cách thường", f.text, "chào.  "); }

        // 14. VNI
        { Composer c = new Composer(); c.method = VietEngine.VNI; FakeField f = new FakeField();
          type(c, f, "Vie6t5 Nam d9u7o7ng2 so61 123");
          check("VNI", f.text, "Việt Nam đường số 123"); }

        // 15. Ghi thất bại một lần (app tạo lại ô nhập), lượt sau vẫn gõ được
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "xin ");
          f.failWrites = 1;
          clock += 200;
          Composer.Result r = c.apply(f, Arrays.asList(Composer.Event.ch('c', clock, ++seq)));
          // dịch vụ sẽ tìm lại ô nhập và chạy lại đúng lượt đó
          if (!r.ok) c.apply(f, Arrays.asList(Composer.Event.ch('c', clock, seq)));
          type(c, f, "hao");
          check("ghi lỗi một lần vẫn gõ tiếp được", f.text, "xin chao"); }

        // 16. App tự sửa nội dung giữa lúc gõ (vd thêm ký tự): không ghi đè chữ của app
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "tie");
          f.appSets("tie!");
          type(c, f, "s");
          check("app sửa ô giữa chừng", f.text, "tie!s"); }

        // 17. Ô nhập bị làm mới giữa từ (RESET) vẫn bỏ dấu đúng
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "tieen");
          c.apply(f, Arrays.asList(Composer.Event.reset(++seq)));
          type(c, f, "gs");
          check("làm mới giữa từ", f.text, "tiếng"); }

        // 18. Giọng nói: tự thêm dấu cách
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "chaof");
          c.apply(f, Arrays.asList(Composer.Event.text("bạn khỏe không", true, ++seq)));
          check("chèn chữ từ giọng nói", f.text, "chào bạn khỏe không"); }

        // 19. Chữ hoa đầu câu (shift) + bỏ dấu
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "Hoaf DDaf Nawngx");
          check("chữ hoa", f.text, "Hòa Đà Nẵng"); }

        // 20. Tắt tiếng Việt (EN): gõ thẳng
        { Composer c = new Composer(); c.vietnamese = false; FakeField f = new FakeField();
          type(c, f, "hoaf ddi");
          check("chế độ EN", f.text, "hoaf ddi"); }

        // 21. Kết quả trả về cho tự viết hoa
        { Composer c = new Composer(); FakeField f = new FakeField();
          type(c, f, "chaof. ");
          clock += 200;
          Composer.Result r = c.apply(f, Arrays.asList(Composer.Event.reset(++seq)));
          check("chữ trước con trỏ (tự viết hoa)", r.beforeCursor + "|" + r.composing, "chào. |false"); }

        // 22. Bàn phím đóng rồi mở lại, ô còn chữ cũ người dùng chưa gửi: gõ nối tiếp đúng
        { Composer c = new Composer(); FakeField f = new FakeField();
          f.appSets("Mai đi ");
          c.apply(f, Arrays.asList(Composer.Event.reset(++seq)));
          type(c, f, "chowj nhes");
          check("mở lại bàn phím, gõ nối tiếp", f.text, "Mai đi chợ nhé"); }

        System.out.println();
        System.out.println(fails == 0 ? "TẤT CẢ " + total + " TÌNH HUỐNG ĐỀU ĐÚNG" : fails + "/" + total + " tình huống SAI");
    }
}
