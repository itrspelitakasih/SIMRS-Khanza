/*
 * RSPK: panel informasi obat terpilih di samping tabel obat (Peresepan Dokter & Input Obat):
 * kode & nama obat, stok depo, stok semua lokasi, dan daftar batch (No.Batch, tanggal ED, sisa).
 * Bila batch obat aktif (AKTIFKANBATCHOBAT=yes) sisa = stok per batch di depo (gudangbarang).
 * Bila tidak aktif, data_batch.sisa tidak pernah berkurang, sehingga sisa per batch diperkirakan
 * secara FIFO: stok semua lokasi dibagikan ke penerimaan terbaru lebih dulu.
 * Data dimuat di latar belakang (latensi DB), aman dipanggil dari EDT setiap kali baris berganti.
 */

package inventory;

import fungsi.WarnaTable;
import fungsi.koneksiDB;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

public class PanelInfoBatchObat extends widget.PanelBiasa {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TGL = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DecimalFormat ANGKA = new DecimalFormat("#,##0.##");
    private static final Color ABU = new Color(120, 120, 120), MERAH = new Color(200, 0, 0), ORANYE = new Color(215, 110, 0);

    private final widget.Label LKode = nilai(), LStokDepo = nilai(), LStokSemua = nilai();
    private final widget.Label JStokDepo = judul("Stok Depo");
    private final widget.TextArea LNama = new widget.TextArea();
    private final widget.Label LBatch = new widget.Label(), LCatatan = new widget.Label();
    private final widget.ScrollPane scroll = new widget.ScrollPane();
    private final widget.Table tbBatch = new widget.Table();
    private final DefaultTableModel model;
    private String terakhir = "";
    private int token = 0;

