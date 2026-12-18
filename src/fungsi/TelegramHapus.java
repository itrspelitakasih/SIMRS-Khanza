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
import java.util.HashMap;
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
 * Pesan ditulis dalam bahasa biasa: nama tabel & kolom diterjemahkan (lihat {@link KamusHapus}), kode
 * barang/tindakan/dokter dilengkapi namanya, dan nama menu (form) asal penghapusan ikut disebut.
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

    private static final ConcurrentLinkedQueue<Catatan> ANTREAN = new ConcurrentLinkedQueue<>();

    /** Satu perintah DELETE yang dicatat; diubah menjadi kalimat saat dikirim (di thread latar). */
    static final class Catatan {
        final Date waktu;
        final String kode, petugas, menu, tabel, kondisi;
        Catatan(Date waktu, String kode, String petugas, String menu, String tabel, String kondisi) {
            this.waktu = waktu;
            this.kode = kode;
            this.petugas = petugas;
            this.menu = menu;
            this.tabel = tabel;
            this.kondisi = kondisi;
        }
    }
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
            ANTREAN.add(new Catatan(new Date(), kode, namaPetugas(kode), KamusHapus.menuPemanggil(), tabel, kondisi));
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
                    return rs.next() ? rs.getString(1) : "";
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
            List<Catatan> daftar = new ArrayList<>();
            Catatan c;
            while ((c = ANTREAN.poll()) != null) {
                daftar.add(c);
            }
            if (!daftar.isEmpty()) {
                for (String isi : susunPesan(daftar, true)) {
                    pesan.add(kepala + isi);
                }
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
        List<Catatan> daftar = new ArrayList<>();
        Catatan c;
        while ((c = ANTREAN.poll()) != null) {
            daftar.add(c);
        }
        // saat aplikasi ditutup tidak mencari nama barang/tindakan ke database (cepat), kode tetap tampil
        for (String isi : susunPesan(daftar, false)) {
            sisa.add("\uD83D\uDDD1 Penghapusan data SIMRS (tertunda)\nKomputer: " + PengaturanRSPK.namaKomputer() + "\n" + isi);
        }
        tulisSisa(sisa);
    }

    /**
     * Susun catatan menjadi teks pesan (dipecah per ~3800 karakter). Catatan berurutan dari petugas & menu
     * yang sama dalam menit yang sama digabung di bawah satu judul. cariNama: lengkapi kode dengan nama dari DB
     * lewat koneksi terpisah (tidak memakai koneksi bersama form).
     */
    static List<String> susunPesan(List<Catatan> daftar, boolean cariNama) {
        List<String> hasil = new ArrayList<>();
        Map<String,String> nama = new HashMap<>();
        java.sql.Connection db = null;
        try {
            if (cariNama) {
                try {
                    db = koneksiDB.newTransactionalConnection();
                } catch (Exception e) {
                    System.out.println("Notif Telegram Hapus : " + e.getMessage());
                }
            }
            SimpleDateFormat jam = new SimpleDateFormat("dd-MM-yyyy HH:mm");
            StringBuilder b = new StringBuilder();
            String grupSebelum = "";
            for (Catatan c : daftar) {
                String judul = "\n" + jam.format(c.waktu) + " \u2022 "
                        + (c.petugas.isEmpty() ? c.kode : c.petugas + " (" + c.kode + ")")
                        + (c.menu.isEmpty() ? "" : "\nMenu: " + c.menu) + "\n";
                String baris = "\u2022 " + KamusHapus.kalimat(c.tabel, c.kondisi, db, nama) + "\n";
                boolean grupBaru = !judul.equals(grupSebelum);
                int tambah = (grupBaru ? judul.length() : 0) + baris.length();
                if (b.length() > 0 && b.length() + tambah > MAKS_PESAN) {
                    hasil.add(b.toString().trim());
                    b.setLength(0);
                    grupBaru = true;
                }
                if (grupBaru) {
                    b.append(judul);
                    grupSebelum = judul;
                }
                b.append(baris);
            }
            if (b.length() > 0) {
                hasil.add(b.toString().trim());
            }
        } finally {
            if (db != null) {
                try {
                    db.rollback();
                    db.close();
                } catch (Exception e) {
                    // abaikan
                }
            }
        }
        return hasil;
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
