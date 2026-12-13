package komunikasi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDBWa;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * RSPK: pengelolaan device WhatsApp di server GOWA multi-device (v8 ke atas):
 * daftar/buat/hapus device, login dengan QR atau kode pairing, status, logout dan sambung ulang.
 * Server, user dan password dibaca dari koneksiDBWa (UI/DB, cadangan database-extra.xml);
 * boleh dioverride (untuk tombol Tes Koneksi sebelum disimpan) lewat konstruktor.
 */
public class GoWADevice {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final String baseUrl, user, pass;

    /** Status satu device. */
    public static class Status {
        public String deviceId = "", jid = "", nama = "", state = "";
        public boolean terhubung, login;
    }

    /** Hasil permintaan QR: link gambar dan masa berlaku (detik). */
    public static class QR {
        public String link = "";
        public int durasi = 30;
    }

    public GoWADevice() {
        this(koneksiDBWa.GOWA_BASE_URL(), koneksiDBWa.GOWA_USERNAME(), koneksiDBWa.GOWA_PASSWORD());
    }

    public GoWADevice(String baseUrl, String user, String pass) {
        String b = baseUrl == null ? "" : baseUrl.trim();
        while (b.endsWith("/")) {
            b = b.substring(0, b.length() - 1);
        }
        this.baseUrl = b;
        this.user = user == null ? "" : user.trim();
        this.pass = pass == null ? "" : pass;
    }

    /** Versi server dari /app/info, untuk tombol Tes Koneksi. */
    public String versi() throws Exception {
        JsonNode r = minta("GET", "/app/info", null);
        JsonNode res = r.path("results");
        String v = s(res.path("version"), "");
        if (v.isEmpty()) {
            v = s(res.path("app_version"), "");
        }
        return v.isEmpty() ? s(r.path("message"), "OK") : v;
    }

    public List<Status> daftar() throws Exception {
        JsonNode r = minta("GET", "/devices?limit=200&offset=0", null);
        JsonNode data = r.path("results").path("data");
        if (!data.isArray()) {
            data = r.path("results");
        }
        List<Status> hasil = new ArrayList<>();
        if (data.isArray()) {
            for (JsonNode d : data) {
                hasil.add(bacaStatus(d));
            }
        }
        return hasil;
    }

    /** Membuat device baru; tidak dianggap gagal bila device dengan ID itu sudah ada. */
    public void buat(String deviceId) throws Exception {
        try {
            minta("POST", "/devices", "{\"device_id\":\"" + json(deviceId) + "\"}");
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (!m.contains("409") && !m.toUpperCase().contains("ALREADY")) {
                throw e;
            }
        }
    }

    public Status status(String deviceId) throws Exception {
        JsonNode r = minta("GET", "/devices/" + enc(deviceId) + "/status", null);
        Status s = bacaStatus(r.path("results"));
        if (s.deviceId.isEmpty()) {
            s.deviceId = deviceId;
        }
        return s;
    }

    public QR loginQR(String deviceId) throws Exception {
        JsonNode r = minta("GET", "/devices/" + enc(deviceId) + "/login", null);
        QR q = new QR();
        q.link = s(r.path("results").path("qr_link"), "");
        q.durasi = r.path("results").path("qr_duration").asInt(30);
        if (q.link.isEmpty()) {
            throw new Exception(s(r.path("message"), "QR tidak tersedia (device mungkin sudah login)"));
        }
        return q;
    }

    /** Kode pairing untuk ditautkan lewat nomor HP (tanpa scan kamera). */
    public String loginKode(String deviceId, String nomor) throws Exception {
        JsonNode r = minta("POST", "/devices/" + enc(deviceId) + "/login/code",
                "{\"phone\":\"" + json(nomor) + "\"}");
        String kode = s(r.path("results").path("pair_code"), "");
        if (kode.isEmpty()) {
            throw new Exception(s(r.path("message"), "Kode pairing tidak diterima"));
        }
        return kode;
    }

    public void logout(String deviceId) throws Exception {
        minta("POST", "/devices/" + enc(deviceId) + "/logout", null);
    }

    public void sambungUlang(String deviceId) throws Exception {
        minta("POST", "/devices/" + enc(deviceId) + "/reconnect", null);
    }

