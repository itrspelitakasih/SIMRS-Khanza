package bridging;

import java.awt.Color;
import java.awt.Font;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JList;
import javax.swing.JScrollPane;
import javax.swing.JWindow;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/**
 * RSPK: saran alergi saat mengetik di kolom Alergi (Pemeriksaan Rawat Jalan / Rawat Inap).
 * Daftar diambil dari kamus alergi SATUSEHAT bersama (SatuSehatKamusAlergi). Yang dicari adalah
 * bagian terakhir isian (setelah koma, titik koma, "/", "&", "+" atau kata "dan"), minimal 2 huruf;
 * kata kunci yang diawali teks ketikan tampil lebih dulu. Panah atas/bawah memilih, Enter atau klik
 * memasukkan kata kunci, Esc menutup. Saat daftar tertutup, tombol berperilaku seperti biasa
 * (Enter pindah kolom, F2 membuka pemilih alergi).
 */
public final class SatuSehatSaranAlergi {
    private static final int MAKS_SARAN = 12;
    private static final String PEMISAH = "(?i)[,;/&+\n]|\\s+dan\\s+";

    private final JTextComponent field;
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final List<SatuSehatKamusAlergi.Entri> saran = new ArrayList<>();
    private final JList<String> daftar = new JList<>(model);
    private JWindow jendela;
    private boolean mengisi = false;

    private SatuSehatSaranAlergi(JTextComponent field) {
        this.field = field;
    }

    /** Pasang saran ketik pada kolom alergi. Panggil setelah setDocument(...) kolom tersebut. */
    public static void pasang(JTextComponent field) {
        SatuSehatSaranAlergi s = new SatuSehatSaranAlergi(field);
        s.siapkan();
        // muat kamus di latar agar ketikan pertama tidak menunggu database
        Thread t = new Thread(SatuSehatKamusAlergi::semua, "Muat kamus alergi");
        t.setDaemon(true);
        t.start();
    }

    private void siapkan() {
        daftar.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        daftar.setFont(new Font("Tahoma", Font.PLAIN, 11));
        daftar.setFocusable(false);
        daftar.setSelectionBackground(new Color(50, 130, 200));
        daftar.setSelectionForeground(Color.WHITE);
        daftar.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int i = daftar.locationToIndex(e.getPoint());
                if (i >= 0) {
                    pilih(i);
                }
            }
        });

        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { perbarui(); }
            @Override public void removeUpdate(DocumentEvent e) { perbarui(); }
            @Override public void changedUpdate(DocumentEvent e) { }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                tutup();
            }
        });

        // Tombol navigasi daftar harus didahulukan dari KeyListener bawaan form (Enter = pindah kolom),
        // jadi listener lama dibungkus: diteruskan hanya bila daftar saran tidak sedang dipakai.
        final KeyListener[] lama = field.getKeyListeners();
        for (KeyListener k : lama) {
            field.removeKeyListener(k);
        }
        field.addKeyListener(new KeyListener() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (terbuka()) {
                    switch (e.getKeyCode()) {
                        case KeyEvent.VK_DOWN: geser(1); e.consume(); return;
                        case KeyEvent.VK_UP: geser(-1); e.consume(); return;
                        case KeyEvent.VK_ENTER:
                            if (daftar.getSelectedIndex() >= 0) {
                                pilih(daftar.getSelectedIndex());
                                e.consume();
                                return;
                            }
                            tutup();
                            break;
                        case KeyEvent.VK_ESCAPE: tutup(); e.consume(); return;
                        default:
                    }
                }
                for (KeyListener k : lama) {
                    k.keyPressed(e);
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
                for (KeyListener k : lama) {
                    k.keyReleased(e);
                }
            }

            @Override
            public void keyTyped(KeyEvent e) {
                for (KeyListener k : lama) {
                    k.keyTyped(e);
                }
            }
        });
    }

    private boolean terbuka() {
        return jendela != null && jendela.isVisible();
    }

    /** Bagian isian yang sedang diketik (setelah pemisah terakhir). */
    private int awalBagian(String teks) {
        int awal = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(PEMISAH).matcher(teks);
        while (m.find()) {
            awal = m.end();
        }
        return awal;
    }

    private void perbarui() {
        if (mengisi) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            if (!field.isShowing() || !field.hasFocus()) {
                tutup();
                return;
            }
            String teks = field.getText();
            String dicari = teks.substring(awalBagian(teks)).trim().toLowerCase(Locale.ROOT);
            if (dicari.length() < 2) {
                tutup();
                return;
            }
            List<SatuSehatKamusAlergi.Entri> awalan = new ArrayList<>(), memuat = new ArrayList<>();
            for (SatuSehatKamusAlergi.Entri e : SatuSehatKamusAlergi.semua()) {
                String kw = e.keyword.toLowerCase(Locale.ROOT);
                if (kw.isEmpty() || kw.equals(dicari)) {
                    if (kw.equals(dicari)) {
                        awalan.add(0, e);
                    }
                    continue;
                }
                if (kw.startsWith(dicari)) {
                    awalan.add(e);
                } else if (kw.contains(dicari) || e.codingDisplay.toLowerCase(Locale.ROOT).contains(dicari)) {
                    memuat.add(e);
                }
            }
            saran.clear();
            model.clear();
            awalan.addAll(memuat);
            for (SatuSehatKamusAlergi.Entri e : awalan) {
                if (saran.size() >= MAKS_SARAN) {
                    break;
                }
                saran.add(e);
                model.addElement(e.keyword + "   (" + e.codingDisplay + ")");
            }
            if (saran.isEmpty()) {
                tutup();
                return;
            }
            tampil();
        });
    }

    private void tampil() {
        Window pemilik = SwingUtilities.getWindowAncestor(field);
        if (jendela == null || jendela.getOwner() != pemilik) {
            if (jendela != null) {
                jendela.dispose();
            }
            jendela = new JWindow(pemilik);
            jendela.setFocusableWindowState(false);
            JScrollPane sp = new JScrollPane(daftar);
            sp.setBorder(BorderFactory.createLineBorder(new Color(50, 130, 200)));
            jendela.getContentPane().add(sp);
        }
        daftar.setVisibleRowCount(Math.min(model.size(), 8));
        daftar.setSelectedIndex(0);
        daftar.ensureIndexIsVisible(0);
        jendela.pack();
        Point p = field.getLocationOnScreen();
        jendela.setSize(Math.max(field.getWidth(), Math.min(jendela.getWidth() + 20, 420)), jendela.getHeight());
        jendela.setLocation(p.x, p.y + field.getHeight());
        jendela.setVisible(true);
    }

    private void tutup() {
        if (jendela != null && jendela.isVisible()) {
            jendela.setVisible(false);
        }
    }

    private void geser(int arah) {
        int n = model.size();
        if (n == 0) {
            return;
        }
        int i = Math.floorMod(daftar.getSelectedIndex() + arah, n);
        daftar.setSelectedIndex(i);
        daftar.ensureIndexIsVisible(i);
    }

    private void pilih(int i) {
        if (i < 0 || i >= saran.size()) {
            return;
        }
        String teks = field.getText();
        String depan = teks.substring(0, awalBagian(teks));
        if (!depan.isEmpty() && !depan.endsWith(" ")) {
            depan = depan + " ";
        }
        mengisi = true;
        try {
            field.setText(depan + saran.get(i).keyword);
        } finally {
            mengisi = false;
        }
        field.setCaretPosition(field.getText().length());
        tutup();
        field.requestFocus();
    }
}
