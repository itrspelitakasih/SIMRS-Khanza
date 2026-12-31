/*
  Dilarang keras memperjualbelikan/mengambil keuntungan dari Software 
  ini dalam bentuk apapun tanpa seijin pembuat software
  (Khanza.Soft Media). Bagi yang sengaja membajak softaware ini ta
  npa ijin, kami sumpahi sial 1000 turunan, miskin sampai 500 turu
  nan. Selalu mendapat kecelakaan sampai 400 turunan. Anak pertama
  nya cacat tidak punya kaki sampai 300 turunan. Susah cari jodoh
  sampai umur 50 tahun sampai 200 turunan. Ya Alloh maafkan kami 
  karena telah berdoa buruk, semua ini kami lakukan karena kami ti
  dak pernah rela karya kami dibajak tanpa ijin.
 */
package simrskhanza;

import usu.widget.util.WidgetUtilities;
import komunikasi.GoWAService;

/**
 *
 * @author khanzasoft
 */
public class SIMRSKhanza {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        widget.FontUI.pasangDefault(); // RSPK: font UI Tahoma terpusat (lihat widget.FontUI)
        GoWAService.startQueueWorker();
        WidgetUtilities.invokeLater(() -> {
           frmUtama utama=frmUtama.getInstance();
           utama.isWall();
           utama.setVisible(true);
           // RSPK: pemantau freeze mulai setelah jendela utama tampil; pembuatan ±1.300 tombol menu
           // di initKhanza (±2 detik, sekali saat buka aplikasi) tidak dicatat sebagai freeze
           fungsi.PemantauFreeze.mulai();
           fungsi.PemuatForm.mulai(); // RSPK: kelas form Registrasi, IGD, Rawat Inap, Rawat Jalan dimuat di latar belakang
        });
    }
    
}
