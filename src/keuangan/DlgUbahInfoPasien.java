package keuangan;

import fungsi.batasInput;
import fungsi.koneksiDB;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import javax.swing.JOptionPane;
import javax.swing.WindowConstants;
import simrskhanza.DlgCariPerusahaan;

/**
 * RSPK: popup "Ubah Informasi Pasien" dari panel Informasi Pasien di billing Ranap/Ralan.
 * Mengubah penanggung jawab (pasien.keluarga/namakeluarga, ikut reg_periksa.hubunganpj/p_jawab
 * kunjungan ini), Instansi Pasien, NIP/NRP, telp keluarga & wali (pasien_kontak),
 * anak ke & mess (pasien_perusahaan, bila diaktifkan seperti di form Pasien).
 */
public class DlgUbahInfoPasien extends javax.swing.JDialog {
    private final boolean tampilkanperusahaan = fungsi.PasienPerusahaan.tampilkan();
    private String noRawat = "", noRm = "";
    private Runnable sesudahSimpan;
    private DlgCariPerusahaan perusahaan;

    public DlgUbahInfoPasien(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        TNamaPJ.setDocument(new batasInput((byte) 50).getKata(TNamaPJ));
        TNip.setDocument(new batasInput((byte) 30).getKata(TNip));
        TTelpKeluarga.setDocument(new batasInput((byte) 30).getKata(TTelpKeluarga));
        TTelpWali.setDocument(new batasInput((byte) 30).getKata(TTelpWali));
        TAnakKe.setDocument(new batasInput((byte) 3).getOnlyAngka(TAnakKe));
        LblAnakKe.setVisible(tampilkanperusahaan);
        TAnakKe.setVisible(tampilkanperusahaan);
        LblMess.setVisible(tampilkanperusahaan);
        CmbMess.setVisible(tampilkanperusahaan);
        setSize(460, tampilkanperusahaan ? 300 : 270);
    }

