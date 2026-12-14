package khanzahmsservicesatusehat;

/**
 *
 * @author windiartonugroho
 */
public class KhanzaHMSServiceSatuSehat {

    /**
     * @param args the command line arguments
     */
    public static void main(String[] args) {
        // RSPK: log ke konsol + logs/satusehat-yyyy-MM-dd.log sebelum koneksi database dibuka
        LogHarian.pasang();
        java.awt.EventQueue.invokeLater(() -> new frmUtama().setVisible(true));
    }

}
