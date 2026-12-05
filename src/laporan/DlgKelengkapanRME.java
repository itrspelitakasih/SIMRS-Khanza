/*
 * RSPK: Kelengkapan RME Pasien.
 * Daftar kunjungan Rawat Jalan / Rawat Inap beserta kelengkapan berkas RME per pasien
 * (Ada / Belum / - tidak diperlukan), jumlah berkas wajib yang sudah ada dan status Lengkap / Belum Lengkap.
 * Aturan wajib & cek "ada" sama dengan panel Kelengkapan Berkas RME (fungsi.KelengkapanBerkasRME).
 * Klik ganda kolom berkas / klik kanan = lihat berkas (report yang sama dengan Tarik Berkas Klaim BPJS).
 */

package laporan;

import bridging.TarikBerkasBPJS;
import fungsi.KelengkapanBerkasRME;
import fungsi.WarnaTable;
import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.validasi;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.nio.file.Files;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import net.sf.jasperreports.view.JasperViewer;

public final class DlgKelengkapanRME extends javax.swing.JDialog {
    private static final int DASAR = 7; // kolom data kunjungan
    private static final int STATUS = DASAR, WAJIB = DASAR + 1, BERKAS = DASAR + 2; // Status, Wajib Ada, lalu kolom berkas
    private final DefaultTableModel tabModeRalan, tabModeRanap;
    private final List<TarikBerkasBPJS.Berkas> berkasRalan = TarikBerkasBPJS.daftar(false), berkasRanap = TarikBerkasBPJS.daftar(true);
    private final validasi Valid = new validasi();
    /** Pembuatan berkas untuk dilihat di satu thread: lab & triase memakai tabel sementara bersama. */
    private final ExecutorService kerja = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "KelengkapanRME");
        t.setDaemon(true);
        return t;
    });
    private int muat = 0;
    private boolean ranapDimuat = false;

    public DlgKelengkapanRME(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        setLocation(8, 1);
        setSize(885, 674);

        tabModeRalan = buatModel(new String[]{"No.Rawat", "No.RM", "Nama Pasien", "Tgl.Registrasi", "Poliklinik", "Dokter", "Cara Bayar"}, berkasRalan);
        tabModeRanap = buatModel(new String[]{"No.Rawat", "No.RM", "Nama Pasien", "Tgl.Masuk", "Tgl.Pulang", "Kamar", "Cara Bayar"}, berkasRanap);
        aturTabel(tbRalan, tabModeRalan, new int[]{120, 92, 180, 128, 130, 160, 120}, berkasRalan);
        aturTabel(tbRanap, tabModeRanap, new int[]{120, 92, 180, 128, 128, 165, 120}, berkasRanap);

        TCari.setDocument(new fungsi.batasInput((byte) 100).getKata(TCari));
        LProses.setText("");
        aturLabelTanggal();
    }

    /** Kolom: data kunjungan, satu kolom per berkas, lalu Wajib (ada/wajib) dan Status. */
    private DefaultTableModel buatModel(String[] dasar, List<TarikBerkasBPJS.Berkas> berkas) {
        String[] kolom = new String[DASAR + berkas.size() + 2];
        System.arraycopy(dasar, 0, kolom, 0, DASAR);
        for (int i = 0; i < berkas.size(); i++) kolom[BERKAS + i] = berkas.get(i).kolom;
        kolom[WAJIB] = "Wajib Ada";
        kolom[STATUS] = "Status";
        return new DefaultTableModel(null, kolom) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    private void aturTabel(widget.Table tb, DefaultTableModel model, int[] lebar, List<TarikBerkasBPJS.Berkas> berkas) {
        tb.setModel(model);
        tb.setPreferredScrollableViewportSize(new Dimension(500, 500));
        tb.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < model.getColumnCount(); i++) {
            int w;
            if (i < DASAR) w = lebar[i];
            else if (i >= BERKAS) w = Math.max(55, berkas.get(i - BERKAS).kolom.length() * 7 + 10);
            else if (i == WAJIB) w = 70;
            else w = 105;
            tb.getColumnModel().getColumn(i).setPreferredWidth(w);
        }
        tb.setDefaultRenderer(Object.class, new WarnaKelengkapan(berkas.size()));
        tb.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { popup(tb, e); }
            @Override public void mouseReleased(MouseEvent e) { popup(tb, e); }
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int c = tb.columnAtPoint(e.getPoint());
                    if (c >= BERKAS && c < BERKAS + berkasTab().size()) lihat(berkasTab().get(c - BERKAS), tb.getSelectedRow());
                }
            }
        });
    }

    /** Ada = hijau, Belum = merah, - = abu-abu; kolom Status hijau/merah. */
    private static final class WarnaKelengkapan extends WarnaTable {
        private static final Color HIJAU = new Color(0, 130, 60), MERAH = new Color(200, 0, 0), ABU = new Color(170, 170, 170);
        private final int jumlahBerkas;
        WarnaKelengkapan(int jumlahBerkas) { this.jumlahBerkas = jumlahBerkas; }
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
            Component k = super.getTableCellRendererComponent(t, v, sel, f, r, c);
            String s = v == null ? "" : v.toString();
            if (c >= DASAR) {
                setHorizontalAlignment(SwingConstants.CENTER);
                k.setFont(k.getFont().deriveFont(s.equals("-") ? Font.PLAIN : Font.BOLD));
                if (!sel) {
                    if (s.equals("Ada") || s.equals("Lengkap")) k.setForeground(HIJAU);
                    else if (s.equals("Belum") || s.equals("Belum Lengkap")) k.setForeground(MERAH);
                    else if (s.equals("-")) k.setForeground(ABU);
                    else k.setForeground(c == WAJIB ? new Color(50, 50, 50) : t.getForeground());
                }
            } else {
                setHorizontalAlignment(SwingConstants.LEFT);
                k.setFont(k.getFont().deriveFont(Font.PLAIN));
                if (!sel) k.setForeground(t.getForeground());
            }
            return k;
        }
    }

    /** This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always regenerated by the Form Editor. */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        internalFrame1 = new widget.InternalFrame();
        panelGlass6 = new widget.panelisi();
        LTanggal = new widget.Label();
        DTPCari1 = new widget.Tanggal();
        jLabel21 = new widget.Label();
        DTPCari2 = new widget.Tanggal();
        jLabel18 = new widget.Label();
        CmbStatus = new widget.ComboBox();
        jLabel16 = new widget.Label();
        TCari = new widget.TextBox();
        BtnCari = new widget.Button();
        BtnAll = new widget.Button();
        jLabel7 = new widget.Label();
        LCount = new widget.Label();
        BtnPrint = new widget.Button();
        BtnKeluar = new widget.Button();
        LProses = new widget.Label();
        TabRawat = new widget.TabPane();
        Scroll1 = new widget.ScrollPane();
        tbRalan = new widget.Table();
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

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Kelengkapan RME Pasien ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 11), new java.awt.Color(50, 50, 50))); // NOI18N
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

        jLabel18.setText("Status :");
        jLabel18.setName("jLabel18"); // NOI18N
        jLabel18.setPreferredSize(new java.awt.Dimension(45, 23));
        panelGlass6.add(jLabel18);

        CmbStatus.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "Semua", "Belum Lengkap", "Lengkap" }));
        CmbStatus.setName("CmbStatus"); // NOI18N
        CmbStatus.setPreferredSize(new java.awt.Dimension(115, 23));
        panelGlass6.add(CmbStatus);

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

        BtnPrint.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/b_print.png"))); // NOI18N
        BtnPrint.setMnemonic('T');
        BtnPrint.setText("Cetak");
        BtnPrint.setToolTipText("Alt+T");
        BtnPrint.setName("BtnPrint"); // NOI18N
        BtnPrint.setPreferredSize(new java.awt.Dimension(100, 23));
        BtnPrint.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnPrintActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnPrint);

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
        LProses.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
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

        tbRalan.setToolTipText("Klik ganda kolom berkas untuk melihat berkas itu, klik kanan untuk menu lihat berkas");
        tbRalan.setName("tbRalan"); // NOI18N
        Scroll1.setViewportView(tbRalan);

        TabRawat.addTab("Rawat Jalan", Scroll1);

        Scroll2.setName("Scroll2"); // NOI18N
        Scroll2.setOpaque(true);

        tbRanap.setToolTipText("Klik ganda kolom berkas untuk melihat berkas itu, klik kanan untuk menu lihat berkas");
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
        } else if (evt.getKeyCode() == KeyEvent.VK_PAGE_UP) {
            BtnKeluar.requestFocus();
        }
    }//GEN-LAST:event_TCariKeyPressed

    private void BtnCariActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCariActionPerformed
        ranapDimuat = false;
        tampil();
    }//GEN-LAST:event_BtnCariActionPerformed

    private void BtnAllActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnAllActionPerformed
        TCari.setText("");
        CmbStatus.setSelectedIndex(0);
        ranapDimuat = false;
        tampil();
    }//GEN-LAST:event_BtnAllActionPerformed

    private void BtnPrintActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnPrintActionPerformed
        cetak();
    }//GEN-LAST:event_BtnPrintActionPerformed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        dispose();
    }//GEN-LAST:event_BtnKeluarActionPerformed

    private void TabRawatStateChanged(javax.swing.event.ChangeEvent evt) {//GEN-FIRST:event_TabRawatStateChanged
        aturLabelTanggal();
        if (isVisible() && ranap() && !ranapDimuat) tampil();
        else ringkasan();
    }//GEN-LAST:event_TabRawatStateChanged

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnAll;
    private widget.Button BtnCari;
    private widget.Button BtnKeluar;
    private widget.Button BtnPrint;
    private widget.ComboBox CmbStatus;
    private widget.Tanggal DTPCari1;
    private widget.Tanggal DTPCari2;
    private widget.Label LCount;
    private widget.Label LProses;
    private widget.Label LTanggal;
    private widget.ScrollPane Scroll1;
    private widget.ScrollPane Scroll2;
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
    // End of variables declaration//GEN-END:variables

    // ===================================================================== data

    private boolean ranap() { return TabRawat.getSelectedIndex() == 1; }
    private widget.Table tabelAktif() { return ranap() ? tbRanap : tbRalan; }
    private DefaultTableModel modelAktif() { return ranap() ? tabModeRanap : tabModeRalan; }
    private List<TarikBerkasBPJS.Berkas> berkasTab() { return ranap() ? berkasRanap : berkasRalan; }

    private void aturLabelTanggal() {
        if (LTanggal == null) return;
        LTanggal.setText(ranap() ? "Tgl.Pulang :" : "Tgl.Registrasi :");
    }

    /** Muat daftar kunjungan tab aktif di latar belakang; kelengkapan semua pasien diambil dalam satu query. */
    private void tampil() {
        final boolean ri = ranap();
        final DefaultTableModel model = ri ? tabModeRanap : tabModeRalan;
        final String tgl1 = Valid.SetTgl(DTPCari1.getSelectedItem() + ""), tgl2 = Valid.SetTgl(DTPCari2.getSelectedItem() + "");
        final int status = CmbStatus.getSelectedIndex();
        final String cari = TCari.getText().trim();
        final int token = ++muat;
        if (ri) ranapDimuat = true;
        LProses.setText("Memuat data " + (ri ? "rawat inap" : "rawat jalan") + "...");
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<List<Object[]>, Void>() {
            @Override protected List<Object[]> doInBackground() throws Exception {
                return ambilData(ri, tgl1, tgl2, status, cari);
            }
            @Override protected void done() {
                if (token != muat) return;
                setCursor(Cursor.getDefaultCursor());
                try {
                    List<Object[]> data = get();
                    Valid.tabelKosong(model);
                    for (Object[] b : data) model.addRow(b);
                    ringkasan();
                } catch (Exception e) {
                    System.out.println("Notif Kelengkapan RME : " + e);
                    LProses.setText("Gagal memuat data: " + e.getMessage());
                }
            }
        }.execute();
    }

    private List<Object[]> ambilData(boolean ri, String tgl1, String tgl2, int status, String cari) throws Exception {
        List<TarikBerkasBPJS.Berkas> berkas = ri ? berkasRanap : berkasRalan;
        String filter = cari.isEmpty() ? "" : " and (r.no_rawat like ? or r.no_rkm_medis like ? or p.nm_pasien like ? or d.nm_dokter like ? or pj.png_jawab like ?)";
        String sql;
        if (!ri) {
            sql = "select r.no_rawat,r.no_rkm_medis,p.nm_pasien,concat(r.tgl_registrasi,' ',r.jam_reg),pl.nm_poli,d.nm_dokter,pj.png_jawab," + KelengkapanBerkasRME.sqlKolom() +
                " from reg_periksa r inner join pasien p on p.no_rkm_medis=r.no_rkm_medis inner join poliklinik pl on pl.kd_poli=r.kd_poli" +
                " inner join dokter d on d.kd_dokter=r.kd_dokter inner join penjab pj on pj.kd_pj=r.kd_pj" +
                " where r.status_lanjut='Ralan' and r.stts<>'Batal' and r.tgl_registrasi between ? and ?" + filter +
                " order by r.tgl_registrasi,r.jam_reg,r.no_rawat";
        } else {
            sql = "select r.no_rawat,r.no_rkm_medis,p.nm_pasien,k.masuk,k.pulang," +
                "ifnull((select concat(ki.kd_kamar,' ',b.nm_bangsal) from kamar_inap ki inner join kamar km on km.kd_kamar=ki.kd_kamar" +
                " inner join bangsal b on b.kd_bangsal=km.kd_bangsal where ki.no_rawat=r.no_rawat order by ki.tgl_masuk desc,ki.jam_masuk desc limit 1),'')," +
                "pj.png_jawab," + KelengkapanBerkasRME.sqlKolom() +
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
            if (!cari.isEmpty()) for (int j = 0; j < 5; j++) ps.setString(i++, "%" + cari + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    KelengkapanBerkasRME.Hasil h = KelengkapanBerkasRME.hitung(rs, DASAR + 1, ri);
                    boolean lengkap = h.wajibAda == h.wajib;
                    if ((status == 1 && lengkap) || (status == 2 && !lengkap)) continue;
                    Object[] baris = new Object[DASAR + berkas.size() + 2];
                    for (int c = 0; c < DASAR; c++) baris[c] = rs.getString(c + 1) == null ? "" : rs.getString(c + 1);
                    for (int b = 0; b < berkas.size(); b++) {
                        int st = h.status.get(b);
                        baris[BERKAS + b] = st == KelengkapanBerkasRME.ADA ? "Ada" : (st == KelengkapanBerkasRME.BELUM ? "Belum" : "-");
                    }
                    baris[WAJIB] = h.wajibAda + "/" + h.wajib;
                    baris[STATUS] = lengkap ? "Lengkap" : "Belum Lengkap";
                    hasil.add(baris);
                }
            }
        }
        return hasil;
    }

    /** Jumlah record & ringkasan lengkap / belum lengkap tab aktif. */
    private void ringkasan() {
        DefaultTableModel model = modelAktif();
        if (model == null) return; // tab berubah saat initComponents, tabel belum dibuat
        int n = model.getRowCount(), lengkap = 0, kolom = STATUS;
        for (int i = 0; i < n; i++) if ("Lengkap".equals(model.getValueAt(i, kolom))) lengkap++;
        LCount.setText("" + n);
        LProses.setText(n == 0 ? "" : "Lengkap : " + lengkap + "   Belum Lengkap : " + (n - lengkap) +
            "   (" + Math.round(lengkap * 100.0 / n) + "% lengkap)");
    }

    private String nilai(int baris, int kolom) {
        Object o = modelAktif().getValueAt(tabelAktif().convertRowIndexToModel(baris), kolom);
        return o == null ? "" : o.toString();
    }

    // ===================================================================== popup & lihat berkas

    private void popup(widget.Table tb, MouseEvent e) {
        if (!e.isPopupTrigger()) return;
        int r = tb.rowAtPoint(e.getPoint());
        if (r < 0) return;
        tb.setRowSelectionInterval(r, r);
        widget.PopupMenu menu = new widget.PopupMenu();
        List<TarikBerkasBPJS.Berkas> berkas = berkasTab();
        for (int i = 0; i < berkas.size(); i++) {
            final TarikBerkasBPJS.Berkas b = berkas.get(i);
            boolean ada = nilai(r, BERKAS + i).equals("Ada");
            widget.MenuItem m = new widget.MenuItem("Lihat " + b.judul + (ada ? "" : "  (belum ada)"));
            m.setForeground(ada ? new Color(50, 50, 50) : new Color(150, 150, 150));
            m.addActionListener(a -> lihat(b, r));
            menu.add(m);
        }
        menu.addSeparator();
        widget.MenuItem segar = new widget.MenuItem("Refresh");
        segar.addActionListener(a -> BtnCariActionPerformed(null));
        menu.add(segar);
        menu.show(tb, e.getX(), e.getY());
    }

    private void lihat(TarikBerkasBPJS.Berkas b, int r) {
        if (r < 0) return;
        int i = berkasTab().indexOf(b);
        if (i >= 0 && !nilai(r, BERKAS + i).equals("Ada")) {
            JOptionPane.showMessageDialog(this, "Berkas " + b.judul + " untuk pasien " + nilai(r, 2) + " belum ada / belum diisi..!!");
            return;
        }
        final String noRawat = nilai(r, 0), nama = nilai(r, 2);
        proses("Membuat " + b.judul + " " + nama + "...");
        kerja.submit(() -> {
            try {
                List<TarikBerkasBPJS.Dok> dok = TarikBerkasBPJS.buat(b, noRawat);
                if (dok.isEmpty()) {
                    selesai();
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
                selesai();
            } catch (Throwable e) {
                System.out.println("Notif Kelengkapan RME : " + e);
                selesai();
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

    // ===================================================================== cetak

    /** Cetak tab aktif: HTML / WPS / CSV (pola Status Data RM), baris terakhir = jumlah "Ada" per berkas. */
    private void cetak() {
        DefaultTableModel model = modelAktif();
        if (model == null) return; // tab berubah saat initComponents, tabel belum dibuat
        if (model.getRowCount() == 0) {
            JOptionPane.showMessageDialog(null, "Maaf, data sudah habis. Tidak ada data yang bisa anda print...!!!!");
            BtnPrint.requestFocus();
            return;
        }
        Object pilihan = JOptionPane.showInputDialog(null, "Silahkan pilih laporan..!", "Pilihan Cetak", JOptionPane.QUESTION_MESSAGE, null,
            new Object[]{"Laporan 1 (HTML)", "Laporan 2 (WPS)", "Laporan 3 (CSV)"}, "Laporan 1 (HTML)");
        if (pilihan == null) return;
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            int kolom = model.getColumnCount(), nBerkas = berkasTab().size();
            int[] jumlahAda = new int[nBerkas];
            for (int r = 0; r < model.getRowCount(); r++) {
                for (int b = 0; b < nBerkas; b++) if ("Ada".equals(model.getValueAt(r, BERKAS + b))) jumlahAda[b]++;
            }
            String judul = "KELENGKAPAN RME " + (ranap() ? "RAWAT INAP (TGL.PULANG) " : "RAWAT JALAN ") + "PERIODE " +
                DTPCari1.getSelectedItem() + " s.d. " + DTPCari2.getSelectedItem();
            File f;
            if (pilihan.toString().contains("CSV")) {
                StringBuilder s = new StringBuilder();
                for (int c = 0; c < kolom; c++) s.append(c == 0 ? "" : ";").append("\"").append(model.getColumnName(c)).append("\"");
                s.append("\n");
                for (int r = 0; r < model.getRowCount(); r++) {
                    for (int c = 0; c < kolom; c++) s.append(c == 0 ? "" : ";").append("\"").append(model.getValueAt(r, c)).append("\"");
                    s.append("\n");
                }
                for (int c = 0; c < kolom; c++) {
                    String v = c == DASAR - 1 ? "Jumlah Ada" : (c >= BERKAS && c < BERKAS + nBerkas ? "" + jumlahAda[c - BERKAS] : "");
                    s.append(c == 0 ? "" : ";").append("\"").append(v).append("\"");
                }
                s.append("\n");
                f = new File("KelengkapanRME.csv");
                try (BufferedWriter bw = new BufferedWriter(new FileWriter(f))) { bw.write(s.toString()); }
            } else {
                try (BufferedWriter bg = new BufferedWriter(new FileWriter(new File("file2.css")))) {
                    bg.write(".isi td{border-right: 1px solid #e2e7dd;font: 11px Arial;height:12px;border-bottom: 1px solid #e2e7dd;background: #ffffff;color:#323232;}" +
                        ".isi2 td{font: 11px Arial;height:12px;background: #ffffff;color:#323232;}");
                }
                StringBuilder s = new StringBuilder("<tr class='isi'>");
                for (int c = 0; c < kolom; c++) s.append("<td valign='middle' bgcolor='#FFFAFA' align='center'>").append(model.getColumnName(c)).append("</td>");
                s.append("</tr>");
                for (int r = 0; r < model.getRowCount(); r++) {
                    s.append("<tr class='isi'>");
                    for (int c = 0; c < kolom; c++) {
                        String v = model.getValueAt(r, c) == null ? "" : model.getValueAt(r, c).toString();
                        String warna = v.equals("Belum") || v.equals("Belum Lengkap") ? " style='color:#c80000'" : "";
                        s.append("<td valign='top'").append(c >= DASAR ? " align='center'" : "").append(warna).append(">").append(v).append("</td>");
                    }
                    s.append("</tr>");
                }
                s.append("<tr class='isi'>");
                for (int c = 0; c < kolom; c++) {
                    String v = c == DASAR - 1 ? "Jumlah Ada" : (c >= BERKAS && c < BERKAS + nBerkas ? "" + jumlahAda[c - BERKAS] : "");
                    s.append("<td valign='top' align='center'><b>").append(v).append("</b></td>");
                }
                s.append("</tr>");
                f = new File(pilihan.toString().contains("WPS") ? "KelengkapanRME.wps" : "KelengkapanRME.html");
                try (BufferedWriter bw = new BufferedWriter(new FileWriter(f))) {
                    bw.write("<html><head><link href=\"file2.css\" rel=\"stylesheet\" type=\"text/css\" /></head><body>" +
                        "<table width='100%' border='0' align='center' cellpadding='3px' cellspacing='0' class='tbl_form'><tr class='isi2'><td valign='top' align='center'>" +
                        "<font size='4' face='Arial'>" + akses.getnamars() + "</font><br>" +
                        akses.getalamatrs() + ", " + akses.getkabupatenrs() + ", " + akses.getpropinsirs() + "<br>" +
                        akses.getkontakrs() + ", E-mail : " + akses.getemailrs() + "<br><br>" +
                        "<font size='2' face='Arial'>" + judul + "<br>" + LProses.getText() + "<br><br></font></td></tr></table>" +
                        "<table width='100%' border='0' align='center' cellpadding='3px' cellspacing='0' class='tbl_form'>" + s + "</table></body></html>");
                }
            }
            Desktop.getDesktop().browse(f.toURI());
        } catch (Exception e) {
            System.out.println("Notif Kelengkapan RME : " + e);
        }
        setCursor(Cursor.getDefaultCursor());
    }

    // ===================================================================== bantuan

    private void proses(String teks) {
        SwingUtilities.invokeLater(() -> {
            LProses.setText(teks);
            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        });
    }

    private void selesai() {
        SwingUtilities.invokeLater(() -> {
            ringkasan();
            setCursor(Cursor.getDefaultCursor());
        });
    }

    private void pesan(String teks) {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, teks));
    }

    /** Buka file dengan aplikasi bawaan OS (Windows/Linux). */
    private void buka(File f) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(f);
                return;
            }
        } catch (Exception e) {
            System.out.println("Notif Kelengkapan RME buka : " + e);
        }
        try {
            String os = System.getProperty("os.name").toLowerCase();
            if (os.contains("win")) Runtime.getRuntime().exec(new String[]{"explorer", f.getAbsolutePath()});
            else if (os.contains("mac")) Runtime.getRuntime().exec(new String[]{"open", f.getAbsolutePath()});
            else Runtime.getRuntime().exec(new String[]{"xdg-open", f.getAbsolutePath()});
        } catch (Exception e) {
            System.out.println("Notif Kelengkapan RME buka : " + e);
            pesan("File tersimpan di " + f.getAbsolutePath());
        }
    }
}