    /** Muat data pasien dari no_rawat; sesudahSimpan dijalankan setelah berhasil disimpan. */
    public void setPasien(String noRawat, Runnable sesudahSimpan) {
        this.noRawat = noRawat;
        this.sesudahSimpan = sesudahSimpan;
        noRm = "";
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select p.no_rkm_medis,p.keluarga,p.namakeluarga,p.perusahaan_pasien,ifnull(pp.nama_perusahaan,''),p.nip "+
                "from reg_periksa r inner join pasien p on p.no_rkm_medis=r.no_rkm_medis "+
                "left join perusahaan_pasien pp on pp.kode_perusahaan=p.perusahaan_pasien where r.no_rawat=?")) {
            ps.setString(1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    noRm = rs.getString(1);
                    CmbKeluarga.setSelectedItem(rs.getString(2));
                    TNamaPJ.setText(nz(rs.getString(3)));
                    kdperusahaan.setText(nz(rs.getString(4)));
                    nmperusahaan.setText(nz(rs.getString(5)));
                    TNip.setText(nz(rs.getString(6)));
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Ubah Info Pasien : " + e.getMessage());
        }
        String[] telp = fungsi.KontakKeluarga.ambilPasien(noRm);
        TTelpKeluarga.setText(nz(telp[0]));
        TTelpWali.setText(nz(telp[1]));
        if (tampilkanperusahaan) {
            String anak = fungsi.PasienPerusahaan.ambil(noRm);
            TAnakKe.setText(anak == null ? "" : anak);
            String mess = fungsi.PasienPerusahaan.ambilMess(noRm);
            CmbMess.setSelectedItem(mess.equals("") ? "-" : mess);
        }
        aturAnakKe();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    // sama dengan form Pasien: Anak ke hanya untuk penanggung jawab AYAH/IBU
    private void aturAnakKe() {
        Object pj = CmbKeluarga.getSelectedItem();
        boolean anak = "AYAH".equals(pj) || "IBU".equals(pj);
        if (!anak) TAnakKe.setText("");
        TAnakKe.setEnabled(anak);
    }

    private void simpan() {
        if (noRm.equals("")) {
            JOptionPane.showMessageDialog(null, "Maaf, data pasien tidak ditemukan...!!!");
            return;
        }
        if (TNamaPJ.getText().trim().equals("")) {
            JOptionPane.showMessageDialog(null, "Nama penanggung jawab masih kosong...!!!");
            TNamaPJ.requestFocus();
            return;
        }
        String kdPeru = kdperusahaan.getText().trim().equals("") ? "-" : kdperusahaan.getText().trim();
        Connection c = koneksiDB.condb();
        try {
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement(
                    "update pasien set keluarga=?,namakeluarga=?,perusahaan_pasien=?,nip=? where no_rkm_medis=?")) {
                ps.setString(1, CmbKeluarga.getSelectedItem().toString());
                ps.setString(2, TNamaPJ.getText().trim());
                ps.setString(3, kdPeru);
                ps.setString(4, TNip.getText().trim());
                ps.setString(5, noRm);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "update reg_periksa set p_jawab=?,hubunganpj=? where no_rawat=?")) {
                ps.setString(1, TNamaPJ.getText().trim());
                ps.setString(2, CmbKeluarga.getSelectedItem().toString());
                ps.setString(3, noRawat);
                ps.executeUpdate();
            }
            c.commit();
        } catch (Exception e) {
            try { c.rollback(); } catch (Exception ex) { }
            System.out.println("Notif Ubah Info Pasien : " + e.getMessage());
            JOptionPane.showMessageDialog(null, "Gagal menyimpan informasi pasien : " + e.getMessage());
            return;
        } finally {
            try { c.setAutoCommit(true); } catch (Exception ex) { }
        }
        fungsi.KontakKeluarga.simpanPasien(noRm, TTelpKeluarga.getText(), TTelpWali.getText());
        if (tampilkanperusahaan) {
            String mess = CmbMess.getSelectedItem().toString();
            boolean tanggungan = !TAnakKe.getText().trim().equals("") || !(mess.equals("-") || mess.trim().equals(""));
            fungsi.PasienPerusahaan.simpan(noRm, tanggungan, TAnakKe.getText(), mess);
        }
        dispose();
        if (sesudahSimpan != null) sesudahSimpan.run();
    }

    /** This method is called from within the constructor to
     * initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is
     * always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        internalFrame1 = new widget.InternalFrame();
        FormInput = new widget.PanelBiasa();
        jLabel1 = new widget.Label();
        CmbKeluarga = new widget.ComboBox();
        TNamaPJ = new widget.TextBox();
        jLabel2 = new widget.Label();
        kdperusahaan = new widget.TextBox();
        nmperusahaan = new widget.TextBox();
        BtnPerusahaan = new widget.Button();
        jLabel3 = new widget.Label();
        TNip = new widget.TextBox();
        jLabel4 = new widget.Label();
        TTelpKeluarga = new widget.TextBox();
        jLabel5 = new widget.Label();
        TTelpWali = new widget.TextBox();
        LblAnakKe = new widget.Label();
        TAnakKe = new widget.TextBox();
        LblMess = new widget.Label();
        CmbMess = new widget.ComboBox();
        panelGlass1 = new widget.panelisi();
        BtnSimpan = new widget.Button();
        BtnKeluar = new widget.Button();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Ubah Informasi Pasien ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        FormInput.setName("FormInput"); // NOI18N
        FormInput.setPreferredSize(new java.awt.Dimension(430, 195));
        FormInput.setLayout(null);

        jLabel1.setText("Penanggung Jawab :");
        jLabel1.setName("jLabel1"); // NOI18N
        FormInput.add(jLabel1);
        jLabel1.setBounds(0, 10, 110, 23);

        CmbKeluarga.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "AYAH", "IBU", "ISTRI", "SUAMI", "SAUDARA", "ANAK", "DIRI SENDIRI", "LAIN-LAIN" }));
        CmbKeluarga.setName("CmbKeluarga"); // NOI18N
        CmbKeluarga.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                CmbKeluargaItemStateChanged(evt);
            }
        });
        FormInput.add(CmbKeluarga);
        CmbKeluarga.setBounds(114, 10, 110, 23);

        TNamaPJ.setToolTipText("Nama penanggung jawab");
        TNamaPJ.setName("TNamaPJ"); // NOI18N
        FormInput.add(TNamaPJ);
        TNamaPJ.setBounds(228, 10, 190, 23);

        jLabel2.setText("Instansi Pasien :");
        jLabel2.setName("jLabel2"); // NOI18N
        FormInput.add(jLabel2);
        jLabel2.setBounds(0, 40, 110, 23);

        kdperusahaan.setEditable(false);
        kdperusahaan.setName("kdperusahaan"); // NOI18N
        FormInput.add(kdperusahaan);
        kdperusahaan.setBounds(114, 40, 60, 23);

        nmperusahaan.setEditable(false);
        nmperusahaan.setName("nmperusahaan"); // NOI18N
        FormInput.add(nmperusahaan);
        nmperusahaan.setBounds(178, 40, 212, 23);

        BtnPerusahaan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        BtnPerusahaan.setToolTipText("Pilih Instansi/Perusahaan Pasien");
        BtnPerusahaan.setName("BtnPerusahaan"); // NOI18N
        BtnPerusahaan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnPerusahaanActionPerformed(evt);
            }
        });
        FormInput.add(BtnPerusahaan);
        BtnPerusahaan.setBounds(393, 40, 25, 23);

        jLabel3.setText("NIP/NRP :");
        jLabel3.setName("jLabel3"); // NOI18N
        FormInput.add(jLabel3);
        jLabel3.setBounds(0, 70, 110, 23);

        TNip.setName("TNip"); // NOI18N
        FormInput.add(TNip);
        TNip.setBounds(114, 70, 150, 23);

        jLabel4.setText("Telp Keluarga :");
        jLabel4.setName("jLabel4"); // NOI18N
        FormInput.add(jLabel4);
        jLabel4.setBounds(0, 100, 110, 23);

        TTelpKeluarga.setToolTipText("Nomor telepon keluarga pasien");
        TTelpKeluarga.setName("TTelpKeluarga"); // NOI18N
        FormInput.add(TTelpKeluarga);
        TTelpKeluarga.setBounds(114, 100, 150, 23);

        jLabel5.setText("Telp Wali :");
        jLabel5.setName("jLabel5"); // NOI18N
        FormInput.add(jLabel5);
        jLabel5.setBounds(0, 130, 110, 23);

        TTelpWali.setToolTipText("Nomor telepon wali pasien");
        TTelpWali.setName("TTelpWali"); // NOI18N
        FormInput.add(TTelpWali);
        TTelpWali.setBounds(114, 130, 150, 23);

        LblAnakKe.setText("Anak ke - :");
        LblAnakKe.setName("LblAnakKe"); // NOI18N
        FormInput.add(LblAnakKe);
        LblAnakKe.setBounds(0, 160, 110, 23);

        TAnakKe.setToolTipText("Anak ke berapa dalam tanggungan perusahaan, kosongkan bila bukan anak");
        TAnakKe.setName("TAnakKe"); // NOI18N
        FormInput.add(TAnakKe);
        TAnakKe.setBounds(114, 160, 50, 23);

        LblMess.setText("Mess :");
        LblMess.setName("LblMess"); // NOI18N
        FormInput.add(LblMess);
        LblMess.setBounds(170, 160, 45, 23);

        CmbMess.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "-", "MESS", "NON MESS" }));
        CmbMess.setName("CmbMess"); // NOI18N
        FormInput.add(CmbMess);
        CmbMess.setBounds(219, 160, 100, 23);

        internalFrame1.add(FormInput, java.awt.BorderLayout.CENTER);

        panelGlass1.setName("panelGlass1"); // NOI18N
        panelGlass1.setPreferredSize(new java.awt.Dimension(55, 55));

        BtnSimpan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpan.setMnemonic('S');
        BtnSimpan.setText("Simpan");
        BtnSimpan.setToolTipText("Alt+S");
        BtnSimpan.setName("BtnSimpan"); // NOI18N
        BtnSimpan.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnSimpan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpanActionPerformed(evt);
            }
        });
        panelGlass1.add(BtnSimpan);

        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png"))); // NOI18N
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setToolTipText("Alt+K");
        BtnKeluar.setName("BtnKeluar"); // NOI18N
        BtnKeluar.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnKeluar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKeluarActionPerformed(evt);
            }
        });
        panelGlass1.add(BtnKeluar);

        internalFrame1.add(panelGlass1, java.awt.BorderLayout.PAGE_END);

        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void CmbKeluargaItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_CmbKeluargaItemStateChanged
        aturAnakKe();
    }//GEN-LAST:event_CmbKeluargaItemStateChanged

    private void BtnPerusahaanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnPerusahaanActionPerformed
        if (perusahaan == null || !perusahaan.isDisplayable()) {
            perusahaan = new DlgCariPerusahaan(null, false);
            perusahaan.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            perusahaan.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    if (perusahaan.getTable().getSelectedRow() != -1) {
                        kdperusahaan.setText(perusahaan.getTable().getValueAt(perusahaan.getTable().getSelectedRow(), 0).toString());
                        nmperusahaan.setText(perusahaan.getTable().getValueAt(perusahaan.getTable().getSelectedRow(), 1).toString());
                    }
                    BtnPerusahaan.requestFocus();
                    perusahaan = null;
                }
            });
            perusahaan.getTable().addKeyListener(new KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_SPACE) perusahaan.dispose();
                }
            });
            java.awt.Window w = getOwner() != null && getOwner().isShowing() ? getOwner() : this;
            perusahaan.setSize(Math.max(600, w.getWidth() - 20), Math.max(400, w.getHeight() - 20));
            perusahaan.setLocationRelativeTo(w);
        }
        if (!perusahaan.isVisible()) {
            perusahaan.emptTeks();
            perusahaan.isCek();
        }
        if (perusahaan.isVisible()) {
            perusahaan.toFront();
            return;
        }
        perusahaan.setVisible(true);
    }//GEN-LAST:event_BtnPerusahaanActionPerformed

    private void BtnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpanActionPerformed
        simpan();
    }//GEN-LAST:event_BtnSimpanActionPerformed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        dispose();
    }//GEN-LAST:event_BtnKeluarActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnKeluar;
    private widget.Button BtnPerusahaan;
    private widget.Button BtnSimpan;
    private widget.ComboBox CmbKeluarga;
    private widget.ComboBox CmbMess;
    private widget.PanelBiasa FormInput;
    private widget.Label LblAnakKe;
    private widget.Label LblMess;
    private widget.TextBox TAnakKe;
    private widget.TextBox TNamaPJ;
    private widget.TextBox TNip;
    private widget.TextBox TTelpKeluarga;
    private widget.TextBox TTelpWali;
    private widget.InternalFrame internalFrame1;
    private widget.Label jLabel1;
    private widget.Label jLabel2;
    private widget.Label jLabel3;
    private widget.Label jLabel4;
    private widget.Label jLabel5;
    private widget.TextBox kdperusahaan;
    private widget.TextBox nmperusahaan;
    private widget.panelisi panelGlass1;
    // End of variables declaration//GEN-END:variables
}
