package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * RSPK: nomor telepon keluarga (penanggung jawab) dan wali per pasien (tabel pasien_kontak),
 * diisi di data Pasien (DlgPasien); bersama data pasien lain (No.RM, nama, alamat, P.J., jenis bayar,
 * perusahaan, foto) ditampilkan di panel info bagian atas billing ralan & ranap.
 * Tabel dibuat otomatis bila belum ada; ikut terhapus / berganti No. RM bersama pasien.
 */
public final class KontakKeluarga {
    private static volatile Boolean aktif = null;

    private KontakKeluarga() {}

    public static final String DDL =
        "CREATE TABLE IF NOT EXISTS pasien_kontak ("+
        "no_rkm_medis varchar(15) NOT NULL,"+
        "telp_keluarga varchar(30) NOT NULL DEFAULT '',"+
        "telp_wali varchar(30) NOT NULL DEFAULT '',"+
        "PRIMARY KEY (no_rkm_medis),"+
        "CONSTRAINT pasien_kontak_ibfk_1 FOREIGN KEY (no_rkm_medis) REFERENCES pasien (no_rkm_medis) ON DELETE CASCADE ON UPDATE CASCADE"+
        ") ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci";

    public static boolean aktif() {
        if (aktif == null) {
            synchronized (KontakKeluarga.class) {
                if (aktif == null) {
                    boolean ok = false;
                    Connection c = koneksiDB.condb();
                    try (Statement st = c.createStatement()) {
                        st.execute(DDL);
                        ok = true;
                    } catch (Exception e) {
                        System.out.println("Notif Kontak Keluarga : gagal membuat tabel - " + e.getMessage());
                        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("select no_rkm_medis from pasien_kontak limit 1")) {
                            ok = true;
                        } catch (Exception e2) {
                            System.out.println("Notif Kontak Keluarga : tabel tidak tersedia - " + e2.getMessage());
                        }
                    }
                    aktif = ok;
                }
            }
        }
        return aktif;
    }

    /** {telp keluarga, telp wali} pasien; kosong bila belum diisi. */
    public static String[] ambilPasien(String noRm) {
        return baca("select telp_keluarga,telp_wali from pasien_kontak where no_rkm_medis=?", noRm);
    }

    /** {telp keluarga, telp wali} pasien dari no_rawat. */
    public static String[] ambilRawat(String noRawat) {
        return baca("select k.telp_keluarga,k.telp_wali from pasien_kontak k inner join reg_periksa r on r.no_rkm_medis=k.no_rkm_medis "
                + "where r.no_rawat=?", noRawat);
    }

    private static String[] baca(String sql, String kunci) {
        String[] hasil = {"", ""};
        if (kunci == null || kunci.trim().equals("") || !aktif()) return hasil;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            ps.setString(1, kunci);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    hasil[0] = rs.getString(1) == null ? "" : rs.getString(1);
                    hasil[1] = rs.getString(2) == null ? "" : rs.getString(2);
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Kontak Keluarga : " + e.getMessage());
        }
        return hasil;
    }

    /** Simpan / ganti nomor telepon pasien; keduanya kosong = baris dihapus. */
    public static void simpanPasien(String noRm, String telpKeluarga, String telpWali) {
        if (noRm == null || noRm.trim().equals("") || !aktif()) return;
        String kel = telpKeluarga == null ? "" : telpKeluarga.trim();
        String wali = telpWali == null ? "" : telpWali.trim();
        Connection c = koneksiDB.condb();
        try {
            if (kel.equals("") && wali.equals("")) {
                try (PreparedStatement ps = c.prepareStatement("delete from pasien_kontak where no_rkm_medis=?")) {
                    ps.setString(1, noRm);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement(
                        "insert into pasien_kontak (no_rkm_medis,telp_keluarga,telp_wali) values (?,?,?) "
                        + "on duplicate key update telp_keluarga=values(telp_keluarga),telp_wali=values(telp_wali)")) {
                    ps.setString(1, noRm);
                    ps.setString(2, kel);
                    ps.setString(3, wali);
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Kontak Keluarga : gagal simpan - " + e.getMessage());
        }
    }

    private static final int FOTO_L = 96, FOTO_T = 120, LEBAR_PANEL = 310;

    /**
     * Pasang panel informasi pasien di sisi kanan isi tab (Data Tagihan billing): foto pasien (bila ada) di atas,
     * lalu No.RM, nama, alamat, jenis bayar, perusahaan, P.J. dan telepon P.J./wali tersusun ke bawah.
     * Isi tab diganti wadah (isi di tengah, panel info di kanan); judul & urutan tab tetap.
     * @return label info yang diisi lewat tampil(label,noRawat) saat pasien dimuat
     */
    public static javax.swing.JLabel pasangInfo(javax.swing.JTabbedPane tab, javax.swing.JComponent isiTab) {
        java.awt.Color putih = java.awt.Color.WHITE;
        javax.swing.JLabel label = new javax.swing.JLabel(" ");
        label.setName("LblKontakKeluarga");
        label.setForeground(new java.awt.Color(50, 50, 50));
        label.setFont(new java.awt.Font("Tahoma", java.awt.Font.PLAIN, 11));
        label.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        label.setBorder(javax.swing.BorderFactory.createEmptyBorder(8, 0, 0, 0));
        javax.swing.JLabel foto = new javax.swing.JLabel();
        foto.setName("LblFotoPasien");
        foto.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        foto.setPreferredSize(new java.awt.Dimension(FOTO_L, FOTO_T));
        foto.setMaximumSize(new java.awt.Dimension(FOTO_L, FOTO_T));
        foto.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(200, 200, 200)));
        foto.setVisible(false);
        label.putClientProperty("foto", foto);
        javax.swing.JPanel atasFoto = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 0, 0));
        atasFoto.setBackground(putih);
        atasFoto.add(foto);
        javax.swing.JPanel panel = new javax.swing.JPanel(new java.awt.BorderLayout(0, 0));
        panel.setName("panelKontakKeluarga");
        panel.setBackground(putih);
        panel.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(0, 1, 0, 0, new java.awt.Color(215, 215, 215)),
                javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 8)));
        panel.add(atasFoto, java.awt.BorderLayout.NORTH);
        // isi bergulir: info pasien, tombol ubah telp (tepat di bawah Telp Wali), lalu kelengkapan berkas RME
        javax.swing.JLabel berkas = new javax.swing.JLabel(" ");
        berkas.setName("LblKelengkapanBerkas");
        berkas.setForeground(new java.awt.Color(50, 50, 50));
        berkas.setFont(new java.awt.Font("Tahoma", java.awt.Font.PLAIN, 11));
        berkas.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        label.putClientProperty("berkas", berkas);
        javax.swing.JPanel isi = new javax.swing.JPanel(new java.awt.GridBagLayout());
        isi.setBackground(putih);
        java.awt.GridBagConstraints g = new java.awt.GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1;
        g.fill = java.awt.GridBagConstraints.HORIZONTAL;
        g.anchor = java.awt.GridBagConstraints.NORTHWEST;
        javax.swing.JScrollPane gulir = new javax.swing.JScrollPane(isi, javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        gulir.setBorder(null);
        gulir.getViewport().setBackground(putih);
        gulir.getVerticalScrollBar().setUnitIncrement(16);
        panel.add(gulir, java.awt.BorderLayout.CENTER);
        widget.Button ubah = new widget.Button();
        ubah.setName("BtnUbahTelpWali");
        ubah.setText("Ubah Telp P.J. / Wali");
        ubah.setToolTipText("Ubah nomor telepon P.J. (keluarga) dan wali pasien");
        ubah.setIcon(new javax.swing.ImageIcon(KontakKeluarga.class.getResource("/picture/EDIT2.png")));
        ubah.setPreferredSize(new java.awt.Dimension(100, 30));
        ubah.setEnabled(false);
        ubah.addActionListener(ev -> ubahTelp(label));
        label.putClientProperty("tombol", ubah);
        g.gridy = 0;
        isi.add(label, g);
        g.gridy = 1;
        g.insets = new java.awt.Insets(8, 0, 0, 0);
        isi.add(ubah, g);
        g.gridy = 2;
        g.insets = new java.awt.Insets(12, 0, 0, 0);
        isi.add(berkas, g);
        g.gridy = 3;
        g.weighty = 1;
        g.fill = java.awt.GridBagConstraints.BOTH;
        javax.swing.JPanel sisa = new javax.swing.JPanel();
        sisa.setOpaque(false);
        isi.add(sisa, g);
        panel.setPreferredSize(new java.awt.Dimension(LEBAR_PANEL, 100));
        int i = tab.indexOfComponent(isiTab);
        javax.swing.JPanel wadah = new javax.swing.JPanel(new java.awt.BorderLayout(0, 0));
        wadah.setName("wadahInfoPasien");
        wadah.setBackground(putih);
        if (i >= 0) tab.setComponentAt(i, wadah);
        wadah.add(isiTab, java.awt.BorderLayout.CENTER);
        isiTab.setVisible(true); // JTabbedPane.setComponentAt menyembunyikan komponen lama; tampilkan lagi di dalam wadah
        wadah.add(panel, java.awt.BorderLayout.EAST);
        return label;
    }

    /** Data panel info pasien, dibaca di background. */
    private static final class DataInfo {
        String noRm = "", nama = "", alamat = "", pj = "", hubungan = "", jenisBayar = "", perusahaan = "", anakKe = null, gambar = "";
        String[] telp = {"", ""};
        java.awt.image.BufferedImage foto = null;
        KelengkapanBerkasRME.Hasil berkas = null;
        boolean berkasDicek = false;
    }

    /**
     * Isi panel info billing untuk no_rawat. Query & unduh foto berjalan di background
     * (latensi DB), hasilnya dipasang di EDT; pemanggilan yang lebih baru menang.
     */
    public static void tampil(final javax.swing.JLabel label, final String noRawat) {
        if (label == null) return;
        final Object giliran = new Object();
        label.putClientProperty("giliran", giliran);
        label.putClientProperty("norawat", noRawat);
        if (noRawat == null || noRawat.trim().equals("")) {
            pasang(label, null);
            return;
        }
        new javax.swing.SwingWorker<DataInfo, Void>() {
            @Override protected DataInfo doInBackground() {
                DataInfo d = baca(noRawat);
                if (d != null) d.foto = unduhFoto(d.gambar);
                return d;
            }
            @Override protected void done() {
                if (label.getClientProperty("giliran") != giliran) return;
                try {
                    pasang(label, get());
                } catch (Exception e) {
                    System.out.println("Notif Info Pasien : " + e.getMessage());
                }
            }
        }.execute();
    }

    private static DataInfo baca(String noRawat) {
        DataInfo d = null;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select r.no_rkm_medis,p.nm_pasien,concat_ws(', ',nullif(p.alamat,''),nullif(nullif(kel.nm_kel,'-'),''),nullif(nullif(kec.nm_kec,'-'),''),nullif(nullif(kab.nm_kab,'-'),'')) as alamat,"
                + "r.p_jawab,r.hubunganpj,pj.png_jawab,pp.nama_perusahaan,ifnull(foto.gambar,'') as gambar from reg_periksa r "
                + "inner join pasien p on p.no_rkm_medis=r.no_rkm_medis left join kelurahan kel on kel.kd_kel=p.kd_kel "
                + "left join kecamatan kec on kec.kd_kec=p.kd_kec left join kabupaten kab on kab.kd_kab=p.kd_kab "
                + "left join penjab pj on pj.kd_pj=r.kd_pj left join perusahaan_pasien pp on pp.kode_perusahaan=p.perusahaan_pasien "
                + "left join personal_pasien foto on foto.no_rkm_medis=p.no_rkm_medis where r.no_rawat=?")) {
            ps.setString(1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    d = new DataInfo();
                    d.noRm = isi(rs.getString(1));
                    d.nama = isi(rs.getString(2));
                    d.alamat = isi(rs.getString(3));
                    d.pj = isi(rs.getString(4));
                    d.hubungan = isi(rs.getString(5));
                    d.jenisBayar = isi(rs.getString(6));
                    d.perusahaan = isi(rs.getString(7));
                    d.gambar = isi(rs.getString(8));
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Info Pasien : " + e.getMessage());
        }
        if (d != null) {
            d.telp = ambilPasien(d.noRm);
            d.anakKe = PasienPerusahaan.ambil(d.noRm);
            d.berkas = KelengkapanBerkasRME.cek(noRawat);
            d.berkasDicek = true;
        }
        return d;
    }

    private static String isi(String s) {
        return s == null ? "" : s.trim();
    }

    /** Foto dari folder photopasien di server web (sama dengan data Pasien); null bila tidak ada / gagal. */
    private static java.awt.image.BufferedImage unduhFoto(String gambar) {
        if (gambar == null || gambar.equals("") || gambar.equals("-")) return null;
        try {
            java.net.URLConnection c = new java.net.URL("http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB() + "/"
                    + koneksiDB.HYBRIDWEB() + "/photopasien/" + gambar.replace(" ", "%20")).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(5000);
            java.awt.image.BufferedImage asli;
            try (java.io.InputStream in = c.getInputStream()) {
                asli = javax.imageio.ImageIO.read(in);
            }
            if (asli == null) return null;
            double skala = Math.min((double) (FOTO_L - 2) / asli.getWidth(), (double) (FOTO_T - 2) / asli.getHeight());
            int l = Math.max(1, (int) Math.round(asli.getWidth() * skala)), t = Math.max(1, (int) Math.round(asli.getHeight() * skala));
            java.awt.image.BufferedImage kecil = new java.awt.image.BufferedImage(l, t, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = kecil.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(asli, 0, 0, l, t, null);
            g.dispose();
            return kecil;
        } catch (Exception e) {
            System.out.println("Notif Info Pasien : foto tidak bisa dimuat - " + e.getMessage());
            return null;
        }
    }

    private static String h(String s) {
        if (s == null || s.equals("")) return "-";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * Tombol di panel info billing: popup (pola WindowInput Khanza, widget.*) untuk ubah telp P.J. (keluarga)
     * & wali pasien yang sedang tampil; muncul di tengah jendela billing.
     */
    private static void ubahTelp(final javax.swing.JLabel label) {
        Object rm = label.getClientProperty("norm");
        if (rm == null || rm.toString().equals("")) {
            javax.swing.JOptionPane.showMessageDialog(null, "Maaf, silahkan pilih pasien terlebih dahulu...!!!");
            return;
        }
        final String noRm = rm.toString();
        Object nm = label.getClientProperty("nama");
        String[] lama = ambilPasien(noRm);
        java.awt.Window induk = javax.swing.SwingUtilities.getWindowAncestor(label);
        final javax.swing.JDialog dlg = new javax.swing.JDialog(induk, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dlg.setName("WindowUbahTelp");
        dlg.setUndecorated(true);
        dlg.setResizable(false);
        dlg.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);

        widget.InternalFrame frame = new widget.InternalFrame();
        frame.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)),
                "::[ Ubah Telp P.J. / Wali ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION,
                new java.awt.Font("Tahoma", 0, 11), new java.awt.Color(50, 50, 50)));
        frame.setLayout(null);

        widget.Label lRm = new widget.Label();
        lRm.setText("Pasien :");
        frame.add(lRm);
        lRm.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 4));
        lRm.setBounds(0, 25, 140, 23);
        widget.TextBox pasien = new widget.TextBox();
        pasien.setEditable(false);
        pasien.setText(noRm + (nm == null || nm.toString().equals("") ? "" : " - " + nm));
        frame.add(pasien);
        pasien.setBounds(144, 25, 240, 23);

        widget.Label lKel = new widget.Label();
        lKel.setText("Telp P.J. (Keluarga) :");
        frame.add(lKel);
        lKel.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 4));
        lKel.setBounds(0, 55, 140, 23);
        final widget.TextBox kel = new widget.TextBox();
        kel.setDocument(new batasInput((byte) 30).getKata(kel));
        kel.setText(lama[0]);
        frame.add(kel);
        kel.setBounds(144, 55, 240, 23);

        widget.Label lWali = new widget.Label();
        lWali.setText("Telp Wali :");
        frame.add(lWali);
        lWali.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 0, 4));
        lWali.setBounds(0, 85, 140, 23);
        final widget.TextBox wali = new widget.TextBox();
        wali.setDocument(new batasInput((byte) 30).getKata(wali));
        wali.setText(lama[1]);
        frame.add(wali);
        wali.setBounds(144, 85, 240, 23);

        final widget.Button simpan = new widget.Button();
        simpan.setIcon(new javax.swing.ImageIcon(KontakKeluarga.class.getResource("/picture/save-16x16.png")));
        simpan.setMnemonic('S');
        simpan.setText("Simpan");
        simpan.setToolTipText("Alt+S");
        frame.add(simpan);
        simpan.setBounds(144, 122, 100, 30);

        final widget.Button tutup = new widget.Button();
        tutup.setIcon(new javax.swing.ImageIcon(KontakKeluarga.class.getResource("/picture/cross.png")));
        tutup.setMnemonic('T');
        tutup.setText("Tutup");
        tutup.setToolTipText("Alt+T / Esc");
        frame.add(tutup);
        tutup.setBounds(284, 122, 100, 30);

        simpan.addActionListener(ev -> {
            simpanPasien(noRm, kel.getText(), wali.getText());
            dlg.dispose();
            Object nr = label.getClientProperty("norawat");
            tampil(label, nr == null ? "" : nr.toString());
        });
        tutup.addActionListener(ev -> dlg.dispose());
        // Enter pindah ke isian berikutnya, Esc menutup
        kel.addActionListener(ev -> wali.requestFocusInWindow());
        wali.addActionListener(ev -> simpan.requestFocusInWindow());
        dlg.getRootPane().setDefaultButton(null);
        dlg.getRootPane().registerKeyboardAction(ev -> dlg.dispose(),
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        simpan.addKeyListener(new java.awt.event.KeyAdapter() {
            @Override public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ENTER || e.getKeyCode() == java.awt.event.KeyEvent.VK_SPACE) simpan.doClick();
            }
        });

        dlg.getContentPane().add(frame, java.awt.BorderLayout.CENTER);
        dlg.setSize(410, 170);
        dlg.setLocationRelativeTo(induk);
        javax.swing.SwingUtilities.invokeLater(() -> {
            wali.requestFocusInWindow();
            wali.selectAll();
        });
        dlg.setVisible(true);
    }

    /** Pasang data ke panel (di EDT). */
    private static void pasang(javax.swing.JLabel label, DataInfo d) {
        javax.swing.JLabel foto = (javax.swing.JLabel) label.getClientProperty("foto");
        label.putClientProperty("norm", d == null ? "" : d.noRm);
        label.putClientProperty("nama", d == null ? "" : d.nama);
        Object tombol = label.getClientProperty("tombol");
        if (tombol instanceof javax.swing.JComponent) ((javax.swing.JComponent) tombol).setEnabled(d != null);
        Object lb = label.getClientProperty("berkas");
        if (lb instanceof javax.swing.JLabel) ((javax.swing.JLabel) lb).setText(d == null ? " " : teksBerkas(d));
        if (d == null) {
            label.setText(" ");
            if (foto != null) { foto.setIcon(null); foto.setVisible(false); }
        } else {
            String b = "<span style='color:#962020;font-weight:bold'>", e = "</span>";
            String pj = h(d.pj) + (d.hubungan.equals("") || d.hubungan.equals("-") ? "" : " (" + h(d.hubungan) + ")");
            String perusahaan = h(d.perusahaan);
            String tanggungan = d.anakKe == null ? "-" : (d.anakKe.equals("") ? "Ya (bukan anak)" : h(d.anakKe));
            int lebar = LEBAR_PANEL - 50; // sisakan ruang scrollbar vertikal
            StringBuilder s = new StringBuilder("<html><table width='" + lebar + "' cellpadding='0' cellspacing='0'>");
            s.append("<tr><td width='" + lebar + "' style='font-size:12pt;padding-bottom:4px'>").append(b).append(h(d.nama)).append(e).append("</td></tr>");
            String[][] isi = {
                {"No.RM", b + h(d.noRm) + e},
                {"Alamat", h(d.alamat)},
                {"Jenis Bayar", b + h(d.jenisBayar) + e},
                {"Perusahaan", b + perusahaan + e},
                {"Tanggungan Anak Ke", b + tanggungan + e},
                {"Penanggung Jawab", b + pj + e},
                {"Telp P.J. (Keluarga)", b + h(d.telp[0]) + e},
                {"Telp Wali", b + h(d.telp[1]) + e}
            };
            for (String[] r : isi) {
                s.append("<tr><td width='" + lebar + "' style='color:#7a7a7a;padding-top:5px'>").append(r[0]).append("</td></tr>")
                 .append("<tr><td width='" + lebar + "'>").append(r[1]).append("</td></tr>");
            }
            label.setText(s.append("</table></html>").toString());
            if (foto != null) {
                foto.setIcon(d.foto == null ? null : new javax.swing.ImageIcon(d.foto));
                foto.setVisible(d.foto != null);
            }
        }
        if (label.getParent() != null) {
            label.getParent().revalidate();
            label.getParent().repaint();
        }
    }

    /** Kelengkapan berkas RME: ringkasan wajib lengkap + daftar berkas dengan penanda warna. */
    private static String teksBerkas(DataInfo d) {
        return KelengkapanBerkasRME.html(d.berkas, d.berkasDicek, LEBAR_PANEL - 50, null); // sisakan ruang scrollbar vertikal
    }

    /** Teks info untuk billing, mis. "P.J. : BUDI (ANAK)  |  Telp Keluarga : 0812...  |  Telp Wali : -". */
    public static String info(String noRawat) {
        if (noRawat == null || noRawat.trim().equals("")) return "";
        String pj = "", hubungan = "";
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement("select p_jawab,hubunganpj from reg_periksa where no_rawat=?")) {
            ps.setString(1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    pj = rs.getString(1) == null ? "" : rs.getString(1).trim();
                    hubungan = rs.getString(2) == null ? "" : rs.getString(2).trim();
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Kontak Keluarga : " + e.getMessage());
        }
        String[] telp = ambilRawat(noRawat);
        return "P.J. : " + (pj.equals("") ? "-" : pj + (hubungan.equals("") || hubungan.equals("-") ? "" : " (" + hubungan + ")"))
                + "    |    Telp Keluarga : " + (telp[0].equals("") ? "-" : telp[0])
                + "    |    Telp Wali : " + (telp[1].equals("") ? "-" : telp[1]);
    }
}
