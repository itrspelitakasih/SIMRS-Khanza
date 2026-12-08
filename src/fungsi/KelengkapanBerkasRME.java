package fungsi;

import bridging.TarikBerkasBPJS;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/**
 * RSPK: kelengkapan berkas RME satu kunjungan untuk panel info billing (ralan & ranap) dan panel kanan
 * daftar pasien Rawat Jalan (Kasir Ralan) / Rawat Inap (Kamar Inap).
 * Daftar berkas & cara cek "ada" sama dengan Tarik Berkas Klaim BPJS. Satu query (latensi DB).
 * Status per berkas: ADA, BELUM (wajib tapi belum ada), TIDAK (tidak diperlukan untuk kunjungan ini).
 * Wajib: Resume, CPPT, Rincian Biaya selalu; SEP bila jenis bayar BPJS; Triase & Asesmen IGD bila
 * masuk lewat UGD; Lab / Radiologi bila ada permintaan; Laporan Operasi bila ada tindakan operasi.
 */
public final class KelengkapanBerkasRME {
    private KelengkapanBerkasRME() {}

    public static final int ADA = 1, BELUM = 2, TIDAK = 3;
    private static final int LEBAR_PANEL = 270;

    public static final class Hasil {
        public final List<String> judul = new ArrayList<>();
        public final List<Integer> status = new ArrayList<>();
        public int ada, wajib, wajibAda;
        public String noRawat = "", noRm = "", nama = "";
    }

    /** Semua jenis berkas (ralan + ranap) tanpa dobel, urutan tetap: dasar kolom sqlKolom(). */
    public static List<TarikBerkasBPJS.Berkas> semuaBerkas() {
        List<TarikBerkasBPJS.Berkas> semua = new ArrayList<>();
        for (TarikBerkasBPJS.Berkas b : TarikBerkasBPJS.daftar(false)) if (!semua.contains(b)) semua.add(b);
        for (TarikBerkasBPJS.Berkas b : TarikBerkasBPJS.daftar(true)) if (!semua.contains(b)) semua.add(b);
        return semua;
    }

    /**
     * Kolom select untuk satu kunjungan (alias r = reg_periksa, pj = penjab): 5 penanda (bpjs, ugd, permintaan lab,
     * permintaan radiologi, operasi) lalu status ada tiap berkas semuaBerkas(). Dibaca lagi dengan hitung().
     */
    public static String sqlKolom() {
        StringBuilder sql = new StringBuilder();
        sql.append("(pj.png_jawab like '%BPJS%' or exists(select 1 from bridging_sep s where s.no_rawat=r.no_rawat)),");
        sql.append("r.kd_poli in ('UGD','UGD-K','IGDK'),");
        sql.append("exists(select 1 from permintaan_lab x where x.no_rawat=r.no_rawat),");
        sql.append("exists(select 1 from permintaan_radiologi x where x.no_rawat=r.no_rawat),");
        sql.append("exists(select 1 from operasi x where x.no_rawat=r.no_rawat)");
        for (TarikBerkasBPJS.Berkas b : semuaBerkas()) sql.append(",").append(b.sqlAda);
        return sql.toString();
    }

    /** Hitung kelengkapan dari baris hasil sqlKolom() yang dimulai di kolom awal; urutan berkas = TarikBerkasBPJS.daftar(ranap). */
    public static Hasil hitung(ResultSet rs, int awal, boolean ranap) throws java.sql.SQLException {
        List<TarikBerkasBPJS.Berkas> semua = semuaBerkas();
        boolean bpjs = rs.getBoolean(awal), ugd = rs.getBoolean(awal + 1), mintaLab = rs.getBoolean(awal + 2),
                mintaRad = rs.getBoolean(awal + 3), operasi = rs.getBoolean(awal + 4);
        Hasil h = new Hasil();
        for (TarikBerkasBPJS.Berkas b : TarikBerkasBPJS.daftar(ranap)) {
            boolean ada = rs.getBoolean(awal + 5 + semua.indexOf(b));
            boolean wajib;
            switch (b.kode) {
                case "SEP": wajib = bpjs; break;
                case "TRIASE": case "ASESMEN": wajib = ugd; break;
                case "RESUME_RJ": case "RESUME_RI": case "CPPT_RJ": case "CPPT_RI": case "BILLING": wajib = true; break;
                case "LAB": wajib = mintaLab; break;
                case "RAD": wajib = mintaRad; break;
                case "OPERASI": wajib = operasi; break;
                default: wajib = false;
            }
            h.judul.add(b.judul);
            h.status.add(ada ? ADA : (wajib ? BELUM : TIDAK));
            if (ada) h.ada++;
            if (wajib) { h.wajib++; if (ada) h.wajibAda++; }
        }
        return h;
    }

