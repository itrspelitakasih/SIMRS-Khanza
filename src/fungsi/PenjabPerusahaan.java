package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * RSPK: pemetaan Jenis Bayar (penjab) ke Perusahaan Pasien (perusahaan_pasien).
 * Bila jenis bayar sebuah perusahaan dipilih (registrasi / data pasien), Instansi Pasien
 * otomatis diisi perusahaan pasangannya, supaya petugas tidak salah memilih perusahaan.
 * Jenis bayar asuransi/umum yang dipakai banyak perusahaan cukup tidak dipetakan.
 */
public final class PenjabPerusahaan {
    private static volatile Boolean aktif = null;

    private PenjabPerusahaan() {}

    public static final String DDL =
        "CREATE TABLE IF NOT EXISTS penjab_perusahaan ("+
        "kd_pj char(3) NOT NULL,"+
        "kode_perusahaan varchar(8) NOT NULL,"+
        "PRIMARY KEY (kd_pj),"+
        "KEY kode_perusahaan (kode_perusahaan),"+
        "CONSTRAINT penjab_perusahaan_ibfk_1 FOREIGN KEY (kd_pj) REFERENCES penjab (kd_pj) ON DELETE CASCADE ON UPDATE CASCADE,"+
        "CONSTRAINT penjab_perusahaan_ibfk_2 FOREIGN KEY (kode_perusahaan) REFERENCES perusahaan_pasien (kode_perusahaan) ON DELETE CASCADE ON UPDATE CASCADE"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci";

    public static boolean aktif() {
        if (aktif == null) {
            synchronized (PenjabPerusahaan.class) {
                if (aktif == null) {
                    boolean ok = false;
                    Connection c = koneksiDB.condb();
                    try (Statement st = c.createStatement()) {
                        st.execute(DDL);
                        ok = true;
                    } catch (Exception e) {
                        System.out.println("Notif Jenis Bayar Perusahaan : gagal membuat tabel - " + e.getMessage());
                        try (Statement st = c.createStatement();
                             ResultSet rs = st.executeQuery("select count(*) from penjab_perusahaan where 1=0")) {
                            ok = true;
                        } catch (Exception e2) {
                            System.out.println("Notif Jenis Bayar Perusahaan : tabel tidak tersedia - " + e2.getMessage());
                        }
                    }
                    aktif = ok;
                }
            }
        }
        return aktif;
    }

