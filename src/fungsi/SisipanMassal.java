package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;

/**
 * RSPK: kumpulkan baris lalu simpan dengan satu INSERT banyak baris (per {@link #PER_PERINTAH} baris).
 * Dipakai cetak nota billing: dulu tiap baris = satu INSERT (satu round-trip ke server, ±200 ms dari jaringan
 * lambat), nota ranap ratusan baris bisa menunggu ±1 menit. Bila INSERT gabungan gagal (mis. satu baris berisi
 * tanda kutip pada nilai mentah) baris-baris itu disimpan satu per satu seperti cara lama.
 * Nilai mentah ({@link #tambahMentah}) ditulis apa adanya ke VALUES(...) seperti Sequel.menyimpan.
 */
public final class SisipanMassal {
    private static final int PER_PERINTAH = 200;

    private final Connection koneksi;
    private final String tabel;
    /** tiap baris: {pola VALUES, nilai parameter} ; nilai null = pola mentah tanpa parameter */
    private final List<Object[]> baris = new ArrayList<>();

    public SisipanMassal(Connection koneksi, String tabel) {
        this.koneksi = koneksi;
        this.tabel = tabel;
    }

    /** Baris dengan parameter, pola mis. "?,?,?,'',''" (isi di dalam kurung VALUES). */
    public void tambah(String pola, String... nilai) {
        baris.add(new Object[]{pola, nilai == null ? new String[0] : nilai.clone()});
    }

    /** Baris dengan nilai SQL mentah (isi di dalam kurung VALUES), sama seperti Sequel.menyimpan(tabel,nilai,..). */
    public void tambahMentah(String nilai) {
        baris.add(new Object[]{nilai, null});
    }

    public int jumlah() {
        return baris.size();
    }

    /** Simpan semua baris yang terkumpul lalu kosongkan antrean. */
    public void simpan() {
        for (int awal = 0; awal < baris.size(); awal += PER_PERINTAH) {
            List<Object[]> bagian = baris.subList(awal, Math.min(baris.size(), awal + PER_PERINTAH));
            if (!simpanSekaligus(bagian)) {
                for (Object[] b : bagian) {
                    simpanSekaligus(java.util.Collections.singletonList(b));
                }
            }
        }
        baris.clear();
    }

    private boolean simpanSekaligus(List<Object[]> bagian) {
        if (bagian.isEmpty()) {
            return true;
        }
        StringBuilder sql = new StringBuilder("insert into ").append(tabel).append(" values ");
        for (int i = 0; i < bagian.size(); i++) {
            sql.append(i == 0 ? "(" : ",(").append((String) bagian.get(i)[0]).append(')');
        }
        try (PreparedStatement ps = koneksi.prepareStatement(sql.toString())) {
            int n = 1;
            for (Object[] b : bagian) {
                if (b[1] != null) {
                    for (String v : (String[]) b[1]) {
                        ps.setString(n++, v);
                    }
                }
            }
            ps.executeUpdate();
            return true;
        } catch (Exception e) {
            System.out.println("Notifikasi SisipanMassal " + tabel + " : " + e);
            return false;
        }
    }
}
