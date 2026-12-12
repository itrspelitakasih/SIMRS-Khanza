package fungsi;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * RSPK: penyegaran cache klien lewat paket update.
 * Paket update menyertakan ./segarkan-cache.txt (dibuat buat-update.ps1 dari catatan per versi):
 *   baris "versi=YYYYMM.NN", lalu satu nama cache per baris (tanpa .iyem, "*" = semua cache).
 * Saat aplikasi dibuka, bila versi di file berbeda dengan yang terakhir dijalankan di komputer ini,
 * file ./cache/<nama>.iyem yang terdaftar dihapus sehingga dibuat ulang dari database server
 * saat form terkait dibuka. Cache dari laptop pengembang tidak pernah dikirim ke klien.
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
            if (versi.equals(terakhir)) return;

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
}
