package khanzahmsservicesatusehat;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * RSPK: semua keluaran System.out / System.err service diteruskan ke
 *  - konsol (seperti biasa),
 *  - file log harian logs/satusehat-yyyy-MM-dd.log (disimpan 30 hari),
 *  - area teks di jendela service (dibatasi ~300 ribu karakter terakhir agar memori tidak membengkak).
 */
public final class LogHarian extends OutputStream {
    private static final int BATAS_TEKS = 300000;
    private static final int SIMPAN_HARI = 30;

    private static volatile JTextArea area;
    private static boolean terpasang = false;
    private final OutputStream konsol;
    private final ByteArrayOutputStream baris = new ByteArrayOutputStream();
    private final SimpleDateFormat formatTanggal = new SimpleDateFormat("yyyy-MM-dd");
    private final SimpleDateFormat formatJam = new SimpleDateFormat("HH:mm:ss");
    private final File folder = new File("logs");
    private String tanggalFile = "";
    private OutputStream file;
    private boolean awalBaris = true;

    private LogHarian(OutputStream konsol) {
        this.konsol = konsol;
    }

    /** Pasang ke System.out dan System.err (cukup sekali, sebelum koneksi database dibuka). */
    public static synchronized void pasang() {
        if (terpasang) {
            return;
        }
        terpasang = true;
        PrintStream ps = new PrintStream(new LogHarian(System.out), true);
        System.setOut(ps);
        System.setErr(ps);
    }

    /** Area teks jendela service yang ikut menampilkan log. */
    public static void tampilkanDi(JTextArea teks) {
        area = teks;
    }

    @Override
    public synchronized void write(int b) throws IOException {
        if (awalBaris) {
            awalBaris = false;
            byte[] cap = ("[" + formatJam.format(new Date()) + "] ").getBytes();
            tulisFile(cap, 0, cap.length);
        }
        konsol.write(b);
        tulisFile(new byte[]{(byte) b}, 0, 1);
        baris.write(b);
        if (b == '\n') {
            awalBaris = true;
            if (file != null) {
                file.flush();
            }
            kirimKeLayar();
        }
    }

    @Override
    public synchronized void write(byte[] b, int off, int len) throws IOException {
        for (int i = off; i < off + len; i++) {
            write(b[i]);
        }
    }

    @Override
    public synchronized void flush() throws IOException {
        konsol.flush();
        if (file != null) {
            file.flush();
        }
        if (baris.size() > 0) {
            kirimKeLayar();
        }
    }

    private void kirimKeLayar() {
        final String teks = new String(baris.toByteArray(), Charset.defaultCharset());
        baris.reset();
        final JTextArea area = LogHarian.area;
        if (area == null) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            area.append(teks);
            int lebih = area.getDocument().getLength() - BATAS_TEKS;
            if (lebih > 0) {
                area.replaceRange("", 0, lebih);
            }
            area.setCaretPosition(area.getDocument().getLength());
        });
    }

    private void tulisFile(byte[] b, int off, int len) {
        try {
            String hariIni = formatTanggal.format(new Date());
            if (!hariIni.equals(tanggalFile)) {
                if (file != null) {
                    file.close();
                }
                folder.mkdirs();
                file = new java.io.BufferedOutputStream(new FileOutputStream(new File(folder, "satusehat-" + hariIni + ".log"), true), 16384);
                tanggalFile = hariIni;
                hapusLogLama();
            }
            file.write(b, off, len);
        } catch (IOException e) {
            file = null;
            tanggalFile = "";
        }
    }

    private void hapusLogLama() {
        File[] daftar = folder.listFiles((d, n) -> n.startsWith("satusehat-") && n.endsWith(".log"));
        if (daftar == null) {
            return;
        }
        long batas = System.currentTimeMillis() - SIMPAN_HARI * 24L * 60 * 60 * 1000;
        for (File f : daftar) {
            if (f.lastModified() < batas) {
                f.delete();
            }
        }
    }
}
