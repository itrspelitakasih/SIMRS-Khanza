package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * RSPK: data pasien tanggungan perusahaan (anak ke-), seperti data TNI/POLRI.
 * Perusahaannya = Instansi Pasien (pasien.perusahaan_pasien); di sini hanya ditandai
 * pasien itu tanggungan perusahaan dan anak ke berapa.
 * Tampil di data Pasien bila Set RM > Pengaturan Perusahaan = Yes (tabel set_pasien_perusahaan).
 * Tabel dibuat otomatis bila belum ada.
 */
public final class PasienPerusahaan {
    private static volatile Boolean aktif = null;

    private PasienPerusahaan() {}

    public static final String DDL_SETTING =
        "CREATE TABLE IF NOT EXISTS set_pasien_perusahaan ("+
        "tampilkan_perusahaan enum('Yes','No') NOT NULL"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci";

    public static final String DDL =
        "CREATE TABLE IF NOT EXISTS pasien_perusahaan ("+
        "no_rkm_medis varchar(15) NOT NULL,"+
        "anak_ke varchar(3) NOT NULL DEFAULT '',"+
        "PRIMARY KEY (no_rkm_medis),"+
        "CONSTRAINT pasien_perusahaan_ibfk_1 FOREIGN KEY (no_rkm_medis) REFERENCES pasien (no_rkm_medis) ON DELETE CASCADE ON UPDATE CASCADE"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci";

    public static boolean aktif() {
        if (aktif == null) {
            synchronized (PasienPerusahaan.class) {
                if (aktif == null) {
                    boolean ok = false;
                    Connection c = koneksiDB.condb();
                    try (Statement st = c.createStatement()) {
                        st.execute(DDL_SETTING);
                        st.execute(DDL);
                        ok = true;
                    } catch (Exception e) {
                        System.out.println("Notif Pasien Perusahaan : gagal membuat tabel - " + e.getMessage());
                        try (Statement st = c.createStatement();
                             ResultSet rs = st.executeQuery("select (select count(*) from set_pasien_perusahaan),(select count(*) from pasien_perusahaan where 1=0)")) {
                            ok = true;
                        } catch (Exception e2) {
                            System.out.println("Notif Pasien Perusahaan : tabel tidak tersedia - " + e2.getMessage());
                        }
                    }
                    aktif = ok;
                }
            }
        }
        return aktif;
    }

    /** Isi pengaturan (Yes/No), null bila belum diatur. */
    public static String pengaturan() {
        if (!aktif()) return null;
        try (Statement st = koneksiDB.condb().createStatement();
             ResultSet rs = st.executeQuery("select tampilkan_perusahaan from set_pasien_perusahaan limit 1")) {
            if (rs.next()) return rs.getString(1);
        } catch (Exception e) {
            System.out.println("Notif Pasien Perusahaan : " + e.getMessage());
        }
        return null;
    }

    /** true bila isian tanggungan perusahaan ditampilkan di data Pasien. */
    public static boolean tampilkan() {
        return "Yes".equals(pengaturan());
    }

    /** null = bukan tanggungan perusahaan; selain itu isi "anak ke" (boleh kosong). */
    public static String ambil(String noRm) {
        if (noRm == null || noRm.trim().equals("") || !aktif()) return null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement("select anak_ke from pasien_perusahaan where no_rkm_medis=?")) {
            ps.setString(1, noRm);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1) == null ? "" : rs.getString(1);
            }
        } catch (Exception e) {
            System.out.println("Notif Pasien Perusahaan : " + e.getMessage());
        }
        return null;
    }

    /** Simpan / ganti; tanggungan=false = baris dihapus. */
    public static void simpan(String noRm, boolean tanggungan, String anakKe) {
        if (noRm == null || noRm.trim().equals("") || !aktif()) return;
        String anak = anakKe == null ? "" : anakKe.trim();
        try {
            if (!tanggungan) {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement("delete from pasien_perusahaan where no_rkm_medis=?")) {
                    ps.setString(1, noRm);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                        "insert into pasien_perusahaan (no_rkm_medis,anak_ke) values (?,?) on duplicate key update anak_ke=values(anak_ke)")) {
                    ps.setString(1, noRm);
                    ps.setString(2, anak);
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Pasien Perusahaan : gagal simpan - " + e.getMessage());
        }
    }
}