    public PanelInfoBatchObat() {
        setLayout(new BorderLayout(0, 4));
        setBackground(new Color(255, 255, 255));
        setBorder(javax.swing.BorderFactory.createCompoundBorder(
            javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new Color(230, 235, 225)),
                "Info Obat", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION,
                new Font("Tahoma", 0, 11), new Color(50, 50, 50)),
            javax.swing.BorderFactory.createEmptyBorder(2, 4, 4, 4)));

        // identitas obat: label : nilai
        widget.PanelBiasa atas = new widget.PanelBiasa();
        atas.setBackground(getBackground());
        atas.setLayout(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.anchor = GridBagConstraints.NORTHWEST;
        g.insets = new Insets(1, 0, 1, 4);
        String[] jdl = {"Kode Obat", "Nama Obat", null, "Semua Lokasi"};
        LNama.setColumns(12);
        LNama.setEditable(false);
        LNama.setFocusable(false);
        LNama.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 0, 1, 0));
        LNama.setFont(new Font("Tahoma", Font.BOLD, 11));
        java.awt.Component[] isi = {LKode, LNama, LStokDepo, LStokSemua};
        for (int i = 0; i < isi.length; i++) {
            g.gridy = i;
            g.gridx = 0; g.weightx = 0; g.fill = GridBagConstraints.NONE;
            atas.add(jdl[i] == null ? JStokDepo : judul(jdl[i]), g);
            g.gridx = 1;
            atas.add(judul(":"), g);
            g.gridx = 2; g.weightx = 1; g.fill = GridBagConstraints.HORIZONTAL;
            atas.add(isi[i], g);
        }
        LStokDepo.setFont(LStokDepo.getFont().deriveFont(Font.BOLD));
        g.gridy = isi.length; g.gridx = 0; g.gridwidth = 3; g.insets = new Insets(8, 0, 0, 0);
        LBatch.setText("Batch & Tanggal ED");
        LBatch.setFont(new Font("Tahoma", Font.BOLD, 11));
        LBatch.setHorizontalAlignment(SwingConstants.LEFT);
        atas.add(LBatch, g);
        add(atas, BorderLayout.PAGE_START);

        model = new DefaultTableModel(null, new String[]{"No.Batch", "Tgl.ED", "Sisa"}) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        tbBatch.setModel(model);
        tbBatch.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        tbBatch.getColumnModel().getColumn(0).setPreferredWidth(100);
        tbBatch.getColumnModel().getColumn(1).setPreferredWidth(80);
        tbBatch.getColumnModel().getColumn(2).setPreferredWidth(55);
        tbBatch.setDefaultRenderer(Object.class, new WarnaED());
        scroll.setViewportView(tbBatch);
        add(scroll, BorderLayout.CENTER);

        LCatatan.setForeground(ABU);
        LCatatan.setFont(new Font("Tahoma", 0, 10));
        LCatatan.setVerticalAlignment(SwingConstants.TOP);
        LCatatan.setHorizontalAlignment(SwingConstants.LEFT);
        add(LCatatan, BorderLayout.PAGE_END);
        kosongkan();
    }

    private static widget.Label judul(String t) {
        widget.Label l = new widget.Label();
        l.setText(t);
        l.setForeground(ABU);
        l.setFont(new Font("Tahoma", 0, 11));
        l.setVerticalAlignment(SwingConstants.TOP);
        l.setHorizontalAlignment(SwingConstants.LEFT);
        return l;
    }

    private static widget.Label nilai() {
        widget.Label l = new widget.Label();
        l.setFont(new Font("Tahoma", 0, 11));
        l.setVerticalAlignment(SwingConstants.TOP);
        l.setHorizontalAlignment(SwingConstants.LEFT);
        l.setMinimumSize(new Dimension(20, 16));
        return l;
    }

    /** Merah = sudah lewat ED, oranye = ED dalam 3 bulan. */
    private static final class WarnaED extends WarnaTable {
        private static final long serialVersionUID = 1L;
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean f, int r, int c) {
            Component k = super.getTableCellRendererComponent(t, v, sel, f, r, c);
            setHorizontalAlignment(c == 2 ? SwingConstants.RIGHT : (c == 1 ? SwingConstants.CENTER : SwingConstants.LEFT));
            Color warna = t.getForeground();
            try {
                LocalDate ed = LocalDate.parse(t.getValueAt(r, 1).toString(), TGL);
                if (ed.isBefore(LocalDate.now())) warna = MERAH;
                else if (ed.isBefore(LocalDate.now().plusMonths(3))) warna = ORANYE;
            } catch (Exception e) {
                // tanggal ED kosong
            }
            if (!sel) k.setForeground(warna);
            return k;
        }
    }

    public void kosongkan() {
        token++;
        terakhir = "";
        LKode.setText("-");
        LNama.setText("Pilih obat di tabel");
        JStokDepo.setText("Stok Depo");
        LStokDepo.setText("-");
        LStokSemua.setText("-");
        LCatatan.setText(catatan(""));
        model.setRowCount(0);
    }

    /**
     * Tampilkan info obat terpilih.
     * @param stokDepo stok di depo seperti terlihat di tabel form (boleh kosong)
     */
    public void tampil(String kodeBrng, String namaBrng, String satuan, String kdBangsal, String nmBangsal, String stokDepo) {
        if (kodeBrng == null || kodeBrng.trim().isEmpty()) {
            kosongkan();
            return;
        }
        final String kunci = kodeBrng + "|" + kdBangsal + "|" + stokDepo;
        if (kunci.equals(terakhir)) return;
        terakhir = kunci;
        final int t = ++token;
        final boolean batchAktif = batchAktif();
        String stok = stokDepo == null ? "" : stokDepo.trim();
        try {
            stok = ANGKA.format(Double.parseDouble(stok));
        } catch (Exception e) {
            // biarkan apa adanya
        }
        final String sat = satuan == null ? "" : satuan.trim();
        LKode.setText(kodeBrng);
        LNama.setText(namaBrng == null ? "" : namaBrng.trim());
        JStokDepo.setText("Stok " + (nmBangsal == null || nmBangsal.trim().isEmpty() ? "Depo" : nmBangsal.trim()));
        LStokDepo.setText(stok + " " + sat);
        LStokSemua.setText("...");
        LCatatan.setText(catatan(""));
        model.setRowCount(0);
        new SwingWorker<Object[], Void>() {
            @Override protected Object[] doInBackground() throws Exception {
                return batchAktif ? batchDepo(kodeBrng, kdBangsal) : batchPerkiraan(kodeBrng);
            }
            @Override protected void done() {
                if (t != token) return;
                try {
                    Object[] hasil = get();
                    @SuppressWarnings("unchecked") List<String[]> baris = (List<String[]>) hasil[0];
                    double total = (Double) hasil[1];
                    for (String[] b : baris) model.addRow(b);
                    LStokSemua.setText(total < 0 ? "-" : ANGKA.format(total) + " " + sat);
                    LCatatan.setText(catatan(baris.isEmpty() ? "Belum ada data batch untuk obat ini." :
                        (batchAktif ? "" : "Sisa per batch = perkiraan FIFO (batch obat tidak aktif).")));
                } catch (Exception e) {
                    System.out.println("Notif Info Batch Obat : " + e);
                }
            }
        }.execute();
    }

    private String catatan(String teks) {
        int lebar = Math.max(150, (getWidth() > 0 ? getWidth() : 290) - 20);
        return "<html><div style='width:" + lebar + "px'>" + (teks.isEmpty() ? "" : h(teks) + "<br>") +
            "<font color='#c80000'>&#9632;</font> sudah kedaluwarsa &nbsp; <font color='#d76e00'>&#9632;</font> ED &lt; 3 bulan</div></html>";
    }

    private static boolean batchAktif() {
        try {
            return koneksiDB.AKTIFKANBATCHOBAT().equals("yes");
        } catch (Exception e) {
            return false;
        }
    }

    /** Batch aktif: stok riil per batch di depo; total = stok semua lokasi. */
    private static Object[] batchDepo(String kode, String bangsal) throws Exception {
        List<String[]> hasil = new ArrayList<>();
        double total = -1;
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select g.no_batch,b.tgl_kadaluarsa,sum(g.stok),(select ifnull(sum(x.stok),0) from gudangbarang x where x.kode_brng=g.kode_brng)" +
                " from gudangbarang g inner join data_batch b on b.kode_brng=g.kode_brng" +
                " and b.no_batch=g.no_batch and b.no_faktur=g.no_faktur where g.kode_brng=? and g.kd_bangsal=? and g.stok>0" +
                " group by g.no_batch,b.tgl_kadaluarsa order by b.tgl_kadaluarsa")) {
            ps.setString(1, kode);
            ps.setString(2, bangsal);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hasil.add(new String[]{nz(rs.getString(1)), tgl(rs.getString(2)), ANGKA.format(rs.getDouble(3))});
                    total = rs.getDouble(4);
                }
            }
        }
        return new Object[]{hasil, total};
    }

    /** Batch tidak aktif: stok semua lokasi dibagikan ke penerimaan terbaru (FIFO), satu query. */
    private static Object[] batchPerkiraan(String kode) throws Exception {
        double total = -1;
        List<Object[]> terima = new ArrayList<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select b.no_batch,b.tgl_kadaluarsa,b.jumlahbeli,(select ifnull(sum(g.stok),0) from gudangbarang g where g.kode_brng=b.kode_brng)" +
                " from data_batch b where b.kode_brng=? order by b.tgl_beli desc,b.no_faktur desc limit 60")) {
            ps.setString(1, kode);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    terima.add(new Object[]{nz(rs.getString(1)), rs.getString(2), rs.getDouble(3)});
                    total = rs.getDouble(4);
                }
            }
        }
        // sisa per batch: penerimaan terbaru menampung stok lebih dulu; batch sama + ED sama digabung
        Map<String, double[]> gabung = new LinkedHashMap<>();
        Map<String, String[]> info = new LinkedHashMap<>();
        double sisa = Math.max(total, 0);
        for (Object[] t : terima) {
            if (sisa <= 0) break;
            double ambil = Math.min(sisa, (Double) t[2]);
            sisa -= ambil;
            String k = t[0] + "|" + t[1];
            gabung.computeIfAbsent(k, x -> new double[1])[0] += ambil;
            info.putIfAbsent(k, new String[]{(String) t[0], tgl((String) t[1])});
        }
        List<String[]> hasil = new ArrayList<>();
        for (Map.Entry<String, double[]> e : gabung.entrySet()) {
            String[] i = info.get(e.getKey());
            hasil.add(new String[]{i[0].isEmpty() ? "-" : i[0], i[1], ANGKA.format(e.getValue()[0])});
        }
        hasil.sort((a, b) -> urutED(a[1]).compareTo(urutED(b[1])));
        return new Object[]{hasil, total};
    }

    private static String urutED(String t) {
        return t.length() == 10 && !t.equals("-") ? t.substring(6) + t.substring(3, 5) + t.substring(0, 2) : "99999999";
    }

    private static String tgl(String t) {
        if (t == null || t.length() < 10 || t.startsWith("0000")) return "-";
        try {
            return LocalDate.parse(t.substring(0, 10)).format(TGL);
        } catch (Exception e) {
            return "-";
        }
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }

    private static String h(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
