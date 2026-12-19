package keuangan;

import fungsi.koneksiDB;
import java.awt.Window;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Date;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import laporan.DlgDiagnosaPenyakit;

/**
 * RSPK: panel "Informasi Pasien" di kanan tab Data Tagihan (Billing Ranap & Ralan),
 * dengan tombol cepat: Ubah Jenis Bayar, Input Diagnosa (Diagnosa Pasien no.rawat ini),
 * Pemberian Obat, Tindakan Ralan, Tindakan Ranap, Pemeriksaan Lab & Radiologi
 * (aksi dari menu form billing lewat setAksi). Diisi lewat isi(noRawat), satu query.
 */
public class PanelInfoPasienBilling extends widget.InternalFrame {
    public static final String OBAT = "obat", RALAN = "ralan", RANAP = "ranap", LAB = "lab", RADIOLOGI = "radiologi";
    private final java.util.Map<String, Runnable> aksi = new java.util.HashMap<>();
    private Runnable ubahPenjab;
    private String status = "Ranap";
    private volatile String noRawat = "";
    private volatile Date tglRegistrasi = null;
    private int yTombol = 294; // posisi grid tombol; diatur aturLetak()

    public PanelInfoPasienBilling() {
        this(null, "Ranap");
    }

    public PanelInfoPasienBilling(Runnable ubahPenjab, String status) {
        initComponents();
        this.ubahPenjab = ubahPenjab;
        this.status = status;
        ikon(BtnUbahPenjab, "/picture/47679_card_credit_payment_icon.png");
        ikon(BtnInfoPasien, "/picture/Edit-Male-User.png");
        ikon(BtnDiagnosa, "/picture/6012901_diagnosis_document_medical_paper_records_icon.png");
        ikon(BtnObat, "/picture/5994864_capsule_drug_medicine_pill_tablet_icon.png");
        ikon(BtnRalan, "/picture/5947112_clinic_doctor_healthcare_hospital_medical_icon.png");
        ikon(BtnRanap, "/picture/5983455_bed_hospital_medical_patient_icon.png");
        ikon(BtnLab, "/picture/5898990_blood_clipboard_lab_report_test_icon.png");
        ikon(BtnRadiologi, "/picture/1410153940_radiology.png");
        TDiskon.setVisible(false);
        jLabel10.setVisible(false);
        aturLetak();
    }

    /** Gaya tombol cepat sama dengan shortcut tab Pemeriksaan di Rawat Jalan: ikon 48px diperkecil ke 18px, datar, Tahoma 11. */
    private static void ikon(widget.Button b, String path) {
        java.net.URL u = path == null ? null : PanelInfoPasienBilling.class.getResource(path);
        if (path != null && u != null) {
            b.setIcon(new javax.swing.ImageIcon(new javax.swing.ImageIcon(u).getImage().getScaledInstance(18, 18, java.awt.Image.SCALE_SMOOTH)));
        }
        b.setFocusPainted(false);
        b.setFont(new java.awt.Font("Tahoma", 0, 11));
        b.setGlassColor(new java.awt.Color(255, 255, 255));
        b.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        b.setIconTextGap(5);
        b.setMargin(new java.awt.Insets(1, 4, 1, 1));
        b.setRoundRect(false);
    }

    private widget.Button tombol(String kunci) {
        switch (kunci) {
            case OBAT: return BtnObat;
            case RALAN: return BtnRalan;
            case RANAP: return BtnRanap;
            case LAB: return BtnLab;
            case RADIOLOGI: return BtnRadiologi;
            default: throw new IllegalArgumentException(kunci);
        }
    }

    /** Pasang aksi tombol cepat (OBAT/RALAN/RANAP/LAB/RADIOLOGI); null = tombol dibuang dari panel. */
    public void setAksi(String kunci, Runnable r) {
        aksi.put(kunci, r);
        if (r == null) {
            PanelTombol.remove(tombol(kunci));
            aturTinggi();
        }
    }

    /** Pindahkan tombol milik form billing (mis. Update, Ekspor Rincian) ke grid tombol cepat; mnemonic & hak akses tetap. */
    public void tambahTombol(widget.Button b) {
        b.setPreferredSize(null);
        ikon(b, null);
        PanelTombol.add(b);
        aturTinggi();
    }

