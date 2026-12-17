package fungsi;

import AESsecurity.EnkripsiAES;
import java.net.InetAddress;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

/**
 * RSPK: pengaturan yang diubah lewat UI (bukan setting/database-extra.xml), disimpan di DB SIMRS
 * sehingga berlaku untuk semua komputer. Nilai rahasia (password, token) dienkripsi EnkripsiAES.
 *
 * Tabel dibuat otomatis:
 * - rspk_pengaturan   : kunci-nilai umum (GOWA_*, TELEGRAM_*).
 * - rspk_wa_komputer  : device WA (GOWA) milik tiap komputer, dikenali dari nama komputer (hostname).
 *
 * Dibaca dengan cache singkat supaya pemanggilan berulang (mis. tiap kirim WA / tiap hapus data) tidak
 * menambah query; perubahan dari UI langsung berlaku di komputer yang mengubah (cache dikosongkan) dan
 * paling lambat {@link #CACHE_MS} di komputer lain.
 */
public final class PengaturanRSPK {
    public static final String GOWA_BASE_URL = "GOWA_BASE_URL", GOWA_USERNAME = "GOWA_USERNAME",
            GOWA_PASSWORD = "GOWA_PASSWORD", GOWA_DEVICE_DEFAULT = "GOWA_DEVICE_DEFAULT",
            TELEGRAM_AKTIF = "TELEGRAM_AKTIF", TELEGRAM_BOT_TOKEN = "TELEGRAM_BOT_TOKEN",
            TELEGRAM_CHAT_ID = "TELEGRAM_CHAT_ID", TELEGRAM_PENGECUALIAN = "TELEGRAM_PENGECUALIAN";

    /** Tabel yang tidak dilaporkan ke Telegram bila belum diatur (data sementara/antrian tampilan). */
    public static final String PENGECUALIAN_BAWAAN =
            "temporary%,tamp%,temppanggil%,set_no_rkm_medis,antri%,rspk_telegram_antrian";

    static final long CACHE_MS = 60_000L;

    private static final String DDL_PENGATURAN =
        "CREATE TABLE IF NOT EXISTS rspk_pengaturan ("+
        "kunci varchar(50) NOT NULL,"+
        "nilai text,"+
        "diubah datetime DEFAULT NULL,"+
        "oleh varchar(30) DEFAULT NULL,"+
        "PRIMARY KEY (kunci)"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1";
    private static final String DDL_KOMPUTER =
        "CREATE TABLE IF NOT EXISTS rspk_wa_komputer ("+
        "hostname varchar(100) NOT NULL,"+
        "device_id varchar(100) NOT NULL,"+
        "keterangan varchar(100) DEFAULT NULL,"+
        "diubah datetime DEFAULT NULL,"+
        "PRIMARY KEY (hostname)"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1";

    private static volatile Boolean siap = null;
    private static volatile Map<String,String> cache = null;
    private static volatile long cacheWaktu = 0;
    private static volatile String deviceKomputer = null;
    private static volatile long deviceWaktu = 0;
    private static volatile String hostname = null;

    private PengaturanRSPK() {}

    /** Membuat tabel bila belum ada; false bila DB tidak bisa dipakai (pemanggil memakai cadangan xml). */
    public static boolean siap() {
        if (siap == null) {
            synchronized (PengaturanRSPK.class) {
                if (siap == null) {
                    boolean ok = false;
                    try {
                        Connection c = koneksiDB.condb();
                        // DDL lewat koneksi terpisah: CREATE TABLE memicu commit implisit, sedangkan siap() bisa
                        // dipanggil di tengah transaksi koneksi bersama (DELETE pertama -> TelegramHapus.catat).
                        try (Connection ddl = koneksiDB.newTransactionalConnection();
                             Statement st = ddl.createStatement()) {
                            st.execute(DDL_PENGATURAN);
                            st.execute(DDL_KOMPUTER);
                            ok = true;
                        } catch (Exception e) {
                            System.out.println("Notif Pengaturan RSPK : gagal membuat tabel - " + e.getMessage());
                            try (Statement st = c.createStatement();
                                 ResultSet rs = st.executeQuery("select count(*) from rspk_pengaturan where 1=0")) {
                                ok = true;
                            }
                        }
                    } catch (Exception e) {
                        System.out.println("Notif Pengaturan RSPK : tabel tidak tersedia - " + e.getMessage());
                    }
                    siap = ok;
                }
            }
        }
        return siap;
    }

