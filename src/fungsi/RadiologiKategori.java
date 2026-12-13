package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * RSPK: kategori tarif radiologi (Radiologi / USG), seperti kategori PK/PA/MB di tarif laboratorium.
 * Disimpan di tabel terpisah supaya insert jns_perawatan_radiologi bawaan Khanza (13 nilai) tidak berubah.
 * Hanya tarif non-Radiologi yang dicatat; tidak ada baris = Radiologi.
 */
public final class RadiologiKategori {
    public static final String RADIOLOGI = "Radiologi", USG = "USG";
    public static final String[] SEMUA = {RADIOLOGI, USG};
    private static volatile Boolean aktif = null;

    private RadiologiKategori() {}

    public static final String DDL =
        "CREATE TABLE IF NOT EXISTS jns_perawatan_radiologi_kategori ("+
        "kd_jenis_prw varchar(15) NOT NULL,"+
        "kategori varchar(20) NOT NULL,"+
        "PRIMARY KEY (kd_jenis_prw),"+
        "KEY kategori (kategori),"+
        "CONSTRAINT jns_perawatan_radiologi_kategori_ibfk_1 FOREIGN KEY (kd_jenis_prw) REFERENCES jns_perawatan_radiologi (kd_jenis_prw) ON DELETE CASCADE ON UPDATE CASCADE"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci";

    public static boolean aktif() {
        if (aktif == null) {
            synchronized (RadiologiKategori.class) {
                if (aktif == null) {
                    boolean ok = false;
                    Connection c = koneksiDB.condb();
                    try (Statement st = c.createStatement()) {
                        st.execute(DDL);
                        ok = true;
                    } catch (Exception e) {
                        System.out.println("Notif Kategori Radiologi : gagal membuat tabel - " + e.getMessage());
                        try (Statement st = c.createStatement();
                             ResultSet rs = st.executeQuery("select count(*) from jns_perawatan_radiologi_kategori where 1=0")) {
                            ok = true;
                        } catch (Exception e2) {
                            System.out.println("Notif Kategori Radiologi : tabel tidak tersedia - " + e2.getMessage());
                        }
                    }
                    aktif = ok;
                }
            }
        }
        return aktif;
    }

    /** Potongan SQL kategori untuk select; alias tabel tarif t, pakai bersama join(). */
    public static String kolom() {
        return aktif() ? "ifnull(rk.kategori,'" + RADIOLOGI + "')" : "'" + RADIOLOGI + "'";
    }

    /** left join kategori ke tabel tarif ber-alias/bernama {@code tabel}; "" bila tabel kategori tidak ada. */
    public static String join(String tabel) {
        return aktif() ? " left join jns_perawatan_radiologi_kategori rk on rk.kd_jenis_prw=" + tabel + ".kd_jenis_prw " : " ";
    }

    /** Syarat filter kategori untuk kolom kode tarif (diawali " and "), "" bila Semua/kosong. Tanpa join. */
    public static String filter(String kolomKode, String kategori) {
        if (kategori == null || kategori.equals("") || kategori.equals("Semua") || !aktif()) return "";
        return kategori.equals(RADIOLOGI)
            ? " and " + kolomKode + " not in (select kd_jenis_prw from jns_perawatan_radiologi_kategori)"
            : " and " + kolomKode + " in (select kd_jenis_prw from jns_perawatan_radiologi_kategori where kategori='" + kategori.replace("'", "") + "')";
    }

    public static String ambil(String kd) {
        if (kd == null || kd.trim().equals("") || !aktif()) return RADIOLOGI;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement("select kategori from jns_perawatan_radiologi_kategori where kd_jenis_prw=?")) {
            ps.setString(1, kd.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1);
            }
        } catch (Exception e) {
            System.out.println("Notif Kategori Radiologi : " + e.getMessage());
        }
        return RADIOLOGI;
    }

    /** Syarat filter permintaan radiologi menurut kategori item yang diminta (diawali " and "), "" bila Semua. Tanpa join. */
    public static String filterPermintaan(String kolomNoorder, String kategori) {
        if (kategori == null || kategori.equals("") || kategori.equals("Semua") || !aktif()) return "";
        String usg = " in (select i.noorder from permintaan_pemeriksaan_radiologi i inner join jns_perawatan_radiologi_kategori k on k.kd_jenis_prw=i.kd_jenis_prw where k.kategori='" + USG + "')";
        return kategori.equals(RADIOLOGI) ? " and " + kolomNoorder + " not" + usg : " and " + kolomNoorder + usg;
    }

    /** Simpan / ganti kategori; Radiologi = baris dihapus. */
    public static boolean simpan(String kd, String kategori) {
        if (kd == null || kd.trim().equals("") || !aktif()) return false;
        String k = kategori == null ? "" : kategori.trim();
        try {
            if (k.equals("") || k.equals(RADIOLOGI)) {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement("delete from jns_perawatan_radiologi_kategori where kd_jenis_prw=?")) {
                    ps.setString(1, kd.trim());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                        "insert into jns_perawatan_radiologi_kategori (kd_jenis_prw,kategori) values (?,?) on duplicate key update kategori=values(kategori)")) {
                    ps.setString(1, kd.trim());
                    ps.setString(2, k);
                    ps.executeUpdate();
                }
            }
            return true;
        } catch (Exception e) {
            System.out.println("Notif Kategori Radiologi : gagal simpan - " + e.getMessage());
            return false;
        }
    }
}