    /**
     * RSPK 20261219: tombol cepat untuk item menu klik kanan form billing (mis. Tagihan Operasi/VK, Tambahan Biaya).
     * Teks diambil dari menu, hak akses mengikuti menu (enabled ikut berubah), klik menjalankan aksi yang sama.
     */
    public widget.Button tambahAksi(javax.swing.JMenuItem menu, String pathIkon, Runnable r) {
        widget.Button b = new widget.Button();
        b.setText(menu.getText());
        b.setToolTipText(menu.getText());
        b.setName("Btn" + menu.getName());
        ikon(b, pathIkon);
        b.setEnabled(menu.isEnabled());
        menu.addPropertyChangeListener("enabled", e -> b.setEnabled(menu.isEnabled()));
        b.addActionListener(e -> r.run());
        PanelTombol.add(b);
        aturTinggi();
        return b;
    }

    public void setInfoPasienEnabled(boolean b) {
        BtnInfoPasien.setEnabled(b);
    }

    /** Tinggi grid mengikuti jumlah tombol (baris 26px, jarak 3px) agar jarak antar tombol tetap rapat. */
    private void aturTinggi() {
        int baris = (PanelTombol.getComponentCount() + 1) / 2;
        int tinggi = baris * 26 + Math.max(0, baris - 1) * 3;
        PanelTombol.setBounds(0, yTombol, 290, tinggi);
        FormInfo.setPreferredSize(new java.awt.Dimension(290, yTombol + tinggi + 8));
        FormInfo.revalidate();
        FormInfo.repaint();
    }

