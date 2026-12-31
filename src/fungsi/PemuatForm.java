package fungsi;

/**
 * RSPK: memuat kelas form toolbar yang paling sering dibuka (Registrasi, IGD/UGD, Rawat Inap, Rawat Jalan)
 * di latar belakang setelah jendela utama tampil, supaya pembukaan pertama tidak menunggu ratusan kelas
 * dibaca dari berkas jar. Hanya memuat kelas: tidak membuat form dan tidak menjalankan query.
 */
public final class PemuatForm {
    private static final String[] FORM = {
        "simrskhanza.DlgPasien", "simrskhanza.DlgReg", "simrskhanza.DlgIGD",
        "simrskhanza.DlgKamarInap", "simrskhanza.DlgKasirRalan"
    };

    private PemuatForm() {}

    public static void mulai() {
        Thread t = new Thread(PemuatForm::muat, "pemuat-form");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static void muat() {
        for (String form : FORM) {
            try {
                Class.forName(form);
                for (int i = 1; ; i++) { // kelas anonim (penangan tombol/menu) bernomor urut
                    Class.forName(form + "$" + i);
                }
            } catch (ClassNotFoundException e) {
                // nomor terakhir sudah lewat
            } catch (Throwable e) {
                System.out.println("Notif Pemuat Form : " + e);
            }
        }
    }
}
