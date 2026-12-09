package fungsi;

import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

/**
 * RSPK: combo pilihan yang bisa diketik. Saat diketik, daftar hanya menampilkan pilihan yang mengandung teks itu
 * (tanpa beda huruf besar/kecil). Enter = pilih yang disorot / yang pertama cocok, klik = pilih, Esc / pindah fokus
 * tanpa pilihan yang sah = kembali ke pilihan sebelumnya. Callback hanya dipanggil bila pilihan berubah oleh pengguna.
 */
public final class ComboKetik {
    private final JComboBox cb;
    private final JTextField teks;
    private final List<String> semua;
    private final Consumer<String> dipilih;
    private String terpilih;
    private boolean diam = false;

    private ComboKetik(JComboBox cb, List<String> semua, Consumer<String> dipilih) {
        this.cb = cb;
        this.semua = new ArrayList<>(semua);
        this.dipilih = dipilih;
        this.terpilih = semua.isEmpty() ? "" : semua.get(0);
        cb.setEditable(true);
        teks = (JTextField) cb.getEditor().getEditorComponent();
        teks.setFont(cb.getFont());
        aturModel(this.semua);
        cb.setSelectedItem(terpilih);
        cb.putClientProperty(ComboKetik.class, this);

        teks.addKeyListener(new KeyAdapter() {
            @Override public void keyReleased(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_UP: case KeyEvent.VK_DOWN: case KeyEvent.VK_LEFT: case KeyEvent.VK_RIGHT:
                    case KeyEvent.VK_HOME: case KeyEvent.VK_END: case KeyEvent.VK_SHIFT: case KeyEvent.VK_CONTROL:
                    case KeyEvent.VK_ALT: case KeyEvent.VK_TAB:
                        return;
                    case KeyEvent.VK_ENTER:
                        Object s = cb.getSelectedItem();
                        pilih(s != null && semua.contains(s.toString()) ? s.toString() : teks.getText(), true);
                        return;
                    case KeyEvent.VK_ESCAPE:
                        pilih(terpilih, false);
                        return;
                    default:
                        saring();
                }
            }
        });
        cb.addPopupMenuListener(new PopupMenuListener() {
            @Override public void popupMenuWillBecomeVisible(PopupMenuEvent e) { }
            @Override public void popupMenuWillBecomeInvisible(PopupMenuEvent e) {
                if (diam) return;
                // ditunda: klik pada daftar mengubah pilihan dulu baru menutup daftar
                SwingUtilities.invokeLater(() -> {
                    if (diam) return;
                    Object s = cb.getSelectedItem();
                    pilih(s == null ? teks.getText() : s.toString(), false);
                });
            }
            @Override public void popupMenuCanceled(PopupMenuEvent e) { }
        });
        teks.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { teks.selectAll(); }
            @Override public void focusLost(FocusEvent e) {
                if (!diam && !cb.isPopupVisible()) pilih(teks.getText(), false);
            }
        });
    }

    /** Pasang pada combo: semua = daftar pilihan (yang pertama = bawaan, mis. "Semua"). */
    public static void pasang(JComboBox cb, List<String> semua, Consumer<String> dipilih) {
        new ComboKetik(cb, semua, dipilih);
    }

    /** Pilihan saat ini (bukan teks yang sedang diketik). */
    public static String nilai(JComboBox cb) {
        Object o = cb.getClientProperty(ComboKetik.class);
        if (o instanceof ComboKetik) return ((ComboKetik) o).terpilih;
        return cb.getSelectedItem() == null ? "" : cb.getSelectedItem().toString();
    }

    /** Atur pilihan dari kode tanpa memanggil callback (mis. tombol Semua). */
    public static void atur(JComboBox cb, String nilai) {
        Object o = cb.getClientProperty(ComboKetik.class);
        if (o instanceof ComboKetik) {
            ComboKetik k = (ComboKetik) o;
            String n = k.cocok(nilai, false);
            k.terpilih = n == null ? (k.semua.isEmpty() ? "" : k.semua.get(0)) : n;
            k.tampilkan();
        } else {
            cb.setSelectedItem(nilai);
        }
    }

    private void saring() {
        String t = teks.getText();
        String kecil = t.trim().toLowerCase(Locale.ROOT);
        List<String> cocok = new ArrayList<>();
        for (String s : semua) if (kecil.isEmpty() || s.toLowerCase(Locale.ROOT).contains(kecil)) cocok.add(s);
        int caret = teks.getCaretPosition();
        diam = true;
        try {
            cb.hidePopup();
            aturModel(cocok);
            cb.setSelectedItem(null);
            teks.setText(t);
            teks.setCaretPosition(Math.min(caret, t.length()));
            if (!cocok.isEmpty() && cb.isShowing()) cb.showPopup();
        } finally {
            diam = false;
        }
    }

    /** Pilihan yang sama persis (tanpa beda huruf), atau bila ambilPertama yang pertama mengandung teks. */
    private String cocok(String v, boolean ambilPertama) {
        if (v == null) return null;
        String t = v.trim();
        for (String s : semua) if (s.equalsIgnoreCase(t)) return s;
        if (ambilPertama && !t.isEmpty()) {
            String kecil = t.toLowerCase(Locale.ROOT);
            for (String s : semua) if (s.toLowerCase(Locale.ROOT).contains(kecil)) return s;
        }
        return null;
    }

    private void pilih(String v, boolean ambilPertama) {
        String n = cocok(v, ambilPertama);
        String lama = terpilih;
        if (n != null) terpilih = n;
        tampilkan();
        if (!terpilih.equals(lama) && dipilih != null) dipilih.accept(terpilih);
    }

    /** Kembalikan daftar lengkap dan tampilkan pilihan saat ini. */
    private void tampilkan() {
        diam = true;
        try {
            cb.hidePopup();
            aturModel(semua);
            cb.setSelectedItem(terpilih);
            teks.setText(terpilih);
        } finally {
            diam = false;
        }
    }

    @SuppressWarnings("unchecked")
    private void aturModel(List<String> isi) {
        cb.setModel(new DefaultComboBoxModel(isi.toArray(new String[0])));
    }
}
