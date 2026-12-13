package fungsi;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RSPK: laporan penghapusan data ke Telegram. Dipanggil dari {@link sekuel#SimpanTrack(String)} untuk setiap
 * perintah DELETE yang lewat fungsi pusat sekuel. Isi laporan: waktu, petugas, komputer/IP, nama tabel dan
 * kondisi hapus (kunci data seperti No.Rawat/No.RM) - tanpa nama pasien.
 *
 * Tidak memperlambat form: catat() hanya memasukkan baris ke antrean memori; pengiriman dikumpulkan dan
 * dikirim tiap {@link #JEDA_DETIK} detik di thread latar. Pengiriman tidak memakai koneksi DB (agar tidak
 * ikut transaksi form yang sedang berjalan); bila Telegram/internet gagal, pesan disimpan di
 * cache/telegram-antrian.txt dan dicoba lagi pada putaran berikutnya.
 */
public final class TelegramHapus {
    static final int JEDA_DETIK = 10;
    private static final int MAKS_PESAN = 3800;
    private static final Pattern POLA_TABEL = Pattern.compile("^delete\\s+(?:.*?\\s)?from\\s+`?([a-z0-9_$]+)`?", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern POLA_KONDISI = Pattern.compile("\\swhere\\s(.*)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final File FILE_ANTREAN = new File("cache", "telegram-antrian.txt");
    private static final String PEMISAH = "\n\u0000\n";

    private static final ConcurrentLinkedQueue<String> ANTREAN = new ConcurrentLinkedQueue<>();
    private static final Map<String,String> NAMA_PETUGAS = new ConcurrentHashMap<>();
    private static volatile ScheduledExecutorService pengirim = null;
    private static volatile String polaCache = null;
    private static volatile List<Pattern> pengecualian = new ArrayList<>();

    private TelegramHapus() {}

    /** Dipanggil untuk setiap SQL yang dicatat sekuel; hanya DELETE yang diproses. Tidak pernah melempar exception. */
    public static void catat(String sql) {
        try {
            if (sql == null) {
                return;
            }
            String s = sql.trim();
            if (s.length() < 7 || !s.regionMatches(true, 0, "delete", 0, 6)) {
                return;
            }
            if (!aktif()) {
                return;
            }
            Matcher m = POLA_TABEL.matcher(s);
            String tabel = m.find() ? m.group(1).toLowerCase() : "?";
            if (dikecualikan(tabel)) {
                return;
            }
            Matcher k = POLA_KONDISI.matcher(s);
            String kondisi = k.find() ? k.group(1).trim() : "(semua baris)";
            if (kondisi.length() > 300) {
                kondisi = kondisi.substring(0, 300) + "...";
            }
            String kode = akses.getkode() == null ? "-" : akses.getkode();
            ANTREAN.add(new SimpleDateFormat("dd-MM-yyyy HH:mm:ss").format(new Date())
                    + " | " + kode + namaPetugas(kode)
                    + "\n   " + tabel + " : " + kondisi);
            mulai();
        } catch (Throwable e) {
            System.out.println("Notif Telegram Hapus : " + e.getMessage());
        }
    }

    public static boolean aktif() {
        return PengaturanRSPK.siap()
                && "Yes".equalsIgnoreCase(PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_AKTIF))
                && !PengaturanRSPK.ambilRahasia(PengaturanRSPK.TELEGRAM_BOT_TOKEN).isEmpty()
                && !PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_CHAT_ID).isEmpty();
    }

    /** Pola pengecualian dipisah koma; % = karakter apa saja (seperti LIKE). */
    static boolean dikecualikan(String tabel) {
        String teks = PengaturanRSPK.ada(PengaturanRSPK.TELEGRAM_PENGECUALIAN)
                ? PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_PENGECUALIAN) : PengaturanRSPK.PENGECUALIAN_BAWAAN;
        if (!teks.equals(polaCache)) {
            List<Pattern> daftar = new ArrayList<>();
            for (String p : teks.split("[,;\\s]+")) {
                p = p.trim().toLowerCase();
                if (!p.isEmpty()) {
                    daftar.add(Pattern.compile(Pattern.quote(p).replace("%", "\\E.*\\Q")));
                }
            }
            pengecualian = daftar;
            polaCache = teks;
        }
        for (Pattern p : pengecualian) {
            if (p.matcher(tabel).matches()) {
                return true;
            }
        }
        return false;
    }

    private static String namaPetugas(String kode) {
        if (kode.equals("-") || kode.equalsIgnoreCase("Admin Utama")) {
            return "";
        }
        return NAMA_PETUGAS.computeIfAbsent(kode, kd -> {
            try (java.sql.PreparedStatement ps = koneksiDB.condb().prepareStatement(
                    "select nama from pegawai where nik=? union select nama from petugas where nip=? "+
                    "union select nm_dokter from dokter where kd_dokter=? limit 1")) {
                ps.setString(1, kd);
                ps.setString(2, kd);
                ps.setString(3, kd);
                try (java.sql.ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? " (" + rs.getString(1) + ")" : "";
                }
            } catch (Exception e) {
                return "";
            }
        });
    }

    private static void mulai() {
        if (pengirim == null) {
            synchronized (TelegramHapus.class) {
                if (pengirim == null) {
                    ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor(r -> {
                        Thread t = new Thread(r, "telegram-hapus");
                        t.setDaemon(true);
                        return t;
                    });
                    ex.scheduleWithFixedDelay(TelegramHapus::kirimAntrean, JEDA_DETIK, JEDA_DETIK, TimeUnit.SECONDS);
                    Runtime.getRuntime().addShutdownHook(new Thread(TelegramHapus::simpanSisa));
                    pengirim = ex;
                }
            }
        }
    }

    /** Satu putaran: kirim ulang sisa yang gagal, lalu antrean baru, dikelompokkan per pesan maks ~3800 karakter. */
    private static void kirimAntrean() {
        try {
            String token = PengaturanRSPK.ambilRahasia(PengaturanRSPK.TELEGRAM_BOT_TOKEN);
            String chat = PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_CHAT_ID);
            if (token.isEmpty() || chat.isEmpty()) {
                return;
            }
            List<String> pesan = bacaSisa();
            String kepala = "\uD83D\uDDD1 Penghapusan data SIMRS\nKomputer: " + PengaturanRSPK.namaKomputer()
                    + " (" + (akses.getalamatip() == null ? "-" : akses.getalamatip()) + ")\n";
            StringBuilder b = new StringBuilder();
            String baris;
            while ((baris = ANTREAN.poll()) != null) {
                if (b.length() > 0 && b.length() + baris.length() + 1 > MAKS_PESAN) {
                    pesan.add(kepala + b);
                    b.setLength(0);
                }
                b.append(b.length() > 0 ? "\n" : "").append(baris);
            }
            if (b.length() > 0) {
                pesan.add(kepala + b);
            }
            List<String> gagal = new ArrayList<>();
            for (String p : pesan) {
                if (!gagal.isEmpty()) {
                    gagal.add(p);
                    continue;
                }
                try {
                    kirim(token, chat, p);
                } catch (Exception e) {
                    System.out.println("Notif Telegram Hapus : " + e.getMessage());
                    gagal.add(p);
                }
            }
            tulisSisa(gagal);
        } catch (Throwable e) {
            System.out.println("Notif Telegram Hapus : " + e.getMessage());
        }
    }

    private static synchronized List<String> bacaSisa() {
        List<String> hasil = new ArrayList<>();
        try {
            if (FILE_ANTREAN.isFile()) {
                for (String p : new String(Files.readAllBytes(FILE_ANTREAN.toPath()), StandardCharsets.UTF_8).split(PEMISAH)) {
                    if (!p.trim().isEmpty()) {
                        hasil.add(p);
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Telegram Hapus : " + e.getMessage());
        }
        return hasil;
    }

    private static synchronized void tulisSisa(List<String> sisa) {
        try {
            if (sisa.isEmpty()) {
                if (FILE_ANTREAN.isFile()) {
                    FILE_ANTREAN.delete();
                }
                return;
            }
            // batasi supaya file tidak membesar tanpa batas saat internet lama putus
            List<String> simpan = sisa.size() > 500 ? sisa.subList(sisa.size() - 500, sisa.size()) : sisa;
            FILE_ANTREAN.getParentFile().mkdirs();
            Files.write(FILE_ANTREAN.toPath(), String.join(PEMISAH, simpan).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            System.out.println("Notif Telegram Hapus : " + e.getMessage());
        }
    }

    /** Saat aplikasi ditutup, baris yang belum sempat dikirim disimpan ke file agar terkirim saat aplikasi dibuka lagi. */
    private static void simpanSisa() {
        if (ANTREAN.isEmpty()) {
            return;
        }
        List<String> sisa = bacaSisa();
        StringBuilder b = new StringBuilder("\uD83D\uDDD1 Penghapusan data SIMRS (tertunda)\nKomputer: " + PengaturanRSPK.namaKomputer() + "\n");
        String baris;
        while ((baris = ANTREAN.poll()) != null) {
            b.append(baris).append("\n");
        }
        sisa.add(b.toString());
        tulisSisa(sisa);
    }

    /** Kirim pesan; dipakai juga oleh tombol Kirim Pesan Uji di UI. */
    public static void kirim(String token, String chatId, String teks) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.telegram.org/bot" + token + "/sendMessage").openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        String body = "chat_id=" + URLEncoder.encode(chatId, "UTF-8")
                + "&disable_web_page_preview=true&text=" + URLEncoder.encode(teks, "UTF-8");
        try (OutputStream o = c.getOutputStream()) {
            o.write(body.getBytes(StandardCharsets.UTF_8));
        }
        int kode = c.getResponseCode();
        if (kode >= 300) {
            String respon = "";
            try (InputStream in = c.getErrorStream()) {
                if (in != null) {
                    respon = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
            Matcher m = Pattern.compile("\"description\"\\s*:\\s*\"([^\"]*)\"").matcher(respon);
            throw new Exception("Telegram HTTP " + kode + (m.find() ? " - " + m.group(1) : ""));
        }
    }
}
