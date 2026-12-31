package fungsi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;

/**
 * RSPK: penyegaran cache klien lewat paket update.
 * Paket update menyertakan ./segarkan-cache.txt (dibuat buat-update.ps1 dari catatan per versi):
 *   baris "versi=YYYYMM.NN", lalu satu nama cache per baris (tanpa .iyem, "*" = semua cache).
 * Versi dari buat-update.ps1 berbentuk YYYYMM.NN-SIDIK (sidik = isi daftar).
 * Saat aplikasi dibuka, bila sidik daftar berbeda dengan yang terakhir dijalankan di komputer ini,
 * file ./cache/<nama>.iyem yang terdaftar dihapus sehingga dibuat ulang dari database server
 * saat form terkait dibuka. Cache dari laptop pengembang tidak pernah dikirim ke klien.
 * Cache dokter, petugas dan pegawai dibuat ulang setiap aplikasi dibuka (perbaruiMaster).
 */
public final class SegarkanCache {
    private static final File DAFTAR = new File("./segarkan-cache.txt");
    private static final File CATATAN = new File("./cache/segarkan-cache.versi");

    private SegarkanCache() {}

    public static void jalankan() {
        try {
            if (!DAFTAR.isFile()) return;
            List<String> baris = Files.readAllLines(DAFTAR.toPath(), StandardCharsets.ISO_8859_1);
            String versi = "";
            for (String b : baris) {
                if (b.trim().toLowerCase().startsWith("versi=")) {
                    versi = b.trim().substring(6).trim();
                    break;
                }
            }
            if (versi.equals("")) return;
            String terakhir = CATATAN.isFile() ? new String(Files.readAllBytes(CATATAN.toPath()), StandardCharsets.ISO_8859_1).trim() : "";
            if (sidik(versi).equals(sidik(terakhir))) return; // nomor versi baru dengan daftar yang sama: tidak dihapus lagi

            File folder = new File("./cache");
            int dihapus = 0;
            for (String b : baris) {
                String nama = b.trim();
                if (nama.equals("") || nama.startsWith("#") || nama.toLowerCase().startsWith("versi=")) continue;
                if (nama.equals("*")) {
                    File[] semua = folder.listFiles((d, n) -> n.toLowerCase().endsWith(".iyem"));
                    if (semua != null) for (File f : semua) if (f.delete()) dihapus++;
                } else if (nama.matches("[A-Za-z0-9_\\-]+")) {
                    File f = new File(folder, nama + ".iyem");
                    if (f.isFile() && f.delete()) dihapus++;
                }
            }
            if (!folder.isDirectory()) folder.mkdirs();
            Files.write(CATATAN.toPath(), versi.getBytes(StandardCharsets.ISO_8859_1));
            System.out.println("Notif Segarkan Cache : versi " + versi + ", " + dihapus + " file cache dihapus (dibuat ulang dari server)");
        } catch (Exception e) {
            System.out.println("Notif Segarkan Cache : " + e.getMessage());
        }
    }

    /** Bagian setelah "-"; tanpa "-" dipakai utuh. */
    private static String sidik(String versi) {
        return versi.substring(versi.indexOf('-') + 1);
    }

    /**
     * Buat ulang cache dokter, petugas dan pegawai di latar belakang, supaya data baru muncul di jendela pencarian
     * dan nama tidak dicari ke database satu per satu. Nama kolom = kunci JSON, harus sama dengan tampil() di
     * kepegawaian.DlgCariDokter, DlgCariPetugas dan DlgCariPegawai.
     */
    public static void perbaruiMaster() {
        Thread t = new Thread(() -> {
            tulis("dokter", "select dokter.kd_dokter as KodeDokter,dokter.nm_dokter as NamaDokter,dokter.jk as JK,dokter.tmp_lahir as TmpLahir,"
                    + "dokter.tgl_lahir as TglLahir,dokter.gol_drh as GD,dokter.agama as Agama,dokter.almt_tgl as AlamatTinggal,dokter.no_telp as NoTelp,"
                    + "dokter.stts_nikah as SttsNikah,spesialis.nm_sps as Spesialis,dokter.alumni as Alumni,dokter.no_ijn_praktek as NoIjinPraktek "
                    + "from dokter inner join spesialis on dokter.kd_sps=spesialis.kd_sps where dokter.status='1' order by dokter.nm_dokter");
            tulis("petugas", "select petugas.nip as NIP,petugas.nama as NamaPetugas,petugas.jk as JK,petugas.tmp_lahir as TmpLahir,petugas.tgl_lahir as TglLahir,"
                    + "petugas.gol_darah as GD,petugas.agama as Agama,petugas.stts_nikah as SttsNikah,petugas.alamat as Alamat,jabatan.nm_jbtn as Jabatan,petugas.no_telp as NoTelp "
                    + "from petugas inner join jabatan on jabatan.kd_jbtn=petugas.kd_jbtn where petugas.status='1' order by petugas.nama");
            tulis("pegawai", "select pegawai.nik as NIP,pegawai.nama as Nama,pegawai.jk as JK,pegawai.jbtn as Jabatan,pegawai.jnj_jabatan as KodeJenjang,"
                    + "pegawai.departemen as Departemen,pegawai.bidang as Bidang,pegawai.stts_wp as Status,pegawai.stts_kerja as StatusKaryawan,pegawai.npwp as NPWP,"
                    + "pegawai.pendidikan as Pendidikan,pegawai.tmp_lahir as TmpLahir,pegawai.tgl_lahir as TglLahir,pegawai.alamat as Alamat,pegawai.kota as Kota,"
                    + "pegawai.mulai_kerja as MulaiKerja,pegawai.ms_kerja as KodeMsKerja,pegawai.indexins as KodeIndex,pegawai.bpd as BPD,pegawai.rekening as Rekening,"
                    + "pegawai.stts_aktif as SttsAktif,pegawai.wajibmasuk as WajibMasuk,pegawai.mulai_kontrak as MulaiKontrak,pegawai.no_ktp as NoKTP "
                    + "from pegawai where pegawai.stts_aktif<>'KELUAR' order by pegawai.nama");
        }, "perbarui-cache-master");
        t.setDaemon(true);
        t.start();
    }

    /** Ditulis ke file sementara dulu; bila query gagal atau kosong, cache lama tetap utuh. */
    private static void tulis(String nama, String sql) {
        Path sementara = null;
        try {
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode isi = mapper.createObjectNode();
            ArrayNode daftar = isi.putArray(nama);
            try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
                int kolom = rs.getMetaData().getColumnCount();
                while (rs.next()) {
                    ObjectNode baris = daftar.addObject();
                    for (int i = 1; i <= kolom; i++) {
                        String nilai = rs.getString(i);
                        baris.put(rs.getMetaData().getColumnLabel(i), nilai == null ? "" : nilai);
                    }
                }
            }
            if (daftar.size() == 0) return;
            Path folder = new File("./cache").toPath();
            Files.createDirectories(folder);
            sementara = folder.resolve(nama + "-" + System.nanoTime() + ".tmp"); // bukan createTempFile: di Linux hanya bisa dibaca pemiliknya
            Files.write(sementara, sekuel.amanCache(mapper.writeValueAsString(isi)).getBytes(StandardCharsets.ISO_8859_1));
            Files.move(sementara, folder.resolve(nama + ".iyem"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.out.println("Notif Perbarui Cache " + nama + " : " + e);
            if (sementara != null) try { Files.deleteIfExists(sementara); } catch (Exception ex) {}
        }
    }
}