    private static Map<String,String> muat() {
        Map<String,String> m = cache;
        if (m != null && System.currentTimeMillis() - cacheWaktu < CACHE_MS) {
            return m;
        }
        Map<String,String> baru = new HashMap<>();
        if (siap()) {
            try (Statement st = koneksiDB.condb().createStatement();
                 ResultSet rs = st.executeQuery("select kunci,nilai from rspk_pengaturan")) {
                while (rs.next()) {
                    baru.put(rs.getString(1), rs.getString(2) == null ? "" : rs.getString(2));
                }
            } catch (Exception e) {
                System.out.println("Notif Pengaturan RSPK : " + e.getMessage());
                if (m != null) {
                    return m;
                }
            }
        }
        cache = baru;
        cacheWaktu = System.currentTimeMillis();
        return baru;
    }

    /** Nilai polos; "" bila belum diatur. */
    public static String ambil(String kunci) {
        String v = muat().get(kunci);
        return v == null ? "" : v.trim();
    }

    /** Nilai rahasia yang tersimpan terenkripsi; "" bila belum diatur atau gagal didekripsi. */
    public static String ambilRahasia(String kunci) {
        String v = ambil(kunci);
        if (v.isEmpty()) {
            return "";
        }
        try {
            String d = EnkripsiAES.decrypt(v);
            return d == null ? "" : d.trim();
        } catch (Exception e) {
            System.out.println("Notif Pengaturan RSPK : gagal dekripsi " + kunci);
            return "";
        }
    }

    public static boolean ada(String kunci) {
        return muat().containsKey(kunci) && !ambil(kunci).isEmpty();
    }

    public static void simpan(String kunci, String nilai) throws Exception {
        if (!siap()) {
            throw new Exception("Tabel rspk_pengaturan tidak tersedia");
        }
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "insert into rspk_pengaturan(kunci,nilai,diubah,oleh) values(?,?,now(),?) "+
                "on duplicate key update nilai=values(nilai),diubah=now(),oleh=values(oleh)")) {
            ps.setString(1, kunci);
            ps.setString(2, nilai == null ? "" : nilai.trim());
            ps.setString(3, akses.getkode());
            ps.executeUpdate();
        }
        segarkan();
    }

    public static void simpanRahasia(String kunci, String nilai) throws Exception {
        simpan(kunci, (nilai == null || nilai.trim().isEmpty()) ? "" : EnkripsiAES.encrypt(nilai.trim()));
    }

    /** Kosongkan cache supaya pembacaan berikutnya mengambil ulang dari DB. */
    public static void segarkan() {
        cache = null;
        deviceKomputer = null;
    }

    /** Nama komputer ini (hostname); dipakai sebagai kunci device WA per komputer. */
    public static String namaKomputer() {
        if (hostname == null) {
            String h = "";
            try {
                h = InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                h = System.getenv("COMPUTERNAME");
            }
            hostname = (h == null || h.trim().isEmpty()) ? "tanpa-nama" : h.trim();
        }
        return hostname;
    }

    /** Device WA khusus komputer ini; "" bila komputer ini belum punya device sendiri. */
    public static String deviceKomputerIni() {
        String d = deviceKomputer;
        if (d != null && System.currentTimeMillis() - deviceWaktu < CACHE_MS) {
            return d;
        }
        d = "";
        if (siap()) {
            try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                    "select device_id from rspk_wa_komputer where hostname=?")) {
                ps.setString(1, namaKomputer());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getString(1) != null) {
                        d = rs.getString(1).trim();
                    }
                }
            } catch (Exception e) {
                System.out.println("Notif Pengaturan RSPK : " + e.getMessage());
            }
        }
        deviceKomputer = d;
        deviceWaktu = System.currentTimeMillis();
        return d;
    }

    public static void simpanDeviceKomputer(String host, String deviceId, String keterangan) throws Exception {
        if (!siap()) {
            throw new Exception("Tabel rspk_wa_komputer tidak tersedia");
        }
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "insert into rspk_wa_komputer(hostname,device_id,keterangan,diubah) values(?,?,?,now()) "+
                "on duplicate key update device_id=values(device_id),keterangan=values(keterangan),diubah=now()")) {
            ps.setString(1, host);
            ps.setString(2, deviceId);
            ps.setString(3, keterangan);
            ps.executeUpdate();
        }
        segarkan();
    }

    public static void hapusDeviceKomputer(String host) throws Exception {
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "delete from rspk_wa_komputer where hostname=?")) {
            ps.setString(1, host);
            ps.executeUpdate();
        }
        segarkan();
    }
}
