/*
 * RSPK: Tarik Berkas Klaim BPJS.
 * Daftar pasien Rawat Jalan / Rawat Inap beserta status berkas klaim ("Ada" / kosong) per kunjungan.
 * Klik kanan = lihat satu berkas, lihat semua (PDF gabungan), simpan ke folder.
 * Isi berkas dibuat oleh TarikBerkasBPJS (report yang sama dengan cetakan di form aslinya).
 */

package bridging;

import fungsi.WarnaTable;
import fungsi.koneksiDB;
import fungsi.validasi;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.prefs.Preferences;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import net.sf.jasperreports.view.JasperViewer;

public final class BPJSTarikBerkas extends javax.swing.JDialog {
    private static final int DASAR = 9; // kolom sebelum kolom berkas
    private final DefaultTableModel tabModeRalan, tabModeUgd, tabModeRanap;
    /** Berkas per tab, urut indeks tab: Rawat Jalan, UGD, Rawat Inap (= TarikBerkasBPJS.RJ/UGD/RI). */
    private final List<TarikBerkasBPJS.Berkas> berkasRalan = TarikBerkasBPJS.daftar(TarikBerkasBPJS.RJ),
        berkasUgd = TarikBerkasBPJS.daftar(TarikBerkasBPJS.UGD), berkasRanap = TarikBerkasBPJS.daftar(TarikBerkasBPJS.RI);
    private final validasi Valid = new validasi();
    /** Semua pembuatan berkas di satu thread: lab & triase memakai tabel sementara bersama. */
    private final ExecutorService kerja = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "TarikBerkasBPJS");
        t.setDaemon(true);
        return t;
    });
    private final Preferences pref = Preferences.userNodeForPackage(BPJSTarikBerkas.class);
    private int muat = 0;
    private final boolean[] dimuat = new boolean[3];

    public BPJSTarikBerkas(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        setLocation(8, 1);
        setSize(885, 674);

        tabModeRalan = buatModel(new String[]{"P", "No.Rawat", "No.RM", "Nama Pasien", "No.SEP", "Tgl.Registrasi", "Poliklinik", "Dokter", "Cara Bayar"}, berkasRalan);
        tabModeUgd = buatModel(new String[]{"P", "No.Rawat", "No.RM", "Nama Pasien", "No.SEP", "Tgl.Registrasi", "Poliklinik", "Dokter", "Cara Bayar"}, berkasUgd);
        tabModeRanap = buatModel(new String[]{"P", "No.Rawat", "No.RM", "Nama Pasien", "No.SEP", "Tgl.Masuk", "Tgl.Pulang", "Kamar", "Cara Bayar"}, berkasRanap);
        aturTabel(tbRalan, tabModeRalan, new int[]{22, 120, 92, 180, 145, 128, 130, 160, 120}, berkasRalan);
        aturTabel(tbUgd, tabModeUgd, new int[]{22, 120, 92, 180, 145, 128, 130, 160, 120}, berkasUgd);
        aturTabel(tbRanap, tabModeRanap, new int[]{22, 120, 92, 180, 145, 128, 128, 165, 120}, berkasRanap);

        TCari.setDocument(new fungsi.batasInput((byte) 100).getKata(TCari));
        LProses.setText("");
        aturLabelTanggal();
    }

    private DefaultTableModel buatModel(String[] dasar, List<TarikBerkasBPJS.Berkas> berkas) {
        String[] kolom = new String[DASAR + berkas.size()];
        System.arraycopy(dasar, 0, kolom, 0, DASAR);
        for (int i = 0; i < berkas.size(); i++) kolom[DASAR + i] = berkas.get(i).kolom;
        return new DefaultTableModel(null, kolom) {
            @Override public boolean isCellEditable(int r, int c) { return c == 0; }
            @Override public Class<?> getColumnClass(int c) { return c == 0 ? Boolean.class : String.class; }
        };
    }

    private void aturTabel(widget.Table tb, DefaultTableModel model, int[] lebar, List<TarikBerkasBPJS.Berkas> berkas) {
        tb.setModel(model);
        tb.setPreferredScrollableViewportSize(new Dimension(500, 500));
        tb.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < model.getColumnCount(); i++) {
            tb.getColumnModel().getColumn(i).setPreferredWidth(i < DASAR ? lebar[i] : Math.max(55, berkas.get(i - DASAR).kolom.length() * 7 + 10));
        }
        tb.setDefaultRenderer(String.class, new WarnaBerkas());
        tb.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { popup(tb, e); }
            @Override public void mouseReleased(MouseEvent e) { popup(tb, e); }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int c = tb.columnAtPoint(e.getPoint());
                    if (c >= DASAR) lihat(berkasTab().get(c - DASAR), tb.getSelectedRow());
                }
            }
        });
    }

    /** Kolom berkas: "Ada" hijau tebal di tengah. */
    private static final class WarnaBerkas extends WarnaTable {
        private static final Color HIJAU = new Color(0, 130, 60);
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
            Component k = super.getTableCellRendererComponent(t, v, sel, f, r, c);
            if (c >= DASAR) {
                setHorizontalAlignment(SwingConstants.CENTER);
                k.setFont(k.getFont().deriveFont(Font.BOLD));
                if (!sel) k.setForeground(HIJAU);
            } else {
                setHorizontalAlignment(SwingConstants.LEFT);
                if (!sel) k.setForeground(t.getForeground());
            }
            return k;
        }
    }

    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        internalFrame1 = new widget.InternalFrame();
        panelGlass6 = new widget.panelisi();
        LTanggal = new widget.Label();
        DTPCari1 = new widget.Tanggal();
        jLabel21 = new widget.Label();
        DTPCari2 = new widget.Tanggal();
        jLabel18 = new widget.Label();
        CmbBayar = new widget.ComboBox();
        jLabel16 = new widget.Label();
        TCari = new widget.TextBox();
        BtnCari = new widget.Button();
        BtnAll = new widget.Button();
        jLabel7 = new widget.Label();
        LCount = new widget.Label();
        BtnLihat = new widget.Button();
        BtnSimpan = new widget.Button();
        BtnKeluar = new widget.Button();
        LProses = new widget.Label();
        TabRawat = new widget.TabPane();
        Scroll1 = new widget.ScrollPane();
        tbRalan = new widget.Table();
        Scroll3 = new widget.ScrollPane();
        tbUgd = new widget.Table();
        Scroll2 = new widget.ScrollPane();
        tbRanap = new widget.Table();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowOpened(java.awt.event.WindowEvent evt) {
                formWindowOpened(evt);
            }
            public void windowClosed(java.awt.event.WindowEvent evt) {
                formWindowClosed(evt);
            }
        });

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Tarik Berkas Klaim BPJS ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 11), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        panelGlass6.setName("panelGlass6"); // NOI18N
        panelGlass6.setPreferredSize(new java.awt.Dimension(100, 75));
        panelGlass6.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        LTanggal.setText("Tgl.Registrasi :");
        LTanggal.setName("LTanggal"); // NOI18N
        LTanggal.setPreferredSize(new java.awt.Dimension(80, 23));
        panelGlass6.add(LTanggal);

        DTPCari1.setForeground(new java.awt.Color(50, 70, 50));
        DTPCari1.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "05-12-2026" }));
        DTPCari1.setDisplayFormat("dd-MM-yyyy");
        DTPCari1.setName("DTPCari1"); // NOI18N
        DTPCari1.setOpaque(false);
        DTPCari1.setPreferredSize(new java.awt.Dimension(90, 23));
        panelGlass6.add(DTPCari1);

        jLabel21.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel21.setText("s.d.");
        jLabel21.setName("jLabel21"); // NOI18N
        jLabel21.setPreferredSize(new java.awt.Dimension(23, 23));
        panelGlass6.add(jLabel21);

        DTPCari2.setForeground(new java.awt.Color(50, 70, 50));
        DTPCari2.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "05-12-2026" }));
        DTPCari2.setDisplayFormat("dd-MM-yyyy");
        DTPCari2.setName("DTPCari2"); // NOI18N
        DTPCari2.setOpaque(false);
        DTPCari2.setPreferredSize(new java.awt.Dimension(90, 23));
        panelGlass6.add(DTPCari2);

        jLabel18.setText("Bayar :");
        jLabel18.setName("jLabel18"); // NOI18N
        jLabel18.setPreferredSize(new java.awt.Dimension(45, 23));
        panelGlass6.add(jLabel18);

        CmbBayar.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "BPJS", "Semua" }));
        CmbBayar.setName("CmbBayar"); // NOI18N
        CmbBayar.setPreferredSize(new java.awt.Dimension(80, 23));
        panelGlass6.add(CmbBayar);

        jLabel16.setText("Key Word :");
        jLabel16.setName("jLabel16"); // NOI18N
        jLabel16.setPreferredSize(new java.awt.Dimension(65, 23));
        panelGlass6.add(jLabel16);

        TCari.setName("TCari"); // NOI18N
        TCari.setPreferredSize(new java.awt.Dimension(190, 23));
        TCari.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TCariKeyPressed(evt);
            }
        });
        panelGlass6.add(TCari);

        BtnCari.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png"))); // NOI18N
        BtnCari.setMnemonic('6');
        BtnCari.setToolTipText("Alt+6");
        BtnCari.setName("BtnCari"); // NOI18N
        BtnCari.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnCari.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCariActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnCari);

        BtnAll.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png"))); // NOI18N
        BtnAll.setMnemonic('M');
        BtnAll.setToolTipText("Alt+M");
        BtnAll.setName("BtnAll"); // NOI18N
        BtnAll.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnAll.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnAllActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnAll);

        jLabel7.setText("Record :");
        jLabel7.setName("jLabel7"); // NOI18N
        jLabel7.setPreferredSize(new java.awt.Dimension(50, 23));
        panelGlass6.add(jLabel7);

        LCount.setText("0");
        LCount.setName("LCount"); // NOI18N
        LCount.setPreferredSize(new java.awt.Dimension(45, 23));
        panelGlass6.add(LCount);

        BtnLihat.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png"))); // NOI18N
        BtnLihat.setMnemonic('L');
        BtnLihat.setText("Lihat Semua");
        BtnLihat.setToolTipText("Alt+L - semua berkas pasien terpilih digabung menjadi 1 PDF");
        BtnLihat.setName("BtnLihat"); // NOI18N
        BtnLihat.setPreferredSize(new java.awt.Dimension(115, 23));
        BtnLihat.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnLihatActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnLihat);

        BtnSimpan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpan.setMnemonic('S');
        BtnSimpan.setText("Simpan ke Folder");
        BtnSimpan.setToolTipText("Alt+S - simpan berkas pasien yang dicentang (atau yang dipilih) ke folder");
        BtnSimpan.setName("BtnSimpan"); // NOI18N
        BtnSimpan.setPreferredSize(new java.awt.Dimension(140, 23));
        BtnSimpan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpanActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnSimpan);

        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png"))); // NOI18N
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setToolTipText("Alt+K");
        BtnKeluar.setName("BtnKeluar"); // NOI18N
        BtnKeluar.setPreferredSize(new java.awt.Dimension(90, 23));
        BtnKeluar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKeluarActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnKeluar);

        LProses.setForeground(new java.awt.Color(0, 100, 170));
        LProses.setText("Proses");
        LProses.setName("LProses"); // NOI18N
        LProses.setPreferredSize(new java.awt.Dimension(600, 23));
        panelGlass6.add(LProses);

        internalFrame1.add(panelGlass6, java.awt.BorderLayout.PAGE_END);

        TabRawat.setBackground(new java.awt.Color(255, 255, 253));
        TabRawat.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(241, 246, 236)));
        TabRawat.setForeground(new java.awt.Color(50, 50, 50));
        TabRawat.setFont(new java.awt.Font("Tahoma", 0, 11)); // NOI18N
        TabRawat.setName("TabRawat"); // NOI18N
        TabRawat.addChangeListener(new javax.swing.event.ChangeListener() {
            public void stateChanged(javax.swing.event.ChangeEvent evt) {
                TabRawatStateChanged(evt);
            }
        });

        Scroll1.setName("Scroll1"); // NOI18N
        Scroll1.setOpaque(true);

        tbRalan.setToolTipText("Klik kanan untuk melihat / menyimpan berkas, klik ganda kolom berkas untuk melihat berkas itu");
        tbRalan.setName("tbRalan"); // NOI18N
        Scroll1.setViewportView(tbRalan);

        TabRawat.addTab("Rawat Jalan", Scroll1);

        Scroll3.setName("Scroll3"); // NOI18N
        Scroll3.setOpaque(true);

        tbUgd.setToolTipText("Klik kanan untuk melihat / menyimpan berkas, klik ganda kolom berkas untuk melihat berkas itu");
        tbUgd.setName("tbUgd"); // NOI18N
        Scroll3.setViewportView(tbUgd);

        TabRawat.addTab("UGD", Scroll3);

        Scroll2.setName("Scroll2"); // NOI18N
        Scroll2.setOpaque(true);

        tbRanap.setToolTipText("Klik kanan untuk melihat / menyimpan berkas, klik ganda kolom berkas untuk melihat berkas itu");
        tbRanap.setName("tbRanap"); // NOI18N
        Scroll2.setViewportView(tbRanap);

        TabRawat.addTab("Rawat Inap", Scroll2);

        internalFrame1.add(TabRawat, java.awt.BorderLayout.CENTER);

        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void formWindowOpened(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_formWindowOpened
        tampil();
    }//GEN-LAST:event_formWindowOpened

    private void formWindowClosed(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_formWindowClosed
        kerja.shutdownNow();
    }//GEN-LAST:event_formWindowClosed

    private void TCariKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TCariKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER) {
            BtnCariActionPerformed(null);
        } else if (evt.getKeyCode() == KeyEvent.VK_PAGE_DOWN) {
            BtnCari.requestFocus();
        } else if (evt.getKeyCode() == KeyEvent.VK_UP) {
            tabelAktif().requestFocus();
        }
    }//GEN-LAST:event_TCariKeyPressed

    private void BtnCariActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCariActionPerformed
        tampil();
    }//GEN-LAST:event_BtnCariActionPerformed

    private void BtnAllActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnAllActionPerformed
        TCari.setText("");
        tampil();
    }//GEN-LAST:event_BtnAllActionPerformed

    private void BtnLihatActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnLihatActionPerformed
        int r = barisTerpilih();
        if (r >= 0) lihatSemua(r);
    }//GEN-LAST:event_BtnLihatActionPerformed

    private void BtnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpanActionPerformed
        simpan();
    }//GEN-LAST:event_BtnSimpanActionPerformed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        dispose();
    }//GEN-LAST:event_BtnKeluarActionPerformed

    private void TabRawatStateChanged(javax.swing.event.ChangeEvent evt) {//GEN-FIRST:event_TabRawatStateChanged
        aturLabelTanggal();
        if (isVisible() && !dimuat[jenis()]) tampil();
    }//GEN-LAST:event_TabRawatStateChanged

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnAll;
    private widget.Button BtnCari;
    private widget.Button BtnKeluar;
    private widget.Button BtnLihat;
    private widget.Button BtnSimpan;
    private widget.ComboBox CmbBayar;
    private widget.Tanggal DTPCari1;
    private widget.Tanggal DTPCari2;
    private widget.Label LCount;
    private widget.Label LProses;
    private widget.Label LTanggal;
    private widget.ScrollPane Scroll1;
    private widget.ScrollPane Scroll2;
    private widget.ScrollPane Scroll3;
    private widget.TextBox TCari;
    private widget.TabPane TabRawat;
    private widget.InternalFrame internalFrame1;
    private widget.Label jLabel16;
    private widget.Label jLabel18;
    private widget.Label jLabel21;
    private widget.Label jLabel7;
    private widget.panelisi panelGlass6;
    private widget.Table tbRalan;
    private widget.Table tbRanap;
    private widget.Table tbUgd;
    // End of variables declaration//GEN-END:variables

    // ===================================================================== data

    /** Jenis tab aktif: TarikBerkasBPJS.RJ / UGD / RI (sama dengan indeks tab). */
    private int jenis() {
        int i = TabRawat.getSelectedIndex();
        return i == TarikBerkasBPJS.UGD || i == TarikBerkasBPJS.RI ? i : TarikBerkasBPJS.RJ;
    }
    private boolean ranap() { return jenis() == TarikBerkasBPJS.RI; }
    private widget.Table tabel(int j) { return j == TarikBerkasBPJS.RI ? tbRanap : (j == TarikBerkasBPJS.UGD ? tbUgd : tbRalan); }
    private DefaultTableModel model(int j) { return j == TarikBerkasBPJS.RI ? tabModeRanap : (j == TarikBerkasBPJS.UGD ? tabModeUgd : tabModeRalan); }
    private List<TarikBerkasBPJS.Berkas> berkas(int j) { return j == TarikBerkasBPJS.RI ? berkasRanap : (j == TarikBerkasBPJS.UGD ? berkasUgd : berkasRalan); }
    private widget.Table tabelAktif() { return tabel(jenis()); }
    private DefaultTableModel modelAktif() { return model(jenis()); }
    private List<TarikBerkasBPJS.Berkas> berkasTab() { return berkas(jenis()); }

    private void aturLabelTanggal() {
        LTanggal.setText(ranap() ? "Tgl.Pulang :" : "Tgl.Registrasi :");
    }

    /** Muat daftar pasien tab aktif di latar belakang; status berkas diambil dalam satu query. */
    private void tampil() {
        final int jn = jenis();
        final DefaultTableModel model = model(jn);
        final List<TarikBerkasBPJS.Berkas> berkas = berkas(jn);
        final String tgl1 = Valid.SetTgl(DTPCari1.getSelectedItem() + ""), tgl2 = Valid.SetTgl(DTPCari2.getSelectedItem() + "");
        final boolean bpjs = CmbBayar.getSelectedIndex() == 0;
        final String cari = TCari.getText().trim();
        final int token = ++muat;
        dimuat[jn] = true;
        LProses.setText("Memuat data " + (jn == TarikBerkasBPJS.RI ? "rawat inap" : (jn == TarikBerkasBPJS.UGD ? "UGD" : "rawat jalan")) + "...");
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<List<Object[]>, Void>() {
            @Override protected List<Object[]> doInBackground() throws Exception {
                return ambilData(jn, berkas, tgl1, tgl2, bpjs, cari);
            }
            @Override protected void done() {
                if (token != muat) return;
                setCursor(Cursor.getDefaultCursor());
                try {
                    List<Object[]> data = get();
                    Valid.tabelKosong(model);
                    for (Object[] b : data) model.addRow(b);
                    LCount.setText("" + data.size());
                    LProses.setText("");
                } catch (Exception e) {
                    System.out.println("Notif Tarik Berkas : " + e);
                    LProses.setText("Gagal memuat data: " + e.getMessage());
                }
            }
        }.execute();
    }

    private List<Object[]> ambilData(int jn, List<TarikBerkasBPJS.Berkas> berkas, String tgl1, String tgl2, boolean bpjs, String cari) throws Exception {
        final boolean ri = jn == TarikBerkasBPJS.RI;
        StringBuilder kolom = new StringBuilder();
        for (TarikBerkasBPJS.Berkas b : berkas) kolom.append(",if(").append(b.sqlAda).append(",'Ada','')");
        String sep = "ifnull((select s.no_sep from bridging_sep s where s.no_rawat=r.no_rawat order by s.jnspelayanan" + (ri ? "" : " desc") + " limit 1),'')";
        String filter = (bpjs ? " and (pj.png_jawab like '%BPJS%' or exists(select 1 from bridging_sep s where s.no_rawat=r.no_rawat))" : "") +
            (cari.isEmpty() ? "" : " and (r.no_rawat like ? or r.no_rkm_medis like ? or p.nm_pasien like ? or d.nm_dokter like ? or pj.png_jawab like ?" +
                " or exists(select 1 from bridging_sep s where s.no_rawat=r.no_rawat and s.no_sep like ?))");
        String sql;
        if (!ri) {
            sql = "select r.no_rawat,r.no_rkm_medis,p.nm_pasien," + sep + ",concat(r.tgl_registrasi,' ',r.jam_reg),pl.nm_poli,d.nm_dokter,pj.png_jawab" + kolom +
                " from reg_periksa r inner join pasien p on p.no_rkm_medis=r.no_rkm_medis inner join poliklinik pl on pl.kd_poli=r.kd_poli" +
                " inner join dokter d on d.kd_dokter=r.kd_dokter inner join penjab pj on pj.kd_pj=r.kd_pj" +
                " where r.status_lanjut='Ralan' and r.stts<>'Batal' and r.tgl_registrasi between ? and ?" +
                " and r.kd_poli " + (jn == TarikBerkasBPJS.UGD ? "in " : "not in ") + TarikBerkasBPJS.POLI_UGD + filter +
                " order by r.tgl_registrasi,r.jam_reg,r.no_rawat";
        } else {
            sql = "select r.no_rawat,r.no_rkm_medis,p.nm_pasien," + sep + ",k.masuk,k.pulang," +
                "ifnull((select concat(ki.kd_kamar,' ',b.nm_bangsal) from kamar_inap ki inner join kamar km on km.kd_kamar=ki.kd_kamar" +
                " inner join bangsal b on b.kd_bangsal=km.kd_bangsal where ki.no_rawat=r.no_rawat order by ki.tgl_masuk desc,ki.jam_masuk desc limit 1),'')," +
                "pj.png_jawab" + kolom +
                " from (select no_rawat,min(concat(tgl_masuk,' ',jam_masuk)) masuk,max(concat(tgl_keluar,' ',jam_keluar)) pulang from kamar_inap" +
                " where no_rawat in (select no_rawat from kamar_inap where tgl_keluar between ? and ? and stts_pulang<>'Pindah Kamar')" +
                " group by no_rawat) k inner join reg_periksa r on r.no_rawat=k.no_rawat" +
                " inner join pasien p on p.no_rkm_medis=r.no_rkm_medis inner join dokter d on d.kd_dokter=r.kd_dokter inner join penjab pj on pj.kd_pj=r.kd_pj" +
                " where 1=1" + filter + " order by k.pulang,r.no_rawat";
        }
        List<Object[]> hasil = new ArrayList<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, tgl1);
            ps.setString(i++, tgl2);
            if (!cari.isEmpty()) for (int j = 0; j < 6; j++) ps.setString(i++, "%" + cari + "%");
            try (ResultSet rs = ps.executeQuery()) {
                int n = DASAR - 1 + berkas.size();
                while (rs.next()) {
                    Object[] baris = new Object[n + 1];
                    baris[0] = false;
                    for (int c = 1; c <= n; c++) baris[c] = rs.getString(c) == null ? "" : rs.getString(c);
                    hasil.add(baris);
                }
            }
        }
        return hasil;
    }

    private String nilai(int baris, int kolom) {
        Object o = modelAktif().getValueAt(tabelAktif().convertRowIndexToModel(baris), kolom);
        return o == null ? "" : o.toString();
    }

    private boolean ada(int baris, int iBerkas) { return nilai(baris, DASAR + iBerkas).equals("Ada"); }

    private int barisTerpilih() {
        int r = tabelAktif().getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Silahkan pilih pasien terlebih dahulu..!!");
            tabelAktif().requestFocus();
        }
        return r;
    }

    /** Nama folder bawaan pasien: NAMA - RM - SEP - RJ/UGD/RI tanggal (ranap: tanggal pulang). */
    private String folderPasien(int r) {
        return TarikBerkasBPJS.namaFolder(nilai(r, 3), nilai(r, 2), nilai(r, 4), jenis(), nilai(r, ranap() ? 6 : 5));
    }

    // ===================================================================== popup klik kanan

    private void popup(widget.Table tb, MouseEvent e) {
        if (!e.isPopupTrigger()) return;
        int r = tb.rowAtPoint(e.getPoint());
        if (r < 0) return;
        tb.setRowSelectionInterval(r, r);
        widget.PopupMenu menu = new widget.PopupMenu();
        List<TarikBerkasBPJS.Berkas> berkas = berkasTab();
        for (int i = 0; i < berkas.size(); i++) {
            final TarikBerkasBPJS.Berkas b = berkas.get(i);
            widget.MenuItem m = new widget.MenuItem("Lihat " + b.judul + (ada(r, i) ? "" : "  (tidak ada)"));
            m.setForeground(ada(r, i) ? new Color(50, 50, 50) : new Color(150, 150, 150));
            m.addActionListener(a -> lihat(b, r));
            menu.add(m);
        }
        menu.addSeparator();
        widget.MenuItem semua = new widget.MenuItem("Lihat Semua Berkas (1 PDF)");
        semua.addActionListener(a -> lihatSemua(r));
        menu.add(semua);
        widget.MenuItem simpan = new widget.MenuItem("Simpan Berkas ke Folder");
        simpan.addActionListener(a -> simpan());
        menu.add(simpan);
        widget.MenuItem segar = new widget.MenuItem("Refresh");
        segar.addActionListener(a -> tampil());
        menu.add(segar);
        menu.show(tb, e.getX(), e.getY());
    }

    // ===================================================================== lihat

    private void lihat(TarikBerkasBPJS.Berkas b, int r) {
        if (r < 0) return;
        int i = berkasTab().indexOf(b);
        if (i >= 0 && !ada(r, i)) {
            JOptionPane.showMessageDialog(this, "Berkas " + b.judul + " untuk pasien " + nilai(r, 3) + " tidak ada / belum diisi..!!");
            return;
        }
        final String noRawat = nilai(r, 1), nama = nilai(r, 3);
        proses("Membuat " + b.judul + " " + nama + "...");
        kerja.submit(() -> {
            try {
                List<TarikBerkasBPJS.Dok> dok = TarikBerkasBPJS.buat(b, noRawat);
                if (dok.isEmpty()) {
                    selesai("");
                    pesan("Berkas " + b.judul + " untuk pasien " + nama + " tidak ditemukan..!!");
                    return;
                }
                for (TarikBerkasBPJS.Dok d : dok) {
                    if (d.jp != null) {
                        SwingUtilities.invokeLater(() -> tampilReport(d));
                    } else if (d.url != null && d.gambar()) {
                        Valid.panggilUrl2(d.url.replace(" ", "%20"));
                    } else {
                        File f = new File(TarikBerkasBPJS.folderSementara(), TarikBerkasBPJS.bersih(nama + " - " + d.nama) + "." + d.ext);
                        Files.write(f.toPath(), TarikBerkasBPJS.keBytes(d));
                        buka(f);
                    }
                }
                selesai("");
            } catch (Throwable e) {
                System.out.println("Notif Tarik Berkas : " + e);
                selesai("");
                pesan("Gagal membuat berkas " + b.judul + " : " + e.getMessage());
            }
        });
    }

    private void tampilReport(TarikBerkasBPJS.Dok d) {
        JasperViewer v = new JasperViewer(d.jp, false);
        v.setTitle(d.nama);
        Dimension layar = Toolkit.getDefaultToolkit().getScreenSize();
        v.setSize(layar.width - 50, layar.height - 50);
        v.setModalExclusionType(java.awt.Dialog.ModalExclusionType.TOOLKIT_EXCLUDE);
        v.setLocationRelativeTo(null);
        v.setVisible(true);
    }

    private void lihatSemua(int r) {
        final boolean ri = ranap();
        final String noRawat = nilai(r, 1), folder = folderPasien(r);
        final List<TarikBerkasBPJS.Berkas> pilih = new ArrayList<>();
        for (int i = 0; i < berkasTab().size(); i++) if (ada(r, i)) pilih.add(berkasTab().get(i));
        if (pilih.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Pasien " + nilai(r, 3) + " belum memiliki berkas klaim..!!");
            return;
        }
        proses("Menggabungkan berkas " + nilai(r, 3) + "...");
        kerja.submit(() -> {
            List<String> gagal = new ArrayList<>();
            List<byte[]> isi = new ArrayList<>();
            List<String> ext = new ArrayList<>();
            for (TarikBerkasBPJS.Berkas b : pilih) {
                proses("Membuat " + b.judul + "...");
                ambil(b, noRawat, isi, ext, null, gagal);
            }
            try {
                File f = new File(TarikBerkasBPJS.folderSementara(), folder + ".pdf");
                Files.write(f.toPath(), TarikBerkasBPJS.gabung(isi, ext));
                buka(f);
                selesai("");
                if (!gagal.isEmpty()) pesan("Sebagian berkas gagal dibuat:\n- " + String.join("\n- ", gagal));
            } catch (Throwable e) {
                System.out.println("Notif Tarik Berkas : " + e);
                selesai("");
                pesan("Gagal menggabungkan berkas : " + e.getMessage());
            }
        });
    }

    /** Buat isi satu jenis berkas; hasil ditambahkan ke isi/ext (dan nama bila tidak null). Kegagalan dicatat, tidak menghentikan proses. */
    private void ambil(TarikBerkasBPJS.Berkas b, String noRawat, List<byte[]> isi, List<String> ext, List<String> nama, List<String> gagal) {
        List<TarikBerkasBPJS.Dok> dok;
        try {
            dok = TarikBerkasBPJS.buat(b, noRawat);
        } catch (Throwable e) {
            System.out.println("Notif Tarik Berkas " + b.kode + " : " + e);
            gagal.add(noRawat + " " + b.judul + " : " + e.getMessage());
            return;
        }
        for (TarikBerkasBPJS.Dok d : dok) {
            try {
                isi.add(TarikBerkasBPJS.keBytes(d));
                ext.add(d.ext);
                if (nama != null) nama.add(d.nama);
            } catch (Throwable e) {
                System.out.println("Notif Tarik Berkas " + d.nama + " : " + e);
                gagal.add(noRawat + " " + d.nama + " : " + e.getMessage());
            }
        }
    }

    // ===================================================================== simpan ke folder

    private void simpan() {
        DefaultTableModel model = modelAktif();
        widget.Table tb = tabelAktif();
        List<Integer> baris = new ArrayList<>();
        for (int i = 0; i < tb.getRowCount(); i++) {
            if (Boolean.TRUE.equals(model.getValueAt(tb.convertRowIndexToModel(i), 0))) baris.add(i);
        }
        if (baris.isEmpty()) {
            int r = barisTerpilih();
            if (r < 0) return;
            baris.add(r);
        }
        final boolean ri = ranap();
        final List<TarikBerkasBPJS.Berkas> berkas = berkasTab();
        boolean[] adaSalahSatu = new boolean[berkas.size()];
        for (int r : baris) for (int i = 0; i < berkas.size(); i++) adaSalahSatu[i] |= ada(r, i);

        DlgSimpan dlg = new DlgSimpan(baris.size() == 1 ? folderPasien(baris.get(0)) : null, baris.size(), berkas, adaSalahSatu);
        dlg.setVisible(true);
        if (!dlg.ok) return;

        final File induk = new File(dlg.TInduk.getText().trim());
        pref.put("folderinduk", induk.getAbsolutePath());
        final boolean[] pilih = new boolean[berkas.size()];
        for (int i = 0; i < berkas.size(); i++) pilih[i] = dlg.cek[i].isSelected();
        final boolean gabungan = dlg.ChkGabung.isSelected(), bukaFolder = dlg.ChkBuka.isSelected();
        pref.putBoolean("gabungan", gabungan);
        pref.putBoolean("bukafolder", bukaFolder);

        // data baris diambil di EDT sebelum proses latar belakang
        final List<String[]> pasien = new ArrayList<>();
        for (int r : baris) {
            String[] p = new String[2 + berkas.size()];
            p[0] = nilai(r, 1);
            p[1] = baris.size() == 1 ? TarikBerkasBPJS.bersih(dlg.TNama.getText()) : folderPasien(r);
            for (int i = 0; i < berkas.size(); i++) p[2 + i] = ada(r, i) ? "1" : "";
            pasien.add(p);
        }

        proses("Menyimpan berkas...");
        kerja.submit(() -> {
            List<String> gagal = new ArrayList<>();
            int jmlFile = 0;
            File terakhir = induk;
            for (int n = 0; n < pasien.size(); n++) {
                String[] p = pasien.get(n);
                File folder = new File(induk, p[1].isEmpty() ? TarikBerkasBPJS.bersih(p[0]) : p[1]);
                if (!folder.isDirectory() && !folder.mkdirs()) {
                    gagal.add("Folder tidak bisa dibuat: " + folder.getAbsolutePath());
                    continue;
                }
                terakhir = folder;
                List<byte[]> semua = new ArrayList<>();
                List<String> semuaExt = new ArrayList<>();
                int urut = 1;
                for (int i = 0; i < berkas.size(); i++) {
                    if (!pilih[i] || p[2 + i].isEmpty()) continue;
                    TarikBerkasBPJS.Berkas b = berkas.get(i);
                    proses("(" + (n + 1) + "/" + pasien.size() + ") " + p[1] + " : " + b.judul + "...");
                    List<byte[]> isi = new ArrayList<>();
                    List<String> ext = new ArrayList<>(), nama = new ArrayList<>();
                    ambil(b, p[0], isi, ext, nama, gagal);
                    for (int k = 0; k < isi.size(); k++) {
                        try {
                            File f = new File(folder, String.format("%02d %s.%s", urut++, TarikBerkasBPJS.bersih(nama.get(k)), ext.get(k)));
                            Files.write(f.toPath(), isi.get(k));
                            jmlFile++;
                            semua.add(isi.get(k));
                            semuaExt.add(ext.get(k));
                        } catch (Throwable e) {
                            gagal.add(p[0] + " " + nama.get(k) + " : " + e.getMessage());
                        }
                    }
                }
                if (gabungan && !semua.isEmpty()) {
                    try {
                        Files.write(new File(folder, "00 GABUNGAN - " + folder.getName() + ".pdf").toPath(), TarikBerkasBPJS.gabung(semua, semuaExt));
                        jmlFile++;
                    } catch (Throwable e) {
                        gagal.add(p[0] + " PDF gabungan : " + e.getMessage());
                    }
                }
            }
            if (bukaFolder) buka(pasien.size() == 1 ? terakhir : induk);
            selesai("Selesai: " + jmlFile + " file tersimpan di " + induk.getAbsolutePath());
            pesan(jmlFile + " file berkas dari " + pasien.size() + " pasien tersimpan di:\n" + (pasien.size() == 1 ? terakhir : induk).getAbsolutePath() +
                (gagal.isEmpty() ? "" : "\n\nGagal (" + gagal.size() + "):\n- " + String.join("\n- ", gagal.subList(0, Math.min(15, gagal.size())))));
        });
    }

    /** Dialog pilihan simpan (widget): folder induk, nama folder pasien, berkas yang disimpan. */
    private final class DlgSimpan extends JDialog {
        boolean ok = false;
        final widget.TextBox TInduk = new widget.TextBox(), TNama = new widget.TextBox();
        final widget.CekBox[] cek;
        final widget.CekBox ChkGabung = new widget.CekBox(), ChkBuka = new widget.CekBox();

        DlgSimpan(String namaFolder, int jmlPasien, List<TarikBerkasBPJS.Berkas> berkas, boolean[] ada) {
            super(BPJSTarikBerkas.this, true);
            setUndecorated(true);
            widget.InternalFrame bingkai = new widget.InternalFrame();
            bingkai.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new Color(240, 245, 235)),
                "::[ Simpan Berkas Klaim ke Folder ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
                javax.swing.border.TitledBorder.DEFAULT_POSITION, new Font("Tahoma", 0, 11), new Color(50, 50, 50)));
            bingkai.setLayout(new java.awt.BorderLayout(1, 1));

            widget.panelisi isi = new widget.panelisi();
            isi.setLayout(new GridBagLayout());
            GridBagConstraints g = new GridBagConstraints();
            g.insets = new Insets(3, 6, 3, 6);
            g.anchor = GridBagConstraints.WEST;
            g.fill = GridBagConstraints.HORIZONTAL;

            g.gridx = 0; g.gridy = 0; g.weightx = 0;
            isi.add(label("Folder Induk :"), g);
            TInduk.setText(pref.get("folderinduk", new File(System.getProperty("user.home"), "Berkas Klaim BPJS").getAbsolutePath()));
            TInduk.setPreferredSize(new Dimension(390, 23));
            g.gridx = 1; g.weightx = 1;
            isi.add(TInduk, g);
            widget.Button pilihFolder = new widget.Button();
            pilihFolder.setIcon(new javax.swing.ImageIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/add_to_folder.png")).getImage().getScaledInstance(16, 16, java.awt.Image.SCALE_SMOOTH)));
            pilihFolder.setToolTipText("Pilih / buat folder");
            pilihFolder.setPreferredSize(new Dimension(28, 23));
            pilihFolder.addActionListener(a -> pilihInduk());
            g.gridx = 2; g.weightx = 0;
            isi.add(pilihFolder, g);

            g.gridx = 0; g.gridy = 1;
            isi.add(label("Nama Folder :"), g);
            if (namaFolder != null) {
                TNama.setText(namaFolder);
            } else {
                TNama.setText("Otomatis per pasien (" + jmlPasien + " pasien): NAMA - RM - SEP - RJ/UGD/RI tanggal");
                TNama.setEditable(false);
            }
            g.gridx = 1; g.gridwidth = 2;
            isi.add(TNama, g);
            g.gridwidth = 1;

            g.gridx = 0; g.gridy = 2; g.anchor = GridBagConstraints.NORTHWEST;
            isi.add(label("Berkas :"), g);
            widget.panelisi daftar = new widget.panelisi();
            daftar.setLayout(new java.awt.GridLayout(0, 2, 4, 0));
            cek = new widget.CekBox[berkas.size()];
            for (int i = 0; i < berkas.size(); i++) {
                cek[i] = new widget.CekBox();
                cek[i].setText(String.format("%02d %s", i + 1, berkas.get(i).judul) + (ada[i] ? "" : "  (tidak ada)"));
                cek[i].setSelected(ada[i]);
                cek[i].setEnabled(ada[i]);
                cek[i].setOpaque(false);
                daftar.add(cek[i]);
            }
            g.gridx = 1; g.gridwidth = 2;
            isi.add(daftar, g);

            g.gridy = 3;
            ChkGabung.setText("Buat juga 1 file PDF gabungan (00 GABUNGAN)");
            ChkGabung.setSelected(pref.getBoolean("gabungan", true));
            ChkGabung.setOpaque(false);
            isi.add(ChkGabung, g);
            g.gridy = 4;
            ChkBuka.setText("Buka folder setelah selesai");
            ChkBuka.setSelected(pref.getBoolean("bukafolder", true));
            ChkBuka.setOpaque(false);
            isi.add(ChkBuka, g);
            bingkai.add(isi, java.awt.BorderLayout.CENTER);

            widget.panelisi tombol = new widget.panelisi();
            tombol.setPreferredSize(new Dimension(100, 43));
            tombol.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 5, 9));
            widget.Button simpan = new widget.Button();
            simpan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png")));
            simpan.setText("Simpan");
            simpan.setMnemonic('S');
            simpan.setPreferredSize(new Dimension(100, 23));
            simpan.addActionListener(a -> setuju());
            widget.Button batal = new widget.Button();
            batal.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Cancel-2-16x16.png")));
            batal.setText("Batal");
            batal.setMnemonic('B');
            batal.setPreferredSize(new Dimension(100, 23));
            batal.addActionListener(a -> dispose());
            tombol.add(simpan);
            tombol.add(batal);
            bingkai.add(tombol, java.awt.BorderLayout.PAGE_END);

            getContentPane().add(bingkai);
            getRootPane().registerKeyboardAction(a -> dispose(), javax.swing.KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
            pack();
            setSize(Math.max(getWidth(), 720), getHeight());
            setLocationRelativeTo(BPJSTarikBerkas.this);
        }

        private widget.Label label(String t) {
            widget.Label l = new widget.Label();
            l.setText(t);
            l.setPreferredSize(new Dimension(85, 23));
            return l;
        }

        private void pilihInduk() {
            JFileChooser fc = new JFileChooser(TInduk.getText().trim());
            fc.setDialogTitle("Pilih Folder Induk Berkas Klaim");
            fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            fc.setAcceptAllFileFilterUsed(false);
            if (fc.showDialog(this, "Pilih") == JFileChooser.APPROVE_OPTION) TInduk.setText(fc.getSelectedFile().getAbsolutePath());
        }

        private void setuju() {
            String induk = TInduk.getText().trim();
            if (induk.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Folder induk masih kosong..!!");
                TInduk.requestFocus();
                return;
            }
            File f = new File(induk);
            if (!f.isDirectory() && !f.mkdirs()) {
                JOptionPane.showMessageDialog(this, "Folder " + induk + " tidak bisa dibuat..!!");
                TInduk.requestFocus();
                return;
            }
            if (TNama.isEditable() && TarikBerkasBPJS.bersih(TNama.getText()).isEmpty()) {
                JOptionPane.showMessageDialog(this, "Nama folder masih kosong..!!");
                TNama.requestFocus();
                return;
            }
            boolean satu = false;
            for (widget.CekBox c : cek) satu |= c.isSelected();
            if (!satu) {
                JOptionPane.showMessageDialog(this, "Pilih minimal satu berkas..!!");
                return;
            }
            ok = true;
            dispose();
        }
    }

    // ===================================================================== bantuan

    private void proses(String teks) {
        SwingUtilities.invokeLater(() -> {
            LProses.setText(teks);
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        });
    }

    private void selesai(String teks) {
        SwingUtilities.invokeLater(() -> {
            LProses.setText(teks);
            setCursor(Cursor.getDefaultCursor());
        });
    }

    private void pesan(String teks) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, teks));
    }

    /** Buka file/folder dengan aplikasi bawaan OS (Windows/Linux). */
    private void buka(File f) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(f);
                return;
            }
        } catch (Exception e) {
            System.out.println("Notif Tarik Berkas buka : " + e);
        }
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) Runtime.getRuntime().exec(new String[]{"explorer", f.getAbsolutePath()});
            else if (os.contains("mac")) Runtime.getRuntime().exec(new String[]{"open", f.getAbsolutePath()});
            else Runtime.getRuntime().exec(new String[]{"xdg-open", f.getAbsolutePath()});
        } catch (Exception e) {
            System.out.println("Notif Tarik Berkas buka : " + e);
            pesan("File tersimpan di " + f.getAbsolutePath());
        }
    }
}