    /**
     * RSPK 20261219: info Diskon Jenis Bayar di bawah Alamat (dulu label di bagian atas Billing Ranap).
     * null = baris disembunyikan (mis. Billing Ralan). Aman dipanggil dari thread mana pun.
     */
    public void setDiskon(String teks) {
        Runnable r = () -> {
            boolean ada = teks != null;
            String t = ada && !teks.trim().equals("") ? teks.trim() : "-";
            TDiskon.setText("<html>" + t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</html>");
            TDiskon.setToolTipText(t);
            TDiskon.setVisible(ada);
            jLabel10.setVisible(ada);
            aturLetak();
        };
        if (SwingUtilities.isEventDispatchThread()) r.run(); else SwingUtilities.invokeLater(r);
    }

    /** Baris di bawah Alamat bergeser mengikuti ada/tidaknya baris Diskon dan panjang teksnya (dibungkus per ~30 huruf). */
    private void aturLetak() {
        int y = 228;
        if (TDiskon.isVisible()) {
            String t = TDiskon.getToolTipText() == null ? "" : TDiskon.getToolTipText();
            int baris = Math.max(1, (int) Math.ceil(t.length() / 30.0));
            jLabel10.setBounds(0, y, 85, 23);
            if (baris == 1) {
                TDiskon.setVerticalAlignment(javax.swing.SwingConstants.CENTER);
                TDiskon.setBounds(91, y, 195, 23);
                y += 28;
            } else {
                int h = baris * 15 + 2;
                TDiskon.setVerticalAlignment(javax.swing.SwingConstants.TOP);
                TDiskon.setBounds(91, y + 4, 195, h);
                y += Math.max(28, h + 10);
            }
        }
        jSeparator1.setBounds(0, y, 290, 1);
        jLabel8.setBounds(0, y + 8, 85, 23);
        TJenisBayar.setBounds(91, y + 8, 195, 23);
        jLabel9.setBounds(0, y + 34, 85, 23);
        TPerusahaan.setBounds(91, y + 34, 195, 23);
        yTombol = y + 66;
        aturTinggi();
    }

    public void setIzin(String kunci, boolean b) {
        tombol(kunci).setEnabled(b);
    }

    private void jalankan(String kunci) {
        Runnable r = aksi.get(kunci);
        if (r != null) r.run();
    }

    /** Pasang panel di kanan isi tab ke-index (tab Data Tagihan). status: "Ranap"/"Ralan" untuk Diagnosa Pasien. */
    public static PanelInfoPasienBilling pasang(javax.swing.JTabbedPane tab, int index, String status, Runnable ubahPenjab) {
        PanelInfoPasienBilling p = new PanelInfoPasienBilling(ubahPenjab, status);
        java.awt.Component isiTab = tab.getComponentAt(index);
        // wadah tata letak saja (tak terlihat); bukan widget.PanelBiasa: disposeImageCache-nya NPE bila
        // tab disembunyikan sebelum pernah digambar
        javax.swing.JPanel bungkus = new javax.swing.JPanel(new java.awt.BorderLayout(1, 1));
        bungkus.setOpaque(false);
        bungkus.setName("PanelDataTagihan");
        tab.setComponentAt(index, bungkus);
        bungkus.add(isiTab, java.awt.BorderLayout.CENTER);
        isiTab.setVisible(true); // setComponentAt menyembunyikan komponen lama (tabel tagihan)
        bungkus.add(p, java.awt.BorderLayout.EAST);
        return p;
    }

    public void setUbahPenjabEnabled(boolean b) {
        BtnUbahPenjab.setEnabled(b);
    }

    public void setDiagnosaEnabled(boolean b) {
        BtnDiagnosa.setEnabled(b);
    }

    /** Isi ulang dari database; aman dipanggil dari thread mana pun (tampilan diubah di EDT). */
    public void isi(String noRawat) {
        final String[] d = new String[11];
        java.util.Arrays.fill(d, "");
        String sql =
            "select r.no_rkm_medis,ifnull(p.nm_pasien,''),ifnull(p.jk,''),ifnull(date_format(p.tgl_lahir,'%d-%m-%Y'),''),"+
            "concat(r.umurdaftar,' ',r.sttsumur),ifnull(p.no_peserta,''),ifnull(p.no_tlp,''),"+
            "concat_ws(', ',p.alamat,kel.nm_kel,kec.nm_kec,kab.nm_kab),"+
            "ifnull(pj.png_jawab,r.kd_pj),ifnull(pp.nama_perusahaan,''),r.tgl_registrasi"+
            " from reg_periksa r left join pasien p on p.no_rkm_medis=r.no_rkm_medis "+
            "left join kelurahan kel on kel.kd_kel=p.kd_kel left join kecamatan kec on kec.kd_kec=p.kd_kec "+
            "left join kabupaten kab on kab.kd_kab=p.kd_kab left join penjab pj on pj.kd_pj=r.kd_pj "+
            "left join perusahaan_pasien pp on pp.kode_perusahaan=p.perusahaan_pasien "+
            "where r.no_rawat=?";
        Date tgl = null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            ps.setString(1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    for (int i = 0; i < 10; i++) {
                        String s = rs.getString(i + 1);
                        d[i] = s == null ? "" : s.trim();
                    }
                    tgl = rs.getDate(11);
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Info Pasien Billing : " + e.getMessage());
        }
        this.noRawat = noRawat == null ? "" : noRawat;
        this.tglRegistrasi = tgl;
        Runnable tampil = () -> {
            set(TNoRM, d[0]);
            set(TNama, d[1]);
            set(TJkUmur, (d[2].equals("L") ? "Laki-laki" : d[2].equals("P") ? "Perempuan" : d[2]) + (d[4].equals("") ? "" : " / " + d[4]));
            set(TTglLahir, d[3]);
            set(TNoPeserta, d[5]);
            set(TNoTelp, d[6]);
            String alamat = d[7].trim().equals("") ? "-" : d[7].trim();
            TAlamat.setText("<html>" + alamat.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</html>");
            TAlamat.setToolTipText(alamat);
            set(TJenisBayar, d[8]);
            set(TPerusahaan, d[9]);
        };
        if (SwingUtilities.isEventDispatchThread()) tampil.run(); else SwingUtilities.invokeLater(tampil);
    }

    private static void set(javax.swing.JLabel t, String s) {
        t.setText(s == null || s.trim().equals("") ? "-" : s.trim());
        t.setToolTipText(t.getText());
    }

    /** This method is called from within the constructor to
     * initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is
     * always regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        ScrollInfo = new widget.ScrollPane();
        FormInfo = new widget.PanelBiasa();
        jLabel1 = new widget.Label();
        TNoRM = new widget.Label();
        jLabel2 = new widget.Label();
        TNama = new widget.Label();
        jLabel3 = new widget.Label();
        TJkUmur = new widget.Label();
        jLabel4 = new widget.Label();
        TTglLahir = new widget.Label();
        jLabel5 = new widget.Label();
        TNoPeserta = new widget.Label();
        jLabel6 = new widget.Label();
        TNoTelp = new widget.Label();
        jLabel7 = new widget.Label();
        TAlamat = new widget.Label();
        jLabel10 = new widget.Label();
        TDiskon = new widget.Label();
        jSeparator1 = new javax.swing.JSeparator();
        jLabel8 = new widget.Label();
        TJenisBayar = new widget.Label();
        jLabel9 = new widget.Label();
        TPerusahaan = new widget.Label();
        BtnUbahPenjab = new widget.Button();
        BtnInfoPasien = new widget.Button();
        BtnDiagnosa = new widget.Button();
        PanelTombol = new javax.swing.JPanel();
        BtnObat = new widget.Button();
        BtnRalan = new widget.Button();
        BtnRanap = new widget.Button();
        BtnLab = new widget.Button();
        BtnRadiologi = new widget.Button();

        setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Informasi Pasien ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        setName("PanelInfoPasienBilling"); // NOI18N
        setPreferredSize(new java.awt.Dimension(320, 400));
        setLayout(new java.awt.BorderLayout(1, 1));

        ScrollInfo.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(255, 255, 255)));
        ScrollInfo.setName("ScrollInfo"); // NOI18N
        ScrollInfo.setOpaque(true);

        FormInfo.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(255, 255, 255)));
        FormInfo.setName("FormInfo"); // NOI18N
        FormInfo.setPreferredSize(new java.awt.Dimension(290, 442));
        FormInfo.setLayout(null);

        jLabel1.setText("No.R.M. :");
        jLabel1.setName("jLabel1"); // NOI18N
        FormInfo.add(jLabel1);
        jLabel1.setBounds(0, 10, 85, 23);

        TNoRM.setText("-");
        TNoRM.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TNoRM.setName("TNoRM"); // NOI18N
        FormInfo.add(TNoRM);
        TNoRM.setBounds(91, 10, 195, 23);

        jLabel2.setText("Nama Pasien :");
        jLabel2.setName("jLabel2"); // NOI18N
        FormInfo.add(jLabel2);
        jLabel2.setBounds(0, 36, 85, 23);

        TNama.setText("-");
        TNama.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TNama.setName("TNama"); // NOI18N
        FormInfo.add(TNama);
        TNama.setBounds(91, 36, 195, 23);

        jLabel3.setText("J.K. / Umur :");
        jLabel3.setName("jLabel3"); // NOI18N
        FormInfo.add(jLabel3);
        jLabel3.setBounds(0, 62, 85, 23);

        TJkUmur.setText("-");
        TJkUmur.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TJkUmur.setName("TJkUmur"); // NOI18N
        FormInfo.add(TJkUmur);
        TJkUmur.setBounds(91, 62, 195, 23);

        jLabel4.setText("Tgl.Lahir :");
        jLabel4.setName("jLabel4"); // NOI18N
        FormInfo.add(jLabel4);
        jLabel4.setBounds(0, 88, 85, 23);

        TTglLahir.setText("-");
        TTglLahir.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TTglLahir.setName("TTglLahir"); // NOI18N
        FormInfo.add(TTglLahir);
        TTglLahir.setBounds(91, 88, 195, 23);

        jLabel5.setText("No.Peserta :");
        jLabel5.setName("jLabel5"); // NOI18N
        FormInfo.add(jLabel5);
        jLabel5.setBounds(0, 114, 85, 23);

        TNoPeserta.setText("-");
        TNoPeserta.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TNoPeserta.setName("TNoPeserta"); // NOI18N
        FormInfo.add(TNoPeserta);
        TNoPeserta.setBounds(91, 114, 195, 23);

        jLabel6.setText("No.Telp :");
        jLabel6.setName("jLabel6"); // NOI18N
        FormInfo.add(jLabel6);
        jLabel6.setBounds(0, 140, 85, 23);

        TNoTelp.setText("-");
        TNoTelp.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TNoTelp.setName("TNoTelp"); // NOI18N
        FormInfo.add(TNoTelp);
        TNoTelp.setBounds(91, 140, 195, 23);

        jLabel7.setText("Alamat :");
        jLabel7.setName("jLabel7"); // NOI18N
        FormInfo.add(jLabel7);
        jLabel7.setBounds(0, 166, 85, 23);

        TAlamat.setText("-");
        TAlamat.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TAlamat.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        TAlamat.setName("TAlamat"); // NOI18N
        FormInfo.add(TAlamat);
        TAlamat.setBounds(91, 170, 195, 54);

        jLabel10.setText("Diskon :");
        jLabel10.setToolTipText("Diskon Jenis Bayar");
        jLabel10.setName("jLabel10"); // NOI18N
        FormInfo.add(jLabel10);
        jLabel10.setBounds(0, 228, 85, 23);

        TDiskon.setForeground(new java.awt.Color(0, 100, 160));
        TDiskon.setText("-");
        TDiskon.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TDiskon.setName("TDiskon"); // NOI18N
        FormInfo.add(TDiskon);
        TDiskon.setBounds(91, 228, 195, 23);

        jSeparator1.setBackground(new java.awt.Color(239, 244, 234));
        jSeparator1.setForeground(new java.awt.Color(239, 244, 234));
        jSeparator1.setName("jSeparator1"); // NOI18N
        FormInfo.add(jSeparator1);
        jSeparator1.setBounds(0, 256, 290, 1);

        jLabel8.setText("Jenis Bayar :");
        jLabel8.setName("jLabel8"); // NOI18N
        FormInfo.add(jLabel8);
        jLabel8.setBounds(0, 264, 85, 23);

        TJenisBayar.setForeground(new java.awt.Color(0, 100, 160));
        TJenisBayar.setText("-");
        TJenisBayar.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TJenisBayar.setName("TJenisBayar"); // NOI18N
        FormInfo.add(TJenisBayar);
        TJenisBayar.setBounds(91, 264, 195, 23);

        jLabel9.setText("Perusahaan :");
        jLabel9.setName("jLabel9"); // NOI18N
        FormInfo.add(jLabel9);
        jLabel9.setBounds(0, 290, 85, 23);

        TPerusahaan.setForeground(new java.awt.Color(0, 100, 160));
        TPerusahaan.setText("-");
        TPerusahaan.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TPerusahaan.setName("TPerusahaan"); // NOI18N
        FormInfo.add(TPerusahaan);
        TPerusahaan.setBounds(91, 290, 195, 23);

        PanelTombol.setName("PanelTombol"); // NOI18N
        PanelTombol.setOpaque(false);
        PanelTombol.setLayout(new java.awt.GridLayout(0, 2, 4, 3));

        BtnUbahPenjab.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/47679_card_credit_payment_icon.png"))); // NOI18N
        BtnUbahPenjab.setText("Ubah Jenis Bayar");
        BtnUbahPenjab.setToolTipText("Ganti Jenis Bayar kunjungan ini");
        BtnUbahPenjab.setName("BtnUbahPenjab"); // NOI18N
        BtnUbahPenjab.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnUbahPenjabActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnUbahPenjab);

        BtnInfoPasien.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Edit-Male-User.png"))); // NOI18N
        BtnInfoPasien.setText("Ubah Info Pasien");
        BtnInfoPasien.setToolTipText("Ubah penanggung jawab, instansi, NIP/NRP, telp keluarga/wali, anak ke");
        BtnInfoPasien.setName("BtnInfoPasien"); // NOI18N
        BtnInfoPasien.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnInfoPasienActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnInfoPasien);

        BtnDiagnosa.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/6012901_diagnosis_document_medical_paper_records_icon.png"))); // NOI18N
        BtnDiagnosa.setText("Input Diagnosa");
        BtnDiagnosa.setToolTipText("Input diagnosa & prosedur kunjungan ini");
        BtnDiagnosa.setName("BtnDiagnosa"); // NOI18N
        BtnDiagnosa.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnDiagnosaActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnDiagnosa);

        BtnObat.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/5994864_capsule_drug_medicine_pill_tablet_icon.png"))); // NOI18N
        BtnObat.setText("Pemberian Obat");
        BtnObat.setToolTipText("Data Pemberian Obat");
        BtnObat.setName("BtnObat"); // NOI18N
        BtnObat.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnObatActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnObat);

        BtnRalan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/5947112_clinic_doctor_healthcare_hospital_medical_icon.png"))); // NOI18N
        BtnRalan.setText("Tindakan Ralan");
        BtnRalan.setToolTipText("Tagihan/Tindakan Rawat Jalan");
        BtnRalan.setName("BtnRalan"); // NOI18N
        BtnRalan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnRalanActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnRalan);

        BtnRanap.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/5983455_bed_hospital_medical_patient_icon.png"))); // NOI18N
        BtnRanap.setText("Tindakan Ranap");
        BtnRanap.setToolTipText("Tagihan/Tindakan Rawat Inap");
        BtnRanap.setName("BtnRanap"); // NOI18N
        BtnRanap.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnRanapActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnRanap);

        BtnLab.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/5898990_blood_clipboard_lab_report_test_icon.png"))); // NOI18N
        BtnLab.setText("Pemeriksaan Lab");
        BtnLab.setToolTipText("Data Pemeriksaan Lab");
        BtnLab.setName("BtnLab"); // NOI18N
        BtnLab.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnLabActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnLab);

        BtnRadiologi.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/1410153940_radiology.png"))); // NOI18N
        BtnRadiologi.setText("Radiologi");
        BtnRadiologi.setToolTipText("Data Pemeriksaan Radiologi");
        BtnRadiologi.setName("BtnRadiologi"); // NOI18N
        BtnRadiologi.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnRadiologiActionPerformed(evt);
            }
        });
        PanelTombol.add(BtnRadiologi);

        FormInfo.add(PanelTombol);
        PanelTombol.setBounds(0, 294, 290, 113);

        ScrollInfo.setViewportView(FormInfo);

        add(ScrollInfo, java.awt.BorderLayout.CENTER);
    }// </editor-fold>//GEN-END:initComponents

    private void BtnUbahPenjabActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnUbahPenjabActionPerformed
        if (ubahPenjab != null) ubahPenjab.run();
    }//GEN-LAST:event_BtnUbahPenjabActionPerformed

    private void BtnInfoPasienActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnInfoPasienActionPerformed
        if (noRawat.equals("")) {
            JOptionPane.showMessageDialog(null, "Maaf, Silahkan anda pilih dulu pasien...!!!");
            return;
        }
        DlgUbahInfoPasien dlg = new DlgUbahInfoPasien(null, false);
        dlg.setPasien(noRawat, () -> isi(noRawat));
        dlg.setLocationRelativeTo(SwingUtilities.getWindowAncestor(this)); // tengah jendela billing
        dlg.setVisible(true);
    }//GEN-LAST:event_BtnInfoPasienActionPerformed

    private void BtnDiagnosaActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnDiagnosaActionPerformed
        if (noRawat.equals("")) {
            JOptionPane.showMessageDialog(null, "Maaf, Silahkan anda pilih dulu pasien...!!!");
            return;
        }
        DlgDiagnosaPenyakit diagnosa = new DlgDiagnosaPenyakit(null, false);
        Window w = SwingUtilities.getWindowAncestor(this);
        if (w != null) {
            diagnosa.setSize(w.getWidth() - 20, w.getHeight() - 20);
            diagnosa.setLocationRelativeTo(w);
        }
        diagnosa.isCek();
        Date tgl1 = tglRegistrasi == null ? new Date() : tglRegistrasi;
        diagnosa.setNoRm(noRawat, tgl1, new Date(), status);
        diagnosa.setVisible(true);
    }//GEN-LAST:event_BtnDiagnosaActionPerformed

    private void BtnObatActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnObatActionPerformed
        jalankan(OBAT);
    }//GEN-LAST:event_BtnObatActionPerformed

    private void BtnRalanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnRalanActionPerformed
        jalankan(RALAN);
    }//GEN-LAST:event_BtnRalanActionPerformed

    private void BtnRanapActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnRanapActionPerformed
        jalankan(RANAP);
    }//GEN-LAST:event_BtnRanapActionPerformed

    private void BtnLabActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnLabActionPerformed
        jalankan(LAB);
    }//GEN-LAST:event_BtnLabActionPerformed

    private void BtnRadiologiActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnRadiologiActionPerformed
        jalankan(RADIOLOGI);
    }//GEN-LAST:event_BtnRadiologiActionPerformed


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnLab;
    private widget.Button BtnObat;
    private widget.Button BtnRadiologi;
    private widget.Button BtnRalan;
    private widget.Button BtnRanap;
    private widget.Button BtnDiagnosa;
    private widget.Button BtnInfoPasien;
    private widget.Button BtnUbahPenjab;
    private widget.PanelBiasa FormInfo;
    private javax.swing.JPanel PanelTombol;
    private widget.ScrollPane ScrollInfo;
    private widget.Label TAlamat;
    private widget.Label TDiskon;
    private widget.Label TJenisBayar;
    private widget.Label TJkUmur;
    private widget.Label TNama;
    private widget.Label TNoPeserta;
    private widget.Label TNoRM;
    private widget.Label TNoTelp;
    private widget.Label TPerusahaan;
    private widget.Label TTglLahir;
    private javax.swing.JSeparator jSeparator1;
    private widget.Label jLabel1;
    private widget.Label jLabel10;
    private widget.Label jLabel2;
    private widget.Label jLabel3;
    private widget.Label jLabel4;
    private widget.Label jLabel5;
    private widget.Label jLabel6;
    private widget.Label jLabel7;
    private widget.Label jLabel8;
    private widget.Label jLabel9;
    // End of variables declaration//GEN-END:variables
}
