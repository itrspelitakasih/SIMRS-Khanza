package bridging;

import fungsi.WarnaTable;
import fungsi.batasInput;
import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;

/**
 * Popup pilih alergi dari kamus SATUSEHAT, bergaya dialog cari Khanza.
 * Bisa mencentang lebih dari satu alergi; hasilnya digabung dengan koma ke kolom Alergi,
 * dan isian manual di luar kamus tetap dipertahankan.
 */
public final class SatuSehatPilihAlergi extends javax.swing.JDialog {

    private final DefaultTableModel tabMode;
    private final Set<String> terpilih = new LinkedHashSet<>();
    private final List<String> manual = new ArrayList<>();
    private String hasil = null;

    private widget.InternalFrame internalFrame1;
    private widget.ScrollPane Scroll;
    private widget.Table tbAlergi;
    private widget.panelisi panelisi3;
    private widget.Label label9, label10, LCount, LTerpilih;
    private widget.TextBox TCari;
    private widget.Button BtnCari, BtnAll, BtnPilih, BtnKeluar;

    private SatuSehatPilihAlergi(Window owner, String isianSekarang) {
        super(owner, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        initComponents();

        tabMode = new DefaultTableModel(null, new Object[]{"P", "Kata Kunci", "Kategori", "Kode", "Nama di SATUSEHAT"}) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return c == 0;
            }

            @Override
            public Class<?> getColumnClass(int c) {
                return c == 0 ? Boolean.class : String.class;
            }
        };
        tbAlergi.setModel(tabMode);
        tbAlergi.setPreferredScrollableViewportSize(new Dimension(500, 500));
        tbAlergi.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        int[] lebar = {22, 170, 80, 90, 300};
        for (int i = 0; i < lebar.length; i++) {
            TableColumn column = tbAlergi.getColumnModel().getColumn(i);
            column.setPreferredWidth(lebar[i]);
        }
        tbAlergi.setDefaultRenderer(Object.class, new WarnaTable());
        TCari.setDocument(new batasInput((byte) 100).getKata(TCari));