    public void hapus(String deviceId) throws Exception {
        minta("DELETE", "/devices/" + enc(deviceId), null);
    }

    /** Unduh gambar QR (link /statics/... bisa butuh Basic Auth). */
    public byte[] unduh(String link) throws Exception {
        String url = link.startsWith("http") ? link : baseUrl + (link.startsWith("/") ? "" : "/") + link;
        // GOWA di belakang proxy https sering memberi link http:// -> 301 ke https (Java tidak ikut otomatis)
        if (baseUrl.startsWith("https://") && url.startsWith("http://")) {
            url = "https://" + url.substring(7);
        }
        for (int i = 0; i < 5; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(false);
            pasangAuth(c);
            int kode = c.getResponseCode();
            if (kode >= 300 && kode < 400) {
                String lokasi = c.getHeaderField("Location");
                c.disconnect();
                if (lokasi == null || lokasi.isEmpty()) {
                    throw new Exception("HTTP " + kode + " tanpa alamat tujuan saat mengunduh QR");
                }
                url = new URL(new URL(url), lokasi).toString();
                continue;
            }
            if (kode >= 400) {
                throw new Exception("HTTP " + kode + " saat mengunduh QR");
            }
            try (InputStream in = c.getInputStream()) {
                return baca(in);
            }
        }
        throw new Exception("Terlalu banyak pengalihan saat mengunduh QR");
    }

    private static Status bacaStatus(JsonNode d) {
        Status s = new Status();
        s.deviceId = teks(d, "device_id", "id");
        s.jid = teks(d, "jid", "");
        s.nama = teks(d, "display_name", "push_name");
        s.state = teks(d, "state", "");
        s.terhubung = d.path("is_connected").asBoolean(false) || "connected".equalsIgnoreCase(s.state) || "logged_in".equalsIgnoreCase(s.state);
        s.login = d.path("is_logged_in").asBoolean(false) || !s.jid.isEmpty() || "logged_in".equalsIgnoreCase(s.state);
        return s;
    }

    /** asText dengan nilai cadangan (Jackson lama belum punya asText(String)). */
    private static String s(JsonNode n, String cadangan) {
        return (n == null || n.isMissingNode() || n.isNull() || n.asText().isEmpty()) ? cadangan : n.asText();
    }

    private static String teks(JsonNode d, String a, String b) {
        String v = s(d.path(a), "");
        if (v.isEmpty() && !b.isEmpty()) {
            v = s(d.path(b), "");
        }
        return v;
    }

    private JsonNode minta(String metode, String path, String body) throws Exception {
        if (baseUrl.isEmpty()) {
            throw new Exception("Alamat server GOWA belum diisi");
        }
        HttpURLConnection c = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        c.setRequestMethod(metode);
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/json");
        pasangAuth(c);
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream o = c.getOutputStream()) {
                o.write(body.getBytes(StandardCharsets.UTF_8));
            }
        } else if (!"GET".equals(metode) && !"DELETE".equals(metode)) {
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(0);
        }
        int kode = c.getResponseCode();
        InputStream in = kode >= 400 ? c.getErrorStream() : c.getInputStream();
        String teks = in == null ? "" : new String(baca(in), StandardCharsets.UTF_8);
        JsonNode r;
        try {
            r = teks.trim().isEmpty() ? MAPPER.createObjectNode() : MAPPER.readTree(teks);
        } catch (Exception e) {
            r = MAPPER.createObjectNode();
        }
        if (kode >= 400) {
            String pesan = s(r.path("message"), "");
            if (kode == 401) {
                pesan = "user/password GOWA salah. " + pesan;
            } else if (kode == 404) {
                pesan = "alamat tidak ditemukan (server GOWA versi lama?). " + pesan;
            }
            throw new Exception("HTTP " + kode + " " + s(r.path("code"), "") + " " + pesan.trim());
        }
        return r;
    }

    private void pasangAuth(HttpURLConnection c) {
        if (!user.isEmpty()) {
            c.setRequestProperty("Authorization", "Basic " + Base64.getEncoder()
                    .encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8)));
        }
    }

    private static byte[] baca(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
        }
        return b.toByteArray();
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private static String json(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