    /** null bila gagal dicek (tabel tidak tersedia, dsb.). */
    public static Hasil cek(String noRawat) {
        if (noRawat == null || noRawat.trim().isEmpty()) return null;
        String sql = "select r.status_lanjut,r.no_rkm_medis,(select p.nm_pasien from pasien p where p.no_rkm_medis=r.no_rkm_medis)," + sqlKolom() +
            " from reg_periksa r left join penjab pj on pj.kd_pj=r.kd_pj where r.no_rawat=?";
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            ps.setString(1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Hasil h = hitung(rs, 4, "Ranap".equalsIgnoreCase(rs.getString(1)));
                h.noRawat = noRawat;
                h.noRm = rs.getString(2) == null ? "" : rs.getString(2);
                h.nama = rs.getString(3) == null ? "" : rs.getString(3);
                return h;
            }
        } catch (Exception e) {
            System.out.println("Notif Kelengkapan Berkas RME : " + e.getMessage());
            return null;
        }
    }

    /**
     * HTML kelengkapan berkas: judul, ringkasan wajib lengkap, daftar berkas dengan penanda warna.
     * @param dicek false = masih dimuat; true dengan h null = gagal dicek
     * @param subjudul baris di bawah judul (mis. nama pasien), null = tanpa
     */
    public static String html(Hasil h, boolean dicek, int lebar, String subjudul) {
        StringBuilder s = new StringBuilder("<html><table width='" + lebar + "' cellpadding='0' cellspacing='0'>");
        s.append("<tr><td colspan='3' style='font-weight:bold;padding-bottom:2px;border-bottom:1px solid #d7d7d7'>Kelengkapan Berkas RME</td></tr>");
        if (subjudul != null) {
            s.append("<tr><td colspan='3' width='").append(lebar).append("' style='padding-top:4px;color:#962020;font-weight:bold'>").append(subjudul).append("</td></tr>");
        }
        if (h == null) {
            s.append("<tr><td colspan='3' style='color:#7a7a7a;padding-top:5px'>")
             .append(dicek ? "Kelengkapan berkas tidak bisa dicek" : "Memuat...").append("</td></tr>");
            return s.append("</table></html>").toString();
        }
        boolean lengkap = h.wajibAda == h.wajib;
        s.append("<tr><td colspan='3' style='padding-top:4px;padding-bottom:3px;color:").append(lengkap ? "#1e8c3c" : "#c80000").append(";font-weight:bold'>")
         .append(lengkap ? "Berkas wajib lengkap" : "Berkas wajib belum lengkap").append(" (").append(h.wajibAda).append("/").append(h.wajib).append(")</td></tr>");
        for (int i = 0; i < h.judul.size(); i++) {
            int st = h.status.get(i);
            String warna = st == ADA ? "#1e8c3c" : (st == BELUM ? "#c80000" : "#b4b4b4");
            String ket = st == ADA ? "Ada" : (st == BELUM ? "Belum" : "-");
            s.append("<tr><td width='14' style='color:").append(warna).append("'>&#9632;</td>")
             .append("<td width='").append(lebar - 54).append("' style='padding-top:1px;color:").append(st == TIDAK ? "#9a9a9a" : "#323232").append("'>").append(esc(h.judul.get(i))).append("</td>")
             .append("<td width='40' align='right' style='color:").append(warna).append(";font-weight:bold'>").append(ket).append("</td></tr>");
        }
        s.append("<tr><td colspan='3' style='color:#9a9a9a;font-size:9px;padding-top:4px'>- = tidak diperlukan untuk kunjungan ini</td></tr>");
        return s.append("</table></html>").toString();
    }

    private static String esc(String s) {
        if (s == null || s.equals("")) return "-";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * Pasang panel kelengkapan berkas di sisi kanan daftar pasien. Komponen tengah (tabel / tab tabel) dibungkus
     * wadah: tengah di CENTER, panel di EAST. Isi panel mengikuti baris terpilih tiap tabel (kolom no_rawat
     * per tabel), dimuat di background setelah jeda singkat agar geser baris dengan panah tidak memicu banyak query.
     */
    public static void pasangPanelDaftar(javax.swing.JComponent tengah, javax.swing.JTable[] tabel, int[] kolomNoRawat) {
        java.awt.Container induk = tengah.getParent();
        if (induk == null) return;
        java.awt.Color putih = java.awt.Color.WHITE;
        final javax.swing.JLabel label = new javax.swing.JLabel(html(null, true, LEBAR_PANEL - 50, null).replace("Kelengkapan berkas tidak bisa dicek", "Pilih pasien pada daftar"));
        label.setName("LblKelengkapanBerkas");
        label.setForeground(new java.awt.Color(50, 50, 50));
        label.setFont(new java.awt.Font("Tahoma", java.awt.Font.PLAIN, 11));
        label.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        javax.swing.JPanel isi = new javax.swing.JPanel(new java.awt.BorderLayout());
        isi.setBackground(putih);
        isi.add(label, java.awt.BorderLayout.NORTH);
        javax.swing.JScrollPane gulir = new javax.swing.JScrollPane(isi, javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        gulir.setBorder(null);
        gulir.getViewport().setBackground(putih);
        gulir.getVerticalScrollBar().setUnitIncrement(16);
        javax.swing.JPanel panel = new javax.swing.JPanel(new java.awt.BorderLayout());
        panel.setName("panelKelengkapanBerkas");
        panel.setBackground(putih);
        panel.setBorder(javax.swing.BorderFactory.createCompoundBorder(
                javax.swing.BorderFactory.createMatteBorder(1, 1, 1, 1, new java.awt.Color(215, 215, 215)),
                javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 8)));
        panel.setPreferredSize(new java.awt.Dimension(LEBAR_PANEL, 100));
        panel.add(gulir, java.awt.BorderLayout.CENTER);

        Object posisi = null;
        if (induk.getLayout() instanceof java.awt.BorderLayout) {
            posisi = ((java.awt.BorderLayout) induk.getLayout()).getConstraints(tengah);
        }
        induk.remove(tengah);
        javax.swing.JPanel wadah = new javax.swing.JPanel(new java.awt.BorderLayout(0, 0));
        wadah.setName("wadahKelengkapanBerkas");
        wadah.setOpaque(false);
        // RSPK: panel bisa disembunyikan/ditampilkan lewat strip tipis di kirinya (default tampil).
        // Saat disembunyikan isi panel tidak dimuat (tidak ada query); saat ditampilkan lagi dimuat untuk baris terpilih.
        final TombolSisi tombol = new TombolSisi();
        javax.swing.JPanel sisi = new javax.swing.JPanel(new java.awt.BorderLayout(0, 0));
        sisi.setName("sisiKelengkapanBerkas");
        sisi.setOpaque(false);
        sisi.add(tombol, java.awt.BorderLayout.WEST);
        sisi.add(panel, java.awt.BorderLayout.CENTER);
        wadah.add(tengah, java.awt.BorderLayout.CENTER);
        wadah.add(sisi, java.awt.BorderLayout.EAST);
        induk.add(wadah, posisi == null ? java.awt.BorderLayout.CENTER : posisi);

        final javax.swing.JTable[] sumber = {null};
        final javax.swing.Timer jeda = new javax.swing.Timer(300, ev -> {
            if (panel.isVisible()) muatPanel(label, sumber[0], tabel, kolomNoRawat);
        });
        jeda.setRepeats(false);
        for (final javax.swing.JTable t : tabel) {
            t.getSelectionModel().addListSelectionListener(ev -> {
                if (ev.getValueIsAdjusting()) return;
                sumber[0] = t;
                jeda.restart();
            });
        }
        tombol.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                boolean tampil = !panel.isVisible();
                panel.setVisible(tampil);
                tombol.setTampil(tampil);
                wadah.revalidate();
                wadah.repaint();
                if (tampil) jeda.restart();
            }
        });
    }

    /** Strip tipis di kiri panel: panah sembunyikan/tampilkan, teks tegak "Kelengkapan Berkas RME" saat panel tersembunyi. */
    private static final class TombolSisi extends javax.swing.JComponent {
        private boolean tampil = true;
        private boolean diatas = false;

        TombolSisi() {
            setPreferredSize(new java.awt.Dimension(16, 100));
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setFont(new java.awt.Font("Tahoma", java.awt.Font.BOLD, 11));
            setTampil(true);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseEntered(java.awt.event.MouseEvent e) { diatas = true; repaint(); }
                @Override public void mouseExited(java.awt.event.MouseEvent e) { diatas = false; repaint(); }
            });
        }

        void setTampil(boolean t) {
            tampil = t;
            setPreferredSize(new java.awt.Dimension(t ? 16 : 22, 100));
            setToolTipText(t ? "Sembunyikan Kelengkapan Berkas RME" : "Tampilkan Kelengkapan Berkas RME");
            revalidate();
            repaint();
        }

        @Override protected void paintComponent(java.awt.Graphics g0) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            g.setColor(diatas ? new java.awt.Color(214, 234, 250) : new java.awt.Color(238, 242, 246));
            g.fillRect(0, 0, w, h);
            g.setColor(new java.awt.Color(215, 215, 215));
            g.drawRect(0, 0, w - 1, h - 1);
            // panah: ▶ (sembunyikan ke kanan) saat tampil, ◀ (tampilkan) saat tersembunyi
            g.setColor(new java.awt.Color(40, 110, 180));
            int cx = w / 2, cy = 16;
            java.awt.Polygon p = new java.awt.Polygon();
            if (tampil) { p.addPoint(cx - 3, cy - 5); p.addPoint(cx + 3, cy); p.addPoint(cx - 3, cy + 5); }
            else        { p.addPoint(cx + 3, cy - 5); p.addPoint(cx - 3, cy); p.addPoint(cx + 3, cy + 5); }
            g.fillPolygon(p);
            if (!tampil) {
                String teks = "Kelengkapan Berkas RME";
                java.awt.FontMetrics fm = g.getFontMetrics();
                g.setColor(new java.awt.Color(50, 50, 50));
                g.translate(cx + fm.getAscent() / 2 - 1, 32 + fm.stringWidth(teks));
                g.rotate(-Math.PI / 2);
                g.drawString(teks, 0, 0);
            }
            g.dispose();
        }
    }

    private static void muatPanel(final javax.swing.JLabel label, javax.swing.JTable t, javax.swing.JTable[] tabel, int[] kolom) {
        if (t == null) return;
        String noRawat = "";
        int baris = t.getSelectedRow();
        for (int i = 0; i < tabel.length; i++) {
            if (tabel[i] == t && baris >= 0 && kolom[i] < t.getColumnCount()) {
                Object v = t.getValueAt(baris, kolom[i]);
                noRawat = v == null ? "" : v.toString().trim();
            }
        }
        final Object giliran = new Object();
        label.putClientProperty("giliran", giliran);
        if (noRawat.equals("") || noRawat.equals("-")) return; // baris kosong / daftar dimuat ulang: biarkan isi terakhir
        final String nr = noRawat;
        label.setText(html(null, false, LEBAR_PANEL - 50, esc(nr)));
        new javax.swing.SwingWorker<Hasil, Void>() {
            @Override protected Hasil doInBackground() { return cek(nr); }
            @Override protected void done() {
                if (label.getClientProperty("giliran") != giliran) return;
                Hasil h = null;
                try { h = get(); } catch (Exception e) { System.out.println("Notif Kelengkapan Berkas RME : " + e.getMessage()); }
                String sub = h == null ? esc(nr) : esc(h.nama) + "<br><span style='font-weight:normal;color:#7a7a7a'>" + esc(h.noRm) + " &middot; " + esc(nr) + "</span>";
                label.setText(html(h, true, LEBAR_PANEL - 50, sub));
            }
        }.execute();
    }
}