        // Pisahkan isian sekarang: bagian yang persis kata kunci kamus -> tercentang, sisanya isian manual.
        Set<String> semuaKw = new LinkedHashSet<>();
        for (SatuSehatKamusAlergi.Entri e : SatuSehatKamusAlergi.semua()) {
            semuaKw.add(e.keyword.toLowerCase(Locale.ROOT));
        }
        if (!SatuSehatKamusAlergi.isianNegatif(isianSekarang)) {
            for (String bagian : isianSekarang.split("[,;]")) {
                String b = bagian.trim();
                if (b.isEmpty()) {
                    continue;
                }
                if (semuaKw.contains(b.toLowerCase(Locale.ROOT))) {
                    terpilih.add(b.toLowerCase(Locale.ROOT));
                } else {
                    manual.add(b);
                }
            }
        }
        tampil();
    }

    private void initComponents() {
        internalFrame1 = new widget.InternalFrame();
        Scroll = new widget.ScrollPane();
        tbAlergi = new widget.Table();
        panelisi3 = new widget.panelisi();
        label9 = new widget.Label();
        TCari = new widget.TextBox();
        BtnCari = new widget.Button();
        BtnAll = new widget.Button();
        label10 = new widget.Label();
        LCount = new widget.Label();
        LTerpilih = new widget.Label();
        BtnPilih = new widget.Button();
        BtnKeluar = new widget.Button();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)),
                "::[ Kamus Alergi SATUSEHAT ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION,
                new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50)));
        internalFrame1.setName("internalFrame1");
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        Scroll.setName("Scroll");
        Scroll.setOpaque(true);
        tbAlergi.setName("tbAlergi");
        tbAlergi.setToolTipText("Centang kolom P (atau klik 2x / Spasi) untuk memilih, bisa lebih dari satu");
        tbAlergi.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                int r = tbAlergi.getSelectedRow();
                if (r < 0) {
                    return;
                }
                if (evt.getClickCount() == 2 && tbAlergi.columnAtPoint(evt.getPoint()) != 0) {
                    tabMode.setValueAt(!Boolean.TRUE.equals(tabMode.getValueAt(r, 0)), r, 0);
                }
                sinkron(r);
            }
        });
        tbAlergi.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                int r = tbAlergi.getSelectedRow();
                if (evt.getKeyCode() == KeyEvent.VK_SPACE && r >= 0) {
                    tabMode.setValueAt(!Boolean.TRUE.equals(tabMode.getValueAt(r, 0)), r, 0);
                    sinkron(r);
                    evt.consume();
                } else if (evt.getKeyCode() == KeyEvent.VK_ENTER) {
                    evt.consume();
                    BtnPilihActionPerformed();
                } else if (evt.getKeyCode() == KeyEvent.VK_SHIFT) {
                    TCari.requestFocus();
                } else if (evt.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    dispose();
                }
            }

            @Override
            public void keyReleased(java.awt.event.KeyEvent evt) {
                int r = tbAlergi.getSelectedRow();
                if (r >= 0) {
                    sinkron(r);
                }
            }
        });
        Scroll.setViewportView(tbAlergi);
        internalFrame1.add(Scroll, java.awt.BorderLayout.CENTER);

        panelisi3.setName("panelisi3");
        panelisi3.setPreferredSize(new java.awt.Dimension(100, 43));
        panelisi3.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 4, 9));

        label9.setText("Key Word :");
        label9.setName("label9");
        label9.setPreferredSize(new java.awt.Dimension(68, 23));
        panelisi3.add(label9);

        TCari.setName("TCari");
        TCari.setPreferredSize(new java.awt.Dimension(250, 23));
        TCari.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override
            public void keyPressed(java.awt.event.KeyEvent evt) {
                if (evt.getKeyCode() == KeyEvent.VK_ENTER) {
                    tampil();
                    tbAlergi.requestFocus();
                } else if (evt.getKeyCode() == KeyEvent.VK_DOWN || evt.getKeyCode() == KeyEvent.VK_PAGE_DOWN) {
                    tbAlergi.requestFocus();
                } else if (evt.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    dispose();
                }
            }
        });
        panelisi3.add(TCari);

        BtnCari.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png")));
        BtnCari.setMnemonic('1');
        BtnCari.setToolTipText("Alt+1");
        BtnCari.setName("BtnCari");
        BtnCari.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnCari.addActionListener(evt -> tampil());
        panelisi3.add(BtnCari);

        BtnAll.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png")));
        BtnAll.setMnemonic('2');
        BtnAll.setToolTipText("Alt+2");
        BtnAll.setName("BtnAll");
        BtnAll.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnAll.addActionListener(evt -> {
            TCari.setText("");
            tampil();
        });
        panelisi3.add(BtnAll);

        label10.setText("Record :");
        label10.setName("label10");
        label10.setPreferredSize(new java.awt.Dimension(60, 23));
        panelisi3.add(label10);

        LCount.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LCount.setText("0");
        LCount.setName("LCount");
        LCount.setPreferredSize(new java.awt.Dimension(40, 23));
        panelisi3.add(LCount);

        LTerpilih.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LTerpilih.setText("Dipilih : 0");
        LTerpilih.setName("LTerpilih");
        LTerpilih.setPreferredSize(new java.awt.Dimension(90, 23));
        panelisi3.add(LTerpilih);

        BtnPilih.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png")));
        BtnPilih.setMnemonic('P');
        BtnPilih.setText("Pilih");
        BtnPilih.setToolTipText("Alt+P");
        BtnPilih.setName("BtnPilih");
        BtnPilih.setPreferredSize(new java.awt.Dimension(90, 23));
        BtnPilih.addActionListener(evt -> BtnPilihActionPerformed());
        panelisi3.add(BtnPilih);

        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png")));
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setToolTipText("Alt+K");
        BtnKeluar.setName("BtnKeluar");
        BtnKeluar.setPreferredSize(new java.awt.Dimension(90, 23));
        BtnKeluar.addActionListener(evt -> dispose());
        panelisi3.add(BtnKeluar);

        internalFrame1.add(panelisi3, java.awt.BorderLayout.PAGE_END);
        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);
        pack();
    }

    private static String kategori(String c) {
        switch (c) {
            case "food": return "Makanan";
            case "medication": return "Obat";
            case "environment": return "Lingkungan";
            case "biologic": return "Biologis";
            default: return "Lainnya";
        }
    }

    /** Isi tabel sesuai kata kunci pencarian; yang sudah dicentang selalu tampil paling atas. */
    private void tampil() {
        String q = TCari.getText().trim().toLowerCase(Locale.ROOT);
        tabMode.setRowCount(0);
        List<SatuSehatKamusAlergi.Entri> kamus = SatuSehatKamusAlergi.semua();
        for (int putaran = 0; putaran < 2; putaran++) {
            for (SatuSehatKamusAlergi.Entri e : kamus) {
                String kw = e.keyword.toLowerCase(Locale.ROOT);
                boolean cek = terpilih.contains(kw);
                if ((putaran == 0) != cek) {
                    continue;
                }
                if (!cek && !q.isEmpty() && !kw.contains(q) && !e.codingDisplay.toLowerCase(Locale.ROOT).contains(q)
                        && !kategori(e.category).toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                tabMode.addRow(new Object[]{cek, e.keyword, kategori(e.category), e.codingCode, e.codingDisplay});
            }
        }
        LCount.setText("" + tabMode.getRowCount());
        LTerpilih.setText("Dipilih : " + terpilih.size());
        if (tabMode.getRowCount() > 0) {
            tbAlergi.setRowSelectionInterval(0, 0);
        }
    }

    private void sinkron(int r) {
        String kw = tabMode.getValueAt(r, 1).toString().toLowerCase(Locale.ROOT);
        if (Boolean.TRUE.equals(tabMode.getValueAt(r, 0))) {
            terpilih.add(kw);
        } else {
            terpilih.remove(kw);
        }
        LTerpilih.setText("Dipilih : " + terpilih.size());
    }

    private void BtnPilihActionPerformed() {
        if (tbAlergi.isEditing()) {
            tbAlergi.getCellEditor().stopCellEditing();
        }
        // Enter tanpa centang apa pun = pilih baris yang sedang disorot.
        if (terpilih.isEmpty() && tbAlergi.getSelectedRow() >= 0) {
            terpilih.add(tabMode.getValueAt(tbAlergi.getSelectedRow(), 1).toString().toLowerCase(Locale.ROOT));
        }
        List<String> bagian = new ArrayList<>(terpilih);
        bagian.addAll(manual);
        String baru = bagian.isEmpty() ? "Tidak ada" : String.join(", ", bagian);
        if (baru.length() > 80) {
            JOptionPane.showMessageDialog(this, "Isian alergi maksimal 80 karakter (sekarang " + baru.length() + ").\nKurangi pilihan atau isian manual.");
            return;
        }
        hasil = baru;
        dispose();
    }

    /** Tampilkan popup; kembalikan isian kolom Alergi yang baru, atau null bila Keluar. */
    public static String tampilkan(java.awt.Component parent, String isianSekarang) {
        Window owner = parent instanceof Window ? (Window) parent : (parent == null ? null : javax.swing.SwingUtilities.getWindowAncestor(parent));
        SatuSehatPilihAlergi dlg = new SatuSehatPilihAlergi(owner, isianSekarang == null ? "" : isianSekarang);
        int w = 720, h = 460;
        if (owner != null) {
            w = Math.max(640, Math.min(900, owner.getWidth() - 40));
            h = Math.max(400, Math.min(600, owner.getHeight() - 60));
        }
        dlg.setSize(w, h);
        dlg.setLocationRelativeTo(owner);
        dlg.TCari.requestFocusInWindow();
        dlg.setVisible(true);
        return dlg.hasil;
    }
}
