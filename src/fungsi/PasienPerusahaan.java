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
        "mess varchar(10) NOT NULL DEFAULT '',"+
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
                        // kolom mess (Mess/Non Mess) menyusul untuk tabel yang dibuat sebelum 202612.19
                        boolean adaMess;
                        try (ResultSet rs = st.executeQuery("show columns from pasien_perusahaan like 'mess'")) {
                            adaMess = rs.next();
                        }
                        if (!adaMess) {
                            st.execute("alter table pasien_perusahaan add column mess varchar(10) NOT NULL DEFAULT '' after anak_ke");
                        }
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

    /**
     * Untuk peringatan di Registrasi: nama perusahaan bila pasien anak karyawan (penanggung jawab AYAH/IBU,
     * Instansi Pasien terisi) tetapi "Anak ke" belum diisi; null bila tidak perlu diperingatkan
     * atau isian tanggungan perusahaan tidak ditampilkan (Set RM). Satu query.
     */
    public static String anakKeBelumDiisi(String noRm) {
        if (noRm == null || noRm.trim().equals("") || !aktif()) return null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select ifnull(p.keluarga,''),ifnull(p.perusahaan_pasien,''),ifnull(pp.nama_perusahaan,p.perusahaan_pasien),"+
                "ifnull(ppr.anak_ke,''),(select s.tampilkan_perusahaan from set_pasien_perusahaan s limit 1) "+
                "from pasien p left join perusahaan_pasien pp on pp.kode_perusahaan=p.perusahaan_pasien "+
                "left join pasien_perusahaan ppr on ppr.no_rkm_medis=p.no_rkm_medis where p.no_rkm_medis=?")) {
            ps.setString(1, noRm);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String keluarga = rs.getString(1).trim(), kode = rs.getString(2).trim();
                    boolean anak = keluarga.equals("AYAH") || keluarga.equals("IBU");
                    boolean adaPerusahaan = !kode.equals("") && !kode.equals("-");
                    if ("Yes".equals(rs.getString(5)) && anak && adaPerusahaan && rs.getString(4).trim().equals("")) {
                        return rs.getString(3);
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Pasien Perusahaan : " + e.getMessage());
        }
        return null;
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

    /** Isi Mess/Non Mess ("MESS", "NON MESS" atau ""), "" bila bukan tanggungan perusahaan. */
    public static String ambilMess(String noRm) {
        if (noRm == null || noRm.trim().equals("") || !aktif()) return "";
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement("select mess from pasien_perusahaan where no_rkm_medis=?")) {
            ps.setString(1, noRm);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1) == null ? "" : rs.getString(1);
            }
        } catch (Exception e) {
            System.out.println("Notif Pasien Perusahaan : " + e.getMessage());
        }
        return "";
    }

    /** Simpan / ganti termasuk Mess/Non Mess; tanggungan=false = baris dihapus. */
    public static void simpan(String noRm, boolean tanggungan, String anakKe, String mess) {
        if (noRm == null || noRm.trim().equals("") || !aktif()) return;
        if (!tanggungan) {
            simpan(noRm, false, anakKe);
            return;
        }
        String isiMess = mess == null ? "" : mess.trim();
        if (isiMess.equals("-")) isiMess = "";
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "insert into pasien_perusahaan (no_rkm_medis,anak_ke,mess) values (?,?,?) on duplicate key update anak_ke=values(anak_ke),mess=values(mess)")) {
            ps.setString(1, noRm);
            ps.setString(2, anakKe == null ? "" : anakKe.trim());
            ps.setString(3, isiMess);
            ps.executeUpdate();
        } catch (Exception e) {
            System.out.println("Notif Pasien Perusahaan : gagal simpan - " + e.getMessage());
        }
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