    /** {kode_perusahaan, nama_perusahaan} pasangan jenis bayar, null bila tidak dipetakan. */
    public static String[] ambil(String kdPj) {
        if (kdPj == null || kdPj.trim().equals("") || !aktif()) return null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select pp.kode_perusahaan,ifnull(pp.nama_perusahaan,'') from penjab_perusahaan m "+
                "inner join perusahaan_pasien pp on pp.kode_perusahaan=m.kode_perusahaan where m.kd_pj=?")) {
            ps.setString(1, kdPj.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return new String[]{rs.getString(1), rs.getString(2)};
            }
        } catch (Exception e) {
            System.out.println("Notif Jenis Bayar Perusahaan : " + e.getMessage());
        }
        return null;
    }

    /** Simpan / ganti pasangan; kode perusahaan kosong = pemetaan dihapus. */
    public static void simpan(String kdPj, String kodePerusahaan) {
        if (kdPj == null || kdPj.trim().equals("") || !aktif()) return;
        String kode = kodePerusahaan == null ? "" : kodePerusahaan.trim();
        try {
            if (kode.equals("") || kode.equals("-")) {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement("delete from penjab_perusahaan where kd_pj=?")) {
                    ps.setString(1, kdPj.trim());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                        "insert into penjab_perusahaan (kd_pj,kode_perusahaan) values (?,?) on duplicate key update kode_perusahaan=values(kode_perusahaan)")) {
                    ps.setString(1, kdPj.trim());
                    ps.setString(2, kode);
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Jenis Bayar Perusahaan : gagal simpan - " + e.getMessage());
        }
    }

    /**
     * Untuk peringatan di Registrasi: {nama perusahaan jenis bayar, nama Instansi Pasien} bila jenis bayar
     * dipasangkan ke perusahaan lain dari Instansi Pasien yang tercatat; null bila sama, tidak dipasangkan,
     * atau Instansi Pasien masih kosong/SWASTA/WIRASWASTA (cukup diisi otomatis). Satu query.
     */
    public static String[] beda(String noRm, String kdPj) {
        if (noRm == null || noRm.trim().equals("") || kdPj == null || kdPj.trim().equals("") || !aktif()) return null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select ifnull(pm.nama_perusahaan,m.kode_perusahaan),ifnull(pp.nama_perusahaan,p.perusahaan_pasien) "+
                "from pasien p inner join penjab_perusahaan m on m.kd_pj=? "+
                "left join perusahaan_pasien pm on pm.kode_perusahaan=m.kode_perusahaan "+
                "left join perusahaan_pasien pp on pp.kode_perusahaan=p.perusahaan_pasien "+
                "where p.no_rkm_medis=? and p.perusahaan_pasien<>m.kode_perusahaan "+
                "and p.perusahaan_pasien not in ('','-','S0040','S0007')")) {
            ps.setString(1, kdPj.trim());
            ps.setString(2, noRm.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return new String[]{rs.getString(1), rs.getString(2)};
            }
        } catch (Exception e) {
            System.out.println("Notif Jenis Bayar Perusahaan : " + e.getMessage());
        }
        return null;
    }

    /** jenis bayar umum/BPJS: bukan asuransi, tidak diperingatkan */
    private static final String BUKAN_ASURANSI = "'A14','BPJ','-','UMU'";

    /**
     * Untuk peringatan di Registrasi: jenis bayar asuransi (tidak dipasangkan ke perusahaan, bukan Cash/BPJS)
     * padahal Instansi Pasien sebuah perusahaan (nama PT atau punya jenis bayar sendiri).
     * Hasil {nama Instansi Pasien, daftar jenis bayar milik perusahaan itu (boleh kosong)}, null bila tidak perlu. Satu query.
     */
    public static String[] asuransiPadaPerusahaan(String noRm, String kdPj) {
        if (noRm == null || noRm.trim().equals("") || kdPj == null || kdPj.trim().equals("") || !aktif()) return null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select pp.nama_perusahaan,ifnull((select group_concat(pj.png_jawab order by pj.png_jawab separator ', ') "+
                "from penjab_perusahaan m2 inner join penjab pj on pj.kd_pj=m2.kd_pj "+
                "where m2.kode_perusahaan=p.perusahaan_pasien and pj.status='1'),'') "+
                "from pasien p inner join perusahaan_pasien pp on pp.kode_perusahaan=p.perusahaan_pasien "+
                "where p.no_rkm_medis=? and ? not in ("+BUKAN_ASURANSI+") "+
                "and not exists (select 1 from penjab_perusahaan m where m.kd_pj=?) "+
                "and (upper(trim(pp.nama_perusahaan)) like 'PT%' or exists (select 1 from penjab_perusahaan m3 where m3.kode_perusahaan=p.perusahaan_pasien))")) {
            ps.setString(1, noRm.trim());
            ps.setString(2, kdPj.trim());
            ps.setString(3, kdPj.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return new String[]{rs.getString(1).trim(), rs.getString(2)};
            }
        } catch (Exception e) {
            System.out.println("Notif Jenis Bayar Perusahaan : " + e.getMessage());
        }
        return null;
    }

    /**
     * Untuk peringatan di Registrasi: true bila Instansi Pasien masih kosong / "-"
     * dan tidak akan terisi otomatis (jenis bayar tidak dipasangkan ke perusahaan). Satu query.
     */
    public static boolean instansiKosong(String noRm, String kdPj) {
        if (noRm == null || noRm.trim().equals("")) return false;
        String sql = "select count(*) from pasien p where p.no_rkm_medis=? and trim(ifnull(p.perusahaan_pasien,'')) in ('','-')";
        boolean adaPeta = aktif();
        if (adaPeta) sql += " and not exists (select 1 from penjab_perusahaan m where m.kd_pj=?)";
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            ps.setString(1, noRm.trim());
            if (adaPeta) ps.setString(2, kdPj == null ? "" : kdPj.trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        } catch (Exception e) {
            System.out.println("Notif Jenis Bayar Perusahaan : " + e.getMessage());
        }
        return false;
    }

    /**
     * Setelah registrasi: Instansi Pasien disamakan dengan perusahaan pasangan jenis bayar.
     * Tidak mengubah apa pun bila jenis bayar tidak dipetakan. Satu query.
     */
    public static void samakanPasien(String noRm, String kdPj) {
        if (noRm == null || noRm.trim().equals("") || kdPj == null || kdPj.trim().equals("") || !aktif()) return;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "update pasien inner join penjab_perusahaan m on m.kd_pj=? "+
                "set pasien.perusahaan_pasien=m.kode_perusahaan "+
                "where pasien.no_rkm_medis=? and pasien.perusahaan_pasien<>m.kode_perusahaan")) {
            ps.setString(1, kdPj.trim());
            ps.setString(2, noRm.trim());
            ps.executeUpdate();
        } catch (Exception e) {
            System.out.println("Notif Jenis Bayar Perusahaan : gagal menyamakan pasien - " + e.getMessage());
        }
    }
}
