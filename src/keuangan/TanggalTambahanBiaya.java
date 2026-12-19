package keuangan;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RSPK 20261219: tanggal Biaya Tambahan.
 * Tabel bawaan tambahan_biaya (no_rawat, nama_biaya, besar_biaya) tidak punya tanggal dan disimpan Khanza dengan
 * "insert into tambahan_biaya values(...)" tanpa nama kolom di banyak tempat, jadi tabel itu TIDAK diubah.
 * Tanggal disimpan di tabel pendamping tambahan_biaya_tgl (FK ke tambahan_biaya, ikut terhapus/berganti nama).
 * Baris tanpa tanggal (data lama, tambahan dari kolom kasir, paket tindakan) memakai tebakan tanggal operasi
 * (NotaPAMAExcel.tanggalOperasi) di nota & ekspor.
 */
final class TanggalTambahanBiaya {
    static final String TABEL = "tambahan_biaya_tgl";
    static final String DDL =
        "create table if not exists tambahan_biaya_tgl ("+
        "no_rawat varchar(17) not null,"+
        "nama_biaya varchar(60) not null,"+
        "tanggal date not null,"+
        "primary key (no_rawat,nama_biaya),"+
        "constraint tambahan_biaya_tgl_ibfk_1 foreign key (no_rawat,nama_biaya) references tambahan_biaya (no_rawat,nama_biaya) "+
        "on delete cascade on update cascade"+
        ") engine=InnoDB default charset=latin1 collate=latin1_swedish_ci";

    private static volatile boolean siap = false;

    private TanggalTambahanBiaya() {}

    /** Buat tabel bila belum ada (sekali per jalan aplikasi). Dipanggil sebelum menyimpan. */
    static void pastikanTabel(Connection c) {
        if (siap) return;
        try (PreparedStatement ps = c.prepareStatement(DDL)) {
            ps.executeUpdate();
            siap = true;
        } catch (Exception e) {
            System.out.println("Notif Tanggal Tambahan Biaya : " + e.getMessage());
        }
    }

    /** Ada tabelnya? (untuk baca saja; tidak membuat tabel) */
    static boolean adaTabel(Connection c) {
        if (siap) return true;
        try (PreparedStatement ps = c.prepareStatement("show tables like '" + TABEL + "'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                siap = true;
                return true;
            }
        } catch (Exception e) {
            System.out.println("Notif Tanggal Tambahan Biaya : " + e.getMessage());
        }
        return false;
    }

    /** nama_biaya -> tanggal (yyyy-MM-dd) untuk no. rawat ini. Kosong bila tabel belum ada. */
    static Map<String, String> baca(Connection c, String... noRawat) {
        Map<String, String> hasil = new HashMap<>();
        if (noRawat.length == 0 || !adaTabel(c)) return hasil;
        StringBuilder q = new StringBuilder();
        for (int i = 0; i < noRawat.length; i++) q.append(i == 0 ? "?" : ",?");
        try (PreparedStatement ps = c.prepareStatement(
                "select nama_biaya,date_format(tanggal,'%Y-%m-%d') from " + TABEL + " where no_rawat in (" + q + ")")) {
            for (int i = 0; i < noRawat.length; i++) ps.setString(i + 1, noRawat[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) hasil.put(kunci(rs.getString(1)), rs.getString(2));
            }
        } catch (Exception e) {
            System.out.println("Notif Tanggal Tambahan Biaya : " + e.getMessage());
        }
        return hasil;
    }

    /** kunci pencarian nama (MySQL membandingkan tanpa beda huruf besar/kecil & spasi di belakang) */
    static String kunci(String nama) {
        return nama == null ? "" : nama.replaceAll("\\s+$", "").toLowerCase();
    }

    /** Simpan/ganti tanggal satu Biaya Tambahan (baris tambahan_biaya harus sudah ada). tanggal kosong = hapus. */
    static void simpan(Connection c, String noRawat, String nama, String tanggal) {
        pastikanTabel(c);
        try {
            if (tanggal == null || tanggal.trim().equals("")) {
                try (PreparedStatement ps = c.prepareStatement("delete from " + TABEL + " where no_rawat=? and nama_biaya=?")) {
                    ps.setString(1, noRawat);
                    ps.setString(2, nama);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement(
                        "insert into " + TABEL + " (no_rawat,nama_biaya,tanggal) values (?,?,?) on duplicate key update tanggal=values(tanggal)")) {
                    ps.setString(1, noRawat);
                    ps.setString(2, nama);
                    ps.setString(3, tanggal.trim());
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Tanggal Tambahan Biaya : " + e.getMessage());
        }
    }

    /** "2026-12-16 ..." / "16-12-2026" -> "2026-12-16"; null bila bukan tanggal yang sah. */
    static String normalisasi(Object nilai) {
        String s = nilai == null ? "" : nilai.toString().trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{4})-(\\d{1,2})-(\\d{1,2})").matcher(s);
        String hasil = null;
        if (m.find()) {
            hasil = String.format("%s-%02d-%02d", m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        } else {
            m = java.util.regex.Pattern.compile("^(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4})").matcher(s);
            if (m.find()) hasil = String.format("%s-%02d-%02d", m.group(3), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
        }
        if (hasil == null) return null;
        try {
            java.time.LocalDate.parse(hasil);
            return hasil;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Tanggal-tanggal tindakan pasien ini, untuk pilihan kolom Tanggal: "yyyy-MM-dd (Operasi, Tindakan, ...)",
     * terbaru di atas.
     */
    static List<String> tanggalTindakan(Connection c, String noRawat) {
        String[][] sumber = {
            {"Operasi", "select date(tgl_operasi) from operasi where no_rawat=?"},
            {"Operasi", "select date(tanggal) from beri_obat_operasi where no_rawat=?"},
            {"Obat OK", "select tgl_perawatan from detail_pemberian_obat where no_rawat=? and kd_bangsal='OK01'"},
            {"Tindakan", "select tgl_perawatan from rawat_inap_dr where no_rawat=?"},
            {"Tindakan", "select tgl_perawatan from rawat_inap_drpr where no_rawat=?"},
            {"Tindakan", "select tgl_perawatan from rawat_inap_pr where no_rawat=?"},
            {"Tindakan", "select tgl_perawatan from rawat_jl_dr where no_rawat=?"},
            {"Tindakan", "select tgl_perawatan from rawat_jl_drpr where no_rawat=?"},
            {"Tindakan", "select tgl_perawatan from rawat_jl_pr where no_rawat=?"}
        };
        StringBuilder sql = new StringBuilder("select date_format(tgl,'%Y-%m-%d') as tgl,group_concat(distinct sumber order by sumber separator ', ') from (");
        for (int i = 0; i < sumber.length; i++) {
            if (i > 0) sql.append(" union all ");
            sql.append("select x").append(i).append(".tgl,'").append(sumber[i][0]).append("' as sumber from (")
               .append(sumber[i][1].replaceFirst("select ", "select distinct ").replaceFirst(" from ", " as tgl from ")).append(") x").append(i);
        }
        sql.append(") t where tgl is not null group by tgl order by tgl desc");
        LinkedHashMap<String, String> hasil = new LinkedHashMap<>();
        try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < sumber.length; i++) ps.setString(i + 1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) hasil.put(rs.getString(1), rs.getString(1) + " (" + rs.getString(2) + ")");
            }
        } catch (Exception e) {
            System.out.println("Notif Tanggal Tambahan Biaya : " + e.getMessage());
        }
        return new ArrayList<>(hasil.values());
    }
}
