package vn.vietflipkey;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Gọi GIPHY API (https://developers.giphy.com). Chạy trên luồng nền. */
public final class Giphy {

    public static final class Gif {
        public final String id, previewUrl, sendUrl;
        public final int previewW, previewH;
        Gif(String id, String previewUrl, int w, int h, String sendUrl) {
            this.id = id; this.previewUrl = previewUrl; this.previewW = w; this.previewH = h; this.sendUrl = sendUrl;
        }
    }

    private Giphy() {}

    /** query rỗng = GIF đang thịnh hành. */
    public static List<Gif> fetch(String apiKey, String query, int limit) throws Exception {
        String base = "https://api.giphy.com/v1/gifs/";
        String url = (query == null || query.trim().isEmpty())
                ? base + "trending?api_key=" + enc(apiKey) + "&limit=" + limit + "&rating=pg-13"
                : base + "search?api_key=" + enc(apiKey) + "&q=" + enc(query.trim()) + "&limit=" + limit
                        + "&rating=pg-13&lang=vi";
        JSONObject root = new JSONObject(new String(get(url), "UTF-8"));
        JSONArray data = root.getJSONArray("data");
        List<Gif> out = new ArrayList<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject g = data.getJSONObject(i);
            JSONObject im = g.getJSONObject("images");
            JSONObject prev = pick(im, "fixed_width_small", "fixed_width", "preview_gif");
            JSONObject send = pick(im, "downsized", "fixed_height", "original");
            if (prev == null || send == null) continue;
            out.add(new Gif(g.optString("id"), prev.optString("url"),
                    prev.optInt("width", 100), prev.optInt("height", 100), send.optString("url")));
        }
        return out;
    }

    private static JSONObject pick(JSONObject im, String... keys) {
        for (String k : keys) {
            JSONObject o = im.optJSONObject(k);
            if (o != null && !o.optString("url").isEmpty()) return o;
        }
        return null;
    }

    public static byte[] get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", "VietFlipKey/2");
        int code = c.getResponseCode();
        if (code == 401 || code == 403) throw new SecurityException("API key GIPHY không hợp lệ");
        if (code == 429) throw new IllegalStateException("Đã hết lượt tìm GIF trong giờ này");
        if (code / 100 != 2) throw new IllegalStateException("GIPHY lỗi " + code);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    public static File download(String url, File dir, String name) throws Exception {
        dir.mkdirs();
        File f = new File(dir, name);
        if (f.exists() && f.length() > 0) return f;
        byte[] b = get(url);
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
        return f;
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }
}
