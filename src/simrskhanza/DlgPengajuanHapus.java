package simrskhanza;

import fungsi.PengajuanHapus;
import fungsi.WarnaTable;
import fungsi.akses;
import fungsi.batasInput;
import fungsi.sekuel;
import fungsi.validasi;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.KeyEvent;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/**
 * RSPK: pengajuan hapus obat, tindakan, lab & radiologi (terutama yang lewat 2x24 jam) dan ubah jumlah obat. Petugas
 * mencentang item, mengisi kronologi dan mencetak surat; item terhapus/berubah otomatis saat disetujui. Prosesnya di fungsi.PengajuanHapus.
 */
public class DlgPengajuanHapus extends javax.swing.JDialog {
    private static final int K_PILIH = 0, K_NAMA = 4, K_PELAKSANA = 5, K_JADI = 7, K_KET = 10;
    private static final String[] GRUP = {"TINDAKAN", "LABORATORIUM", "RADIOLOGI", "OBAT/BHP"};
    private static final Color WARNA_GRUP = new Color(214, 232, 206), WARNA_ISIAN = new Color(255, 250, 215);
    /** nama awal di kolom Menyetujui pada surat, bisa diganti lewat popup pegawai */
    private static final String MENYETUJUI = "dr. F.V Slamet Sugiyanto";
    private static final int D_NO = 0, D_STATUS = 10;
    private final sekuel Sequel = new sekuel();
    private final validasi Valid = new validasi();
    private final DefaultTableModel tmItem, tmDaftar, tmTindakan, tmObat;
    private final DecimalFormat rp = new DecimalFormat("#,##0"), jumlah = new DecimalFormat("#.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.US));
    private final boolean penyetuju;
    /** semua item kunjungan (urut tanggal, kelompok, nama) */
    private List<PengajuanHapus.Item> semua = new ArrayList<>();
    /** isi tabel per baris: judul grup = semua item di grup itu, baris biasa = satu item */
    private final List<Baris> tampil = new ArrayList<>();
    /** kunci item yang dicentang */
    private final Set<String> dipilih = new LinkedHashSet<>();
    private List<String[]> daftar = new ArrayList<>();
    private String noRawat = "";
    private boolean memuat = false;

    /** Creates new form DlgPengajuanHapus
     * @param parent
     * @param modal */
    public DlgPengajuanHapus(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        memuat = true;
        initComponents();

        tmItem = new DefaultTableModel(null, new Object[]{"P", "Tanggal", "Jam", "Jenis", "Nama Obat/Tindakan/Pemeriksaan", "Dokter/Petugas/Lokasi", "Jml", "Jml Jadi", "Total", "Kode", "Keterangan"}) {
            @Override public boolean isCellEditable(int r, int k) {
                Baris b = tampil.get(r);
                return !b.bisaDipilih().isEmpty() && (k == K_PILIH || (k == K_JADI && !b.judul && obat(b.isi.get(0))));
            }
            @Override public Class<?> getColumnClass(int k) { return k == K_PILIH ? Boolean.class : Object.class; }
        };
        tbItem.setModel(tmItem);
        atur(tbItem, 25, 85, 60, 170, 290, 300, 45, 60, 85, 90, 200);
        tbItem.setDefaultRenderer(Boolean.class, new Centang());
        tbItem.setDefaultEditor(Boolean.class, new javax.swing.DefaultCellEditor(kotakCentang()));
        widget.TextBox isiJumlah = new widget.TextBox();
        isiJumlah.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        isiJumlah.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 2, 0, 2));
        javax.swing.DefaultCellEditor editorJumlah = new javax.swing.DefaultCellEditor(isiJumlah);
        editorJumlah.setClickCountToStart(1);
        tbItem.getColumnModel().getColumn(K_JADI).setCellEditor(editorJumlah);
        tmItem.addTableModelListener(e -> {
            if (!memuat && e.getColumn() == K_JADI && e.getFirstRow() >= 0) ubahJumlah(e.getFirstRow());
            if (memuat || e.getColumn() != K_PILIH || e.getFirstRow() < 0) return;
            for (int r = e.getFirstRow(); r <= e.getLastRow(); r++) {
                boolean centang = Boolean.TRUE.equals(tmItem.getValueAt(r, K_PILIH));
                for (PengajuanHapus.Item i : tampil.get(r).bisaDipilih()) if (centang) dipilih.add(i.kunci()); else { dipilih.remove(i.kunci()); i.jmlBaru = null; }
            }
            segarkanCentang();
            hitungPilihan();
        });

        tmDaftar = modelBaca("No.Pengajuan", "Tgl.Pengajuan", "No.Rawat", "No.RM", "Nama Pasien", "Pemohon", "Alasan", "Jenis", "Item", "Perubahan", "Status", "Diputuskan Oleh", "Tgl.Keputusan", "Jenis Bayar", "Perusahaan Pasien");
        tbDaftar.setModel(tmDaftar);
        atur(tbDaftar, 110, 115, 120, 90, 180, 150, 150, 235, 40, 85, 80, 150, 125, 140, 160);
        tbDaftar.getColumnModel().moveColumn(D_STATUS, 2); // status & nama pasien di depan supaya terlihat tanpa menggeser
        tbDaftar.getColumnModel().moveColumn(5, 3);
        tbDaftar.getColumnModel().moveColumn(13, 6); // jenis bayar & perusahaan setelah No.RM
        tbDaftar.getColumnModel().moveColumn(14, 7);
        tbDaftar.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) tampilDetail(); });

        // kiri daftar pengajuan, kanan atas tindakan/lab/radiologi, kanan bawah obat
        tmTindakan = modelBaca("Tanggal", "Nama Tindakan/Pemeriksaan", "Jml", "Jadi", "Perubahan", "Dokter/Petugas", "Jam", "Jenis", "Hasil");
        tbTindakan.setModel(tmTindakan);
        atur(tbTindakan, 75, 240, 40, 50, 80, 250, 60, 180, 260);
        tmObat = modelBaca("Tanggal", "Nama Obat/BHP", "Jml", "Jadi", "Perubahan", "Lokasi - Petugas", "Jam", "Jenis", "Hasil");
        tbObat.setModel(tmObat);
        atur(tbObat, 75, 240, 40, 50, 80, 250, 60, 180, 260);
        internalFrame3.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent e) {
                PanelDetail.setPreferredSize(new java.awt.Dimension(internalFrame3.getWidth() * 45 / 100, 44));
                internalFrame3.revalidate();
            }
        });

        TNoRw.setDocument(new batasInput((byte) 17).getKata(TNoRw));
        TCari.setDocument(new batasInput((byte) 100).getKata(TCari));
        TAlasan.setDocument(new batasInput((byte) 100).getKata(TAlasan));
        TMenyetujui.setDocument(new batasInput((byte) 60).getKata(TMenyetujui));
        TMenyetujui.setText(MENYETUJUI);
        TKronologi.setLineWrap(true);
        TKronologi.setWrapStyleWord(true);
        TKeterangan.setLineWrap(true);
        TKeterangan.setWrapStyleWord(true);
        java.util.Calendar awal = java.util.Calendar.getInstance();
        awal.add(java.util.Calendar.DATE, -30);
        Tgl1.setDate(awal.getTime());
        Tgl2.setDate(new Date());
        penyetuju = PengajuanHapus.bolehSetuju();
        BtnSetujui.setVisible(penyetuju);
        BtnTolak.setVisible(penyetuju);
        TabHapus.addChangeListener(e -> aturTombol());
        memuat = false;
        aturTombol();
    }

    /** Satu baris tabel item: judul grup (tanggal + kelompok) atau satu item. */
    private static final class Baris {
        final boolean judul;
        final List<PengajuanHapus.Item> isi = new ArrayList<>();
        Baris(boolean judul) { this.judul = judul; }

        List<PengajuanHapus.Item> bisaDipilih() {
            List<PengajuanHapus.Item> h = new ArrayList<>();
            for (PengajuanHapus.Item i : isi) if (i.diajukan.equals("")) h.add(i);
            return h;
        }
    }

    private static boolean obat(PengajuanHapus.Item i) {
        return i.obat();
    }

    /** indeks GRUP */
    private static int kelompok(PengajuanHapus.Item i) {
        return obat(i) ? 3 : i.tabel.equals(PengajuanHapus.LAB) ? 1 : i.tabel.equals(PengajuanHapus.RADIOLOGI) ? 2 : 0;
    }

    private static DefaultTableModel modelBaca(Object... kolom) {
        return new DefaultTableModel(null, kolom) {
            @Override public boolean isCellEditable(int r, int k) { return false; }
        };
    }

    private void atur(JTable t, int... lebar) {
        t.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < lebar.length; i++) t.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        t.setDefaultRenderer(Object.class, new Warna());
    }

    /** Warna status pengajuan; item yang sedang diajukan tampil abu-abu, angka rata kanan. */
    private final class Warna extends WarnaTable {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            Color warna = new Color(50, 50, 50);
            int k = table.convertColumnIndexToModel(column);
            if (table == tbItem && row < tampil.size()) {
                if (tampil.get(row).judul) {
                    c.setFont(c.getFont().deriveFont(java.awt.Font.BOLD));
                    if (!isSelected) c.setBackground(WARNA_GRUP);
                } else if (tampil.get(row).bisaDipilih().isEmpty()) warna = new Color(140, 140, 140);
                else if (k == K_JADI && !isSelected && obat(tampil.get(row).isi.get(0))) c.setBackground(WARNA_ISIAN);
            }
            if (table == tbDaftar && k == D_STATUS && value != null) {
                switch (value.toString()) {
                    case PengajuanHapus.MENUNGGU: warna = new Color(200, 110, 0); break;
                    case PengajuanHapus.DISETUJUI: warna = new Color(46, 125, 50); break;
                    case PengajuanHapus.DITOLAK: warna = new Color(198, 40, 40); break;
                    default: warna = new Color(120, 120, 120);
                }
            }
            c.setForeground(warna);
            if (c instanceof javax.swing.JLabel) {
                String judul = table.getColumnName(column);
                boolean angka = judul.equals("Total") || judul.equals("Perubahan") || judul.equals("Jadi") || judul.startsWith("Jml") || judul.equals("Item");
                ((javax.swing.JLabel) c).setHorizontalAlignment(angka ? javax.swing.SwingConstants.RIGHT : javax.swing.SwingConstants.LEFT);
                if (angka) ((javax.swing.JLabel) c).setText(value + "  ");
            }
            return c;
        }
    }

    private static widget.CekBox kotakCentang() {
        widget.CekBox c = new widget.CekBox();
        c.setText("");
        c.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        c.setOpaque(true);
        c.setBackground(Color.WHITE);
        return c;
    }

    /** Kotak centang tabel memakai widget.CekBox, warna latar mengikuti barisnya. */
    private final class Centang implements javax.swing.table.TableCellRenderer {
        private final widget.CekBox kotak = kotakCentang();
        private final Warna warna = new Warna();

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
            kotak.setBackground(warna.getTableCellRendererComponent(table, "", isSelected, hasFocus, row, column).getBackground());
            kotak.setSelected(Boolean.TRUE.equals(value));
            kotak.setEnabled(table.isCellEditable(row, column));
            return kotak;
        }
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
        TabHapus = new widget.TabPane();
        internalFrame2 = new widget.InternalFrame();
        panelGlass1 = new widget.panelisi();
        jLabel1 = new widget.Label();
        TNoRw = new widget.TextBox();
        BtnTampil = new widget.Button();
        TPasien = new widget.TextBox();
        jLabel2 = new widget.Label();
        CmbTampil = new widget.ComboBox();
        jLabel3 = new widget.Label();
        TCariItem = new widget.TextBox();
        ScrollItem = new widget.ScrollPane();
        tbItem = new widget.Table();
        panelGlass2 = new widget.panelisi();
        jLabel4 = new widget.Label();
        TAlasan = new widget.TextBox();
        LPilih = new widget.Label();
        jLabel5 = new widget.Label();
        ScrollKronologi = new widget.ScrollPane();
        TKronologi = new widget.TextArea();
        internalFrame3 = new widget.InternalFrame();
        panelGlass3 = new widget.panelisi();
        jLabel6 = new widget.Label();
        Tgl1 = new widget.Tanggal();
        jLabel7 = new widget.Label();
        Tgl2 = new widget.Tanggal();
        jLabel8 = new widget.Label();
        CmbStatus = new widget.ComboBox();
        jLabel12 = new widget.Label();
        CmbJenis = new widget.ComboBox();
        jLabel9 = new widget.Label();
        TCari = new widget.TextBox();
        BtnCari = new widget.Button();
        jLabel10 = new widget.Label();
        LCount = new widget.Label();
        ScrollDaftar = new widget.ScrollPane();
        tbDaftar = new widget.Table();
        PanelDetail = new widget.PanelBiasa();
        ScrollKet = new widget.ScrollPane();
        TKeterangan = new widget.TextArea();
        PanelRinci = new widget.PanelBiasa();
        ScrollTindakan = new widget.ScrollPane();
        tbTindakan = new widget.Table();
        ScrollObat = new widget.ScrollPane();
        tbObat = new widget.Table();
        panelGlass4 = new widget.panelisi();
        BtnAjukan = new widget.Button();
        BtnCetak = new widget.Button();
        BtnBatalkan = new widget.Button();
        BtnSetujui = new widget.Button();
        BtnTolak = new widget.Button();
        BtnKeluar = new widget.Button();
        jLabel11 = new widget.Label();
        TMenyetujui = new widget.TextBox();
        BtnMenyetujui = new widget.Button();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowOpened(java.awt.event.WindowEvent evt) {
                formWindowOpened(evt);
            }
        });

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Pengajuan Hapus / Ubah Data Obat, Tindakan, Lab & Radiologi ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        TabHapus.setBackground(new java.awt.Color(254, 255, 254));
        TabHapus.setForeground(new java.awt.Color(50, 50, 50));
        TabHapus.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        TabHapus.setName("TabHapus"); // NOI18N
        internalFrame2.setBorder(null);
        internalFrame2.setName("internalFrame2"); // NOI18N
        internalFrame2.setLayout(new java.awt.BorderLayout(1, 1));

        panelGlass1.setName("panelGlass1"); // NOI18N
        panelGlass1.setPreferredSize(new java.awt.Dimension(44, 44));
        panelGlass1.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        jLabel1.setText("No.Rawat :");
        jLabel1.setName("jLabel1"); // NOI18N
        jLabel1.setPreferredSize(new java.awt.Dimension(65, 23));
        panelGlass1.add(jLabel1);

        TNoRw.setToolTipText("Ketik No.Rawat lalu Enter");
        TNoRw.setName("TNoRw"); // NOI18N
        TNoRw.setPreferredSize(new java.awt.Dimension(140, 23));
        TNoRw.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TNoRwKeyPressed(evt);
            }
        });
        panelGlass1.add(TNoRw);

        BtnTampil.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png"))); // NOI18N
        BtnTampil.setMnemonic('2');
        BtnTampil.setToolTipText("Tampilkan obat, tindakan, lab & radiologi kunjungan ini (Alt+2)");
        BtnTampil.setName("BtnTampil"); // NOI18N
        BtnTampil.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnTampil.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnTampilActionPerformed(evt);
            }
        });
        panelGlass1.add(BtnTampil);

        TPasien.setEditable(false);
        TPasien.setName("TPasien"); // NOI18N
        TPasien.setPreferredSize(new java.awt.Dimension(330, 23));
        panelGlass1.add(TPasien);

        jLabel2.setText("Tampilkan :");
        jLabel2.setName("jLabel2"); // NOI18N
        jLabel2.setPreferredSize(new java.awt.Dimension(75, 23));
        panelGlass1.add(jLabel2);

        CmbTampil.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "Semua", "Lewat 2x24 jam", "Obat/BHP", "Tindakan", "Laboratorium", "Radiologi", "Yang dipilih" }));
        CmbTampil.setName("CmbTampil"); // NOI18N
        CmbTampil.setPreferredSize(new java.awt.Dimension(130, 23));
        CmbTampil.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                CmbTampilItemStateChanged(evt);
            }
        });
        panelGlass1.add(CmbTampil);

        jLabel3.setText("Cari :");
        jLabel3.setName("jLabel3"); // NOI18N
        jLabel3.setPreferredSize(new java.awt.Dimension(45, 23));
        panelGlass1.add(jLabel3);

        TCariItem.setToolTipText("Cari nama obat/tindakan atau pelaksana, tekan Enter");
        TCariItem.setName("TCariItem"); // NOI18N
        TCariItem.setPreferredSize(new java.awt.Dimension(160, 23));
        TCariItem.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TCariItemKeyPressed(evt);
            }
        });
        panelGlass1.add(TCariItem);

        internalFrame2.add(panelGlass1, java.awt.BorderLayout.PAGE_START);

        ScrollItem.setName("ScrollItem"); // NOI18N
        tbItem.setToolTipText("Centang data yang mau dihapus. Untuk obat yang jumlahnya salah, ketik jumlah yang benar di kolom Jml Jadi");
        tbItem.setName("tbItem"); // NOI18N
        ScrollItem.setViewportView(tbItem);

        internalFrame2.add(ScrollItem, java.awt.BorderLayout.CENTER);

        panelGlass2.setName("panelGlass2"); // NOI18N
        panelGlass2.setPreferredSize(new java.awt.Dimension(44, 125));
        panelGlass2.setLayout(null);

        jLabel4.setText("Alasan :");
        jLabel4.setName("jLabel4"); // NOI18N
        panelGlass2.add(jLabel4);
        jLabel4.setBounds(0, 10, 80, 23);

        TAlasan.setToolTipText("Ketik alasan singkat, misalnya: dobel input, salah pasien");
        TAlasan.setName("TAlasan"); // NOI18N
        TAlasan.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TAlasanKeyPressed(evt);
            }
        });
        panelGlass2.add(TAlasan);
        TAlasan.setBounds(84, 10, 430, 23);

        LPilih.setText("0 item dipilih");
        LPilih.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LPilih.setName("LPilih"); // NOI18N
        panelGlass2.add(LPilih);
        LPilih.setBounds(530, 10, 520, 23);

        jLabel5.setText("Kronologi :");
        jLabel5.setName("jLabel5"); // NOI18N
        panelGlass2.add(jLabel5);
        jLabel5.setBounds(0, 40, 80, 23);

        ScrollKronologi.setName("ScrollKronologi"); // NOI18N
        TKronologi.setColumns(20);
        TKronologi.setRows(4);
        TKronologi.setToolTipText("Ceritakan kesalahannya: apa yang salah, bagaimana bisa terjadi, dan seharusnya bagaimana");
        TKronologi.setName("TKronologi"); // NOI18N
        ScrollKronologi.setViewportView(TKronologi);

        panelGlass2.add(ScrollKronologi);
        ScrollKronologi.setBounds(84, 40, 720, 75);

        internalFrame2.add(panelGlass2, java.awt.BorderLayout.PAGE_END);

        TabHapus.addTab("Buat Pengajuan", internalFrame2);

        internalFrame3.setBorder(null);
        internalFrame3.setName("internalFrame3"); // NOI18N
        internalFrame3.setLayout(new java.awt.BorderLayout(1, 1));

        panelGlass3.setName("panelGlass3"); // NOI18N
        panelGlass3.setPreferredSize(new java.awt.Dimension(44, 44));
        panelGlass3.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        jLabel6.setText("Tanggal :");
        jLabel6.setName("jLabel6"); // NOI18N
        jLabel6.setPreferredSize(new java.awt.Dimension(60, 23));
        panelGlass3.add(jLabel6);

        Tgl1.setDisplayFormat("dd-MM-yyyy");
        Tgl1.setName("Tgl1"); // NOI18N
        Tgl1.setPreferredSize(new java.awt.Dimension(90, 23));
        panelGlass3.add(Tgl1);

        jLabel7.setText("s.d.");
        jLabel7.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel7.setName("jLabel7"); // NOI18N
        jLabel7.setPreferredSize(new java.awt.Dimension(25, 23));
        panelGlass3.add(jLabel7);

        Tgl2.setDisplayFormat("dd-MM-yyyy");
        Tgl2.setName("Tgl2"); // NOI18N
        Tgl2.setPreferredSize(new java.awt.Dimension(90, 23));
        panelGlass3.add(Tgl2);

        jLabel8.setText("Status :");
        jLabel8.setName("jLabel8"); // NOI18N
        jLabel8.setPreferredSize(new java.awt.Dimension(50, 23));
        panelGlass3.add(jLabel8);

        CmbStatus.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "Semua", "Menunggu", "Disetujui", "Ditolak", "Dibatalkan" }));
        CmbStatus.setName("CmbStatus"); // NOI18N
        CmbStatus.setPreferredSize(new java.awt.Dimension(110, 23));
        CmbStatus.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                CmbStatusItemStateChanged(evt);
            }
        });
        panelGlass3.add(CmbStatus);

        jLabel12.setText("Jenis :");
        jLabel12.setName("jLabel12"); // NOI18N
        jLabel12.setPreferredSize(new java.awt.Dimension(45, 23));
        panelGlass3.add(jLabel12);

        CmbJenis.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "Semua", "Obat/BHP", "Tindakan", "Laboratorium", "Radiologi", "Campuran" }));
        CmbJenis.setToolTipText("Pengajuan yang memuat jenis ini. Campuran = memuat lebih dari satu jenis");
        CmbJenis.setName("CmbJenis"); // NOI18N
        CmbJenis.setPreferredSize(new java.awt.Dimension(115, 23));
        CmbJenis.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                CmbJenisItemStateChanged(evt);
            }
        });
        panelGlass3.add(CmbJenis);

        jLabel9.setText("Key Word :");
        jLabel9.setName("jLabel9"); // NOI18N
        jLabel9.setPreferredSize(new java.awt.Dimension(70, 23));
        panelGlass3.add(jLabel9);

        TCari.setToolTipText("Cari nomor pengajuan, no.rawat, no.rm, pasien, pemohon atau alasan");
        TCari.setName("TCari"); // NOI18N
        TCari.setPreferredSize(new java.awt.Dimension(150, 23));
        TCari.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TCariKeyPressed(evt);
            }
        });
        panelGlass3.add(TCari);

        BtnCari.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png"))); // NOI18N
        BtnCari.setMnemonic('3');
        BtnCari.setToolTipText("Tampilkan daftar pengajuan (Alt+3)");
        BtnCari.setName("BtnCari"); // NOI18N
        BtnCari.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnCari.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCariActionPerformed(evt);
            }
        });
        panelGlass3.add(BtnCari);

        jLabel10.setText("Record :");
        jLabel10.setName("jLabel10"); // NOI18N
        jLabel10.setPreferredSize(new java.awt.Dimension(55, 23));
        panelGlass3.add(jLabel10);

        LCount.setText("0");
        LCount.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LCount.setName("LCount"); // NOI18N
        LCount.setPreferredSize(new java.awt.Dimension(50, 23));
        panelGlass3.add(LCount);

        internalFrame3.add(panelGlass3, java.awt.BorderLayout.PAGE_START);

        ScrollDaftar.setName("ScrollDaftar"); // NOI18N
        tbDaftar.setToolTipText("Klik pengajuan untuk melihat item dan kronologinya");
        tbDaftar.setName("tbDaftar"); // NOI18N
        ScrollDaftar.setViewportView(tbDaftar);

        internalFrame3.add(ScrollDaftar, java.awt.BorderLayout.CENTER);

        PanelDetail.setName("PanelDetail"); // NOI18N
        PanelDetail.setPreferredSize(new java.awt.Dimension(600, 44));
        PanelDetail.setLayout(new java.awt.BorderLayout(1, 1));

        ScrollKet.setName("ScrollKet"); // NOI18N
        ScrollKet.setPreferredSize(new java.awt.Dimension(100, 75));
        TKeterangan.setEditable(false);
        TKeterangan.setColumns(20);
        TKeterangan.setRows(3);
        TKeterangan.setName("TKeterangan"); // NOI18N
        ScrollKet.setViewportView(TKeterangan);

        PanelDetail.add(ScrollKet, java.awt.BorderLayout.PAGE_START);

        PanelRinci.setName("PanelRinci"); // NOI18N
        PanelRinci.setLayout(new java.awt.GridLayout(2, 1, 1, 1));

        ScrollTindakan.setName("ScrollTindakan"); // NOI18N
        tbTindakan.setName("tbTindakan"); // NOI18N
        ScrollTindakan.setViewportView(tbTindakan);

        PanelRinci.add(ScrollTindakan);

        ScrollObat.setName("ScrollObat"); // NOI18N
        tbObat.setName("tbObat"); // NOI18N
        ScrollObat.setViewportView(tbObat);

        PanelRinci.add(ScrollObat);

        PanelDetail.add(PanelRinci, java.awt.BorderLayout.CENTER);

        internalFrame3.add(PanelDetail, java.awt.BorderLayout.LINE_END);

        TabHapus.addTab("Daftar Pengajuan", internalFrame3);

        internalFrame1.add(TabHapus, java.awt.BorderLayout.CENTER);

        panelGlass4.setName("panelGlass4"); // NOI18N
        panelGlass4.setPreferredSize(new java.awt.Dimension(44, 54));
        panelGlass4.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        BtnAjukan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnAjukan.setMnemonic('A');
        BtnAjukan.setText("Ajukan");
        BtnAjukan.setToolTipText("Simpan pengajuan lalu cetak surat kronologi (Alt+A)");
        BtnAjukan.setName("BtnAjukan"); // NOI18N
        BtnAjukan.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnAjukan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnAjukanActionPerformed(evt);
            }
        });
        panelGlass4.add(BtnAjukan);

        BtnCetak.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/b_print.png"))); // NOI18N
        BtnCetak.setMnemonic('C');
        BtnCetak.setText("Cetak Surat");
        BtnCetak.setToolTipText("Cetak surat kronologi pengajuan terpilih (Alt+C)");
        BtnCetak.setName("BtnCetak"); // NOI18N
        BtnCetak.setPreferredSize(new java.awt.Dimension(115, 30));
        BtnCetak.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCetakActionPerformed(evt);
            }
        });
        panelGlass4.add(BtnCetak);

        BtnBatalkan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Cancel-2-16x16.png"))); // NOI18N
        BtnBatalkan.setMnemonic('B');
        BtnBatalkan.setText("Batalkan");
        BtnBatalkan.setToolTipText("Tarik kembali pengajuan sendiri yang masih menunggu (Alt+B)");
        BtnBatalkan.setName("BtnBatalkan"); // NOI18N
        BtnBatalkan.setPreferredSize(new java.awt.Dimension(105, 30));
        BtnBatalkan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnBatalkanActionPerformed(evt);
            }
        });
        panelGlass4.add(BtnBatalkan);

        BtnSetujui.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept_page.png"))); // NOI18N
        BtnSetujui.setMnemonic('S');
        BtnSetujui.setText("Setujui & Proses");
        BtnSetujui.setToolTipText("Setujui pengajuan terpilih, data langsung terhapus/berubah (Alt+S)");
        BtnSetujui.setName("BtnSetujui"); // NOI18N
        BtnSetujui.setPreferredSize(new java.awt.Dimension(145, 30));
        BtnSetujui.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSetujuiActionPerformed(evt);
            }
        });
        panelGlass4.add(BtnSetujui);

        BtnTolak.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/stop_f2.png"))); // NOI18N
        BtnTolak.setMnemonic('T');
        BtnTolak.setText("Tolak");
        BtnTolak.setToolTipText("Tolak pengajuan terpilih (Alt+T)");
        BtnTolak.setName("BtnTolak"); // NOI18N
        BtnTolak.setPreferredSize(new java.awt.Dimension(90, 30));
        BtnTolak.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnTolakActionPerformed(evt);
            }
        });
        panelGlass4.add(BtnTolak);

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
        panelGlass4.add(BtnKeluar);

        jLabel11.setText("Menyetujui :");
        jLabel11.setName("jLabel11"); // NOI18N
        jLabel11.setPreferredSize(new java.awt.Dimension(80, 23));
        panelGlass4.add(jLabel11);

        TMenyetujui.setToolTipText("Nama yang tercetak di kolom Menyetujui pada surat");
        TMenyetujui.setName("TMenyetujui"); // NOI18N
        TMenyetujui.setPreferredSize(new java.awt.Dimension(240, 23));
        panelGlass4.add(TMenyetujui);

        BtnMenyetujui.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        BtnMenyetujui.setMnemonic('P');
        BtnMenyetujui.setToolTipText("Pilih nama yang menyetujui dari data pegawai (Alt+P)");
        BtnMenyetujui.setName("BtnMenyetujui"); // NOI18N
        BtnMenyetujui.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnMenyetujui.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnMenyetujuiActionPerformed(evt);
            }
        });
        panelGlass4.add(BtnMenyetujui);

        internalFrame1.add(panelGlass4, java.awt.BorderLayout.PAGE_END);

        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void formWindowOpened(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_formWindowOpened
        if (noRawat.equals("")) TabHapus.setSelectedIndex(1);
        tampilDaftar();
    }//GEN-LAST:event_formWindowOpened

    private void TNoRwKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TNoRwKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER) BtnTampilActionPerformed(null);
    }//GEN-LAST:event_TNoRwKeyPressed

    private void BtnTampilActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnTampilActionPerformed
        setNoRawat(TNoRw.getText().trim(), new ArrayList<>());
    }//GEN-LAST:event_BtnTampilActionPerformed

    private void CmbTampilItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_CmbTampilItemStateChanged
        if (!memuat && evt.getStateChange() == java.awt.event.ItemEvent.SELECTED) tampilItem();
    }//GEN-LAST:event_CmbTampilItemStateChanged

    private void TCariItemKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TCariItemKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER) tampilItem();
    }//GEN-LAST:event_TCariItemKeyPressed

    private void TAlasanKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TAlasanKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER) TKronologi.requestFocus();
    }//GEN-LAST:event_TAlasanKeyPressed

    private void CmbStatusItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_CmbStatusItemStateChanged
        if (!memuat && evt.getStateChange() == java.awt.event.ItemEvent.SELECTED) tampilDaftar();
    }//GEN-LAST:event_CmbStatusItemStateChanged

    private void CmbJenisItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_CmbJenisItemStateChanged
        if (!memuat && evt.getStateChange() == java.awt.event.ItemEvent.SELECTED) tampilDaftar();
    }//GEN-LAST:event_CmbJenisItemStateChanged

    private void TCariKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TCariKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_ENTER) tampilDaftar();
    }//GEN-LAST:event_TCariKeyPressed

    private void BtnCariActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCariActionPerformed
        tampilDaftar();
    }//GEN-LAST:event_BtnCariActionPerformed

    private void BtnAjukanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnAjukanActionPerformed
        List<PengajuanHapus.Item> items = itemDipilih();
        if (items.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Centang dulu data yang mau dihapus, atau isi Jml Jadi untuk obat yang jumlahnya salah.");
            return;
        }
        if (TAlasan.getText().trim().equals("")) {
            JOptionPane.showMessageDialog(this, "Isi alasan pengajuan.");
            TAlasan.requestFocus();
            return;
        }
        if (TKronologi.getText().trim().length() < 10) {
            JOptionPane.showMessageDialog(this, "Isi kronologi kesalahan dengan jelas (minimal 10 huruf).");
            TKronologi.requestFocus();
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Ajukan " + items.size() + " item ini?\n" + ringkas(items) + "\n\nData terhapus/berubah otomatis setelah disetujui.",
                "Konfirmasi", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        jalankan(() -> {
            String no = PengajuanHapus.ajukan(noRawat, TAlasan.getText(), TKronologi.getText(), items);
            TAlasan.setText("");
            TKronologi.setText("");
            setNoRawat(noRawat, new ArrayList<>());
            CmbStatus.setSelectedIndex(0);
            CmbJenis.setSelectedIndex(0);
            TCari.setText("");
            tampilDaftar();
            TabHapus.setSelectedIndex(1);
            pilihPengajuan(no);
            cetak(no);
        });
    }//GEN-LAST:event_BtnAjukanActionPerformed

    private void BtnCetakActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCetakActionPerformed
        String[] h = terpilih();
        if (h != null) cetak(h[0]);
    }//GEN-LAST:event_BtnCetakActionPerformed

    private void BtnBatalkanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnBatalkanActionPerformed
        String[] h = terpilih();
        if (h == null || JOptionPane.showConfirmDialog(this, "Batalkan pengajuan " + h[0] + "?", "Konfirmasi", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        jalankan(() -> {
            PengajuanHapus.batalkan(h[0]);
            segarkan(h[0]);
        });
    }//GEN-LAST:event_BtnBatalkanActionPerformed

    private void BtnSetujuiActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSetujuiActionPerformed
        String[] h = terpilih();
        if (h == null) return;
        widget.CekBox surat = new widget.CekBox();
        surat.setText("Surat kronologi yang ditandatangani sudah diterima");
        widget.TextBox catatan = new widget.TextBox();
        Object[] isi = {"Setujui pengajuan " + h[0] + " dari " + h[5] + "?\nPasien: " + h[3] + " " + h[4] + "\n" + h[8] + " item, tagihan " + berubah(Double.parseDouble(h[9]))
                + "\n\nItem LANGSUNG DIHAPUS atau DIUBAH JUMLAHNYA sesuai daftar, stok obat dan jurnal ikut disesuaikan.", surat, "Catatan (boleh kosong):", catatan};
        if (JOptionPane.showConfirmDialog(this, isi, "Setujui & Proses", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        if (!surat.isSelected()) {
            JOptionPane.showMessageDialog(this, "Belum disetujui. Centang dulu bahwa surat kronologi sudah diterima.");
            return;
        }
        jalankan(() -> {
            String hasil = PengajuanHapus.setujui(h[0], catatan.getText());
            segarkan(h[0]);
            JOptionPane.showMessageDialog(this, "Pengajuan " + h[0] + " disetujui.\n" + hasil);
        });
    }//GEN-LAST:event_BtnSetujuiActionPerformed

    private void BtnTolakActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnTolakActionPerformed
        String[] h = terpilih();
        if (h == null) return;
        widget.TextBox alasan = new widget.TextBox();
        alasan.setPreferredSize(new java.awt.Dimension(350, 23));
        if (JOptionPane.showConfirmDialog(this, new Object[]{"Alasan menolak pengajuan " + h[0] + ":", alasan}, "Tolak Pengajuan",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) return;
        jalankan(() -> {
            PengajuanHapus.tolak(h[0], alasan.getText());
            segarkan(h[0]);
        });
    }//GEN-LAST:event_BtnTolakActionPerformed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        dispose();
    }//GEN-LAST:event_BtnKeluarActionPerformed

    private void BtnMenyetujuiActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnMenyetujuiActionPerformed
        // modal, karena form ini sendiri biasanya dibuka modal
        kepegawaian.DlgCariPegawai pegawai = new kepegawaian.DlgCariPegawai(null, true);
        pegawai.setSize(internalFrame1.getWidth() - 20, internalFrame1.getHeight() - 20);
        pegawai.setLocationRelativeTo(internalFrame1);
        pegawai.setVisible(true);
        int r = pegawai.getTable().getSelectedRow();
        if (r >= 0) TMenyetujui.setText(pegawai.getTable().getValueAt(r, 1).toString().trim());
        TMenyetujui.requestFocus();
    }//GEN-LAST:event_BtnMenyetujuiActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnAjukan;
    private widget.Button BtnBatalkan;
    private widget.Button BtnCari;
    private widget.Button BtnCetak;
    private widget.Button BtnKeluar;
    private widget.Button BtnMenyetujui;
    private widget.Button BtnSetujui;
    private widget.Button BtnTampil;
    private widget.Button BtnTolak;
    private widget.ComboBox CmbJenis;
    private widget.ComboBox CmbStatus;
    private widget.ComboBox CmbTampil;
    private widget.InternalFrame internalFrame1;
    private widget.InternalFrame internalFrame2;
    private widget.InternalFrame internalFrame3;
    private widget.Label jLabel1;
    private widget.Label jLabel10;
    private widget.Label jLabel11;
    private widget.Label jLabel12;
    private widget.Label jLabel2;
    private widget.Label jLabel3;
    private widget.Label jLabel4;
    private widget.Label jLabel5;
    private widget.Label jLabel6;
    private widget.Label jLabel7;
    private widget.Label jLabel8;
    private widget.Label jLabel9;
    private widget.Label LCount;
    private widget.Label LPilih;
    private widget.PanelBiasa PanelDetail;
    private widget.panelisi panelGlass1;
    private widget.panelisi panelGlass2;
    private widget.panelisi panelGlass3;
    private widget.panelisi panelGlass4;
    private widget.PanelBiasa PanelRinci;
    private widget.ScrollPane ScrollDaftar;
    private widget.ScrollPane ScrollItem;
    private widget.ScrollPane ScrollKet;
    private widget.ScrollPane ScrollKronologi;
    private widget.ScrollPane ScrollObat;
    private widget.ScrollPane ScrollTindakan;
    private widget.TabPane TabHapus;
    private widget.TextBox TAlasan;
    private widget.Table tbDaftar;
    private widget.Table tbItem;
    private widget.Table tbObat;
    private widget.Table tbTindakan;
    private widget.TextBox TCari;
    private widget.TextBox TCariItem;
    private widget.Tanggal Tgl1;
    private widget.Tanggal Tgl2;
    private widget.TextArea TKeterangan;
    private widget.TextArea TKronologi;
    private widget.TextBox TMenyetujui;
    private widget.TextBox TNoRw;
    private widget.TextBox TPasien;
    // End of variables declaration//GEN-END:variables

    // ---------------- dibuka dari form lain ----------------

    /** Buka form untuk satu kunjungan. kunci = "tabel|kode|tgl|jam" item yang langsung dicentang. */
    public static void buka(Component asal, String noRawat, Collection<String> kunci) {
        buka(asal, noRawat, kunci, "Semua");
    }

    private static void buka(Component asal, String noRawat, Collection<String> kunci, String saring) {
        java.awt.Window w = asal instanceof java.awt.Window ? (java.awt.Window) asal : SwingUtilities.getWindowAncestor(asal);
        DlgPengajuanHapus dlg = new DlgPengajuanHapus(null, true);
        // dari menu utama asal = PanelUtama: popup hanya di area kerja, menu dan toolbar tetap terlihat
        Component area = asal instanceof javax.swing.JPanel ? asal : w;
        java.awt.Dimension luas = area == null ? java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().getSize() : area.getSize();
        dlg.setSize(luas.width - 20, luas.height - 20);
        dlg.setLocationRelativeTo(area);
        dlg.CmbTampil.setSelectedItem(saring);
        if (!noRawat.trim().equals("")) dlg.setNoRawat(noRawat.trim(), kunci);
        dlg.setVisible(true);
    }

    /** Pasang "Ajukan Hapus" paling atas di menu klik kanan daftar pasien. kolom = kolom No.Rawat di tabel. */
    /** Untuk popup yang tidak punya sub menu Hapus Data: Ajukan Hapus ditaruh paling atas. */
    public static void pasangMenu(javax.swing.JPopupMenu menu, JTable tabel, int kolom) {
        pasangMenu(menu, tabel, kolom, "Semua");
    }

    /** Ajukan Hapus paling atas di sub menu Hapus Data. */
    public static void pasangMenu(javax.swing.JMenu menu, JTable tabel, int kolom) {
        menu.insert(menuAjukan(tabel, kolom, "Semua"), 0);
    }

    /** Untuk daftar hasil lab/radiologi: form langsung menyaring saring ("Laboratorium"/"Radiologi"), No.Rawat dicari di baris judulnya. */
    public static void pasangMenu(javax.swing.JPopupMenu menu, JTable tabel, int kolom, String saring) {
        menu.insert(menuAjukan(tabel, kolom, saring), 0);
    }

    private static widget.MenuItem menuAjukan(JTable tabel, int kolom, String saring) {
        widget.MenuItem mn = new widget.MenuItem();
        mn.setBackground(new Color(255, 255, 254));
        mn.setForeground(new Color(50, 50, 50));
        mn.setFont(new java.awt.Font("Tahoma", 0, 12));
        mn.setIcon(new javax.swing.ImageIcon(DlgPengajuanHapus.class.getResource("/picture/stop_f2.png")));
        mn.setText("Ajukan Hapus");
        mn.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        mn.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
        mn.setName("MnAjukanHapus");
        mn.setPreferredSize(new java.awt.Dimension(200, 26));
        mn.addActionListener(evt -> {
            int r = tabel.getSelectedRow();
            if (!saring.equals("Semua")) while (r > 0 && !isi(tabel, r, kolom).matches("[0-9]{4}/.*|>>")) r--;
            String no = isi(tabel, r, kolom).replace(">>", "");
            if (no.equals("")) {
                JOptionPane.showMessageDialog(tabel, "Maaf, Silahkan anda pilih dulu pasien...!!!");
                return;
            }
            buka(tabel, no, new ArrayList<>(), saring);
        });
        return mn;
    }

    private static String isi(JTable t, int r, int k) {
        return r < 0 || t.getValueAt(r, k) == null ? "" : t.getValueAt(r, k).toString().trim();
    }

    /** Dipanggil setelah tombol Hapus menolak data lewat 2x24 jam. kunci[i] = "no.rawat|tabel|kode|tgl|jam" semua baris yang dicoba dihapus. */
    public static void tawarkan(Component asal, List<String> kunci) {
        String noRawat = "";
        List<String> pilih = new ArrayList<>();
        for (String s : kunci) {
            String[] b = s.split("\\|", 2);
            if (noRawat.equals("")) noRawat = b[0];
            if (noRawat.equals(b[0])) pilih.add(b[1]);
        }
        if (noRawat.equals("") || JOptionPane.showConfirmDialog(asal, "Data yang lewat 2 x 24 jam harus dihapus lewat pengajuan.\nBuat pengajuan hapus sekarang?",
                "Pengajuan Hapus Data", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        buka(asal, noRawat, pilih);
    }

    public final void setNoRawat(String no, Collection<String> kunci) {
        noRawat = "";
        semua = new ArrayList<>();
        dipilih.clear();
        TNoRw.setText(no);
        TPasien.setText("");
        if (!no.equals("")) {
            jalankan(() -> {
                PengajuanHapus.siapkan();
                String[] p = PengajuanHapus.pasien(no);
                if (p == null) throw new Exception("No.Rawat " + no + " tidak ditemukan.");
                semua = PengajuanHapus.daftarItem(no);
                noRawat = no;
                TPasien.setText(p[0] + " " + p[1]);
                for (PengajuanHapus.Item i : semua) {
                    if (i.diajukan.equals("") && i.lewat48Jam() && kunci.contains(i.tabel + "|" + i.kode + "|" + i.tgl + "|" + i.jam)) dipilih.add(i.kunci());
                }
                semua.sort(java.util.Comparator.comparing((PengajuanHapus.Item i) -> i.tgl).thenComparing(DlgPengajuanHapus::kelompok).thenComparing(i -> i.nama.toLowerCase()).thenComparing(i -> i.jam));
            });
        }
        tampilItem();
        muatPetugasInput();
        for (int r = 0; r < tampil.size(); r++) {
            if (!tampil.get(r).judul && dipilih.contains(tampil.get(r).isi.get(0).kunci())) { // gulir ke item pertama yang sudah tercentang
                java.awt.Rectangle kotak = tbItem.getCellRect(Math.max(0, r - 1), 0, true);
                SwingUtilities.invokeLater(() -> {
                    kotak.height = Math.max(kotak.height, ScrollItem.getViewport().getHeight());
                    tbItem.scrollRectToVisible(kotak);
                });
                break;
            }
        }
    }

    /** Lengkapi lokasi obat dengan nama petugas yang menginput, mis. "Apotik - Avelina". Dimuat di latar karena pencariannya beberapa detik. */
    private void muatPetugasInput() {
        List<PengajuanHapus.Item> milik = semua;
        String no = noRawat;
        if (milik.stream().noneMatch(PengajuanHapus.Item::obat)) return;
        Thread t = new Thread(() -> {
            try {
                java.util.Map<String, String> petugas = PengajuanHapus.petugasInput(no);
                SwingUtilities.invokeLater(() -> {
                    if (semua != milik) return; // sudah pindah kunjungan atau ditampilkan ulang
                    for (PengajuanHapus.Item i : milik) {
                        String p = i.obat() ? petugas.get(i.tabel + "|" + i.kode + "|" + i.tgl + "|" + i.jam) : null;
                        if (p != null) i.pelaksana += (i.pelaksana.equals("") ? "" : " - ") + p;
                    }
                    boolean awal = memuat;
                    memuat = true;
                    for (int r = 0; r < tampil.size(); r++) if (!tampil.get(r).judul) tmItem.setValueAt(tampil.get(r).isi.get(0).pelaksana, r, K_PELAKSANA);
                    memuat = awal;
                });
            } catch (Exception e) {
                System.out.println("Notif Petugas Input Obat : " + e);
            }
        }, "petugas-input-obat");
        t.setDaemon(true);
        t.start();
    }

    // ---------------- tampil ----------------

    private void tampilItem() {
        if (tbItem.isEditing()) tbItem.getCellEditor().stopCellEditing();
        memuat = true;
        String cari = TCariItem.getText().trim().toLowerCase();
        int saring = CmbTampil.getSelectedIndex();
        tampil.clear();
        tmItem.setRowCount(0);
        List<Baris> grup = new ArrayList<>();
        String grupAkhir = "";
        for (PengajuanHapus.Item i : semua) {
            if ((saring == 1 && !i.lewat48Jam()) || (saring == 2 && !obat(i)) || (saring >= 3 && saring <= 5 && kelompok(i) != saring - 3) || (saring == 6 && !dipilih.contains(i.kunci()))
                    || !(i.nama + " " + i.pelaksana).toLowerCase().contains(cari)) continue;
            String g = i.tgl + kelompok(i);
            if (!g.equals(grupAkhir)) grup.add(new Baris(true));
            grupAkhir = g;
            grup.get(grup.size() - 1).isi.add(i);
        }
        for (Baris g : grup) {
            double total = 0;
            for (PengajuanHapus.Item i : g.isi) total += i.total;
            tampil.add(g);
            tmItem.addRow(new Object[]{false, g.isi.get(0).tgl, "", GRUP[kelompok(g.isi.get(0))], "", "", "", "", rp.format(total), "", ""});
            for (PengajuanHapus.Item i : g.isi) {
                Baris b = new Baris(false);
                b.isi.add(i);
                tampil.add(b);
                tmItem.addRow(new Object[]{false, i.tgl, i.jam, i.jenis, i.nama, i.pelaksana, jumlah.format(i.jml), i.jmlBaru == null ? "" : jumlah.format(i.jmlBaru), rp.format(i.total), i.kode, keterangan(i)});
            }
        }
        segarkanCentang();
        memuat = false;
        hitungPilihan();
    }

    private String keterangan(PengajuanHapus.Item i) {
        if (!i.diajukan.equals("")) return "Sedang diajukan " + i.diajukan;
        if (i.jmlBaru != null) return "Jumlah diubah " + jumlah.format(i.jml) + " jadi " + jumlah.format(i.jmlBaru);
        if (dipilih.contains(i.kunci())) return "Dihapus";
        return i.lewat48Jam() ? "Lewat 2x24 jam" : "Masih bisa dihapus langsung";
    }

    /** Kolom Jml Jadi diketik: angka = ubah jumlah (ikut tercentang), 0 = hapus, kosong = batal ubah. */
    private void ubahJumlah(int r) {
        PengajuanHapus.Item i = tampil.get(r).isi.get(0);
        String s = tmItem.getValueAt(r, K_JADI) == null ? "" : tmItem.getValueAt(r, K_JADI).toString().trim().replace(',', '.');
        String pesan = null;
        if (!s.equals("") && !s.matches("[0-9]{1,6}([.][0-9]{1,2})?")) {
            pesan = "Jml Jadi harus angka, misalnya 10 atau 2,5.";
        } else {
            i.jmlBaru = null;
            double n = s.equals("") ? -1 : Double.parseDouble(s);
            if (n < 0 || Math.abs(n - i.jml) < 0.001) dipilih.remove(i.kunci()); else dipilih.add(i.kunci());
            if (n > 0 && dipilih.contains(i.kunci())) i.jmlBaru = n;
        }
        segarkanCentang();
        hitungPilihan();
        if (pesan != null) JOptionPane.showMessageDialog(this, pesan);
    }

    /** Samakan centang, Jml Jadi & keterangan judul grup dengan daftar pilihan. Judul tercentang bila semua isinya terpilih. */
    private void segarkanCentang() {
        boolean awal = memuat;
        memuat = true;
        for (int r = 0; r < tampil.size(); r++) {
            Baris b = tampil.get(r);
            int n = 0;
            for (PengajuanHapus.Item i : b.isi) if (dipilih.contains(i.kunci())) n++;
            Boolean centang = n > 0 && n == b.bisaDipilih().size();
            if (!centang.equals(tmItem.getValueAt(r, K_PILIH))) tmItem.setValueAt(centang, r, K_PILIH);
            if (b.judul) {
                String ket = b.isi.size() + " item" + (n > 0 ? ", " + n + " dipilih" : "");
                if (!ket.equals(tmItem.getValueAt(r, K_NAMA))) tmItem.setValueAt(ket, r, K_NAMA);
            } else {
                PengajuanHapus.Item i = b.isi.get(0);
                String jadi = i.jmlBaru == null ? "" : jumlah.format(i.jmlBaru), ket = keterangan(i);
                if (!jadi.equals(tmItem.getValueAt(r, K_JADI))) tmItem.setValueAt(jadi, r, K_JADI);
                if (!ket.equals(tmItem.getValueAt(r, K_KET))) tmItem.setValueAt(ket, r, K_KET);
            }
        }
        memuat = awal;
    }

    private List<PengajuanHapus.Item> itemDipilih() {
        if (tbItem.isEditing()) tbItem.getCellEditor().stopCellEditing();
        List<PengajuanHapus.Item> hasil = new ArrayList<>();
        for (PengajuanHapus.Item i : semua) if (dipilih.contains(i.kunci())) hasil.add(i);
        return hasil;
    }

    private void hitungPilihan() {
        double total = 0;
        int n = 0, ubah = 0;
        for (PengajuanHapus.Item i : semua) if (dipilih.contains(i.kunci())) { n++; total += i.selisih(); if (i.jmlBaru != null) ubah++; }
        LPilih.setText(n + " item dipilih" + (n == 0 ? "" : " (" + (n - ubah) + " hapus, " + ubah + " ubah jumlah), tagihan " + berubah(total)));
    }

    private String berubah(double selisih) {
        return (selisih > 0 ? "bertambah" : "berkurang") + " Rp " + rp.format(Math.abs(selisih));
    }

    private String ringkas(List<PengajuanHapus.Item> items) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < items.size() && i < 10; i++) s.append("\n- ").append(items.get(i).tgl).append("  ").append(items.get(i).nama).append(items.get(i).jmlBaru == null ? " : hapus" : " : " + jumlah.format(items.get(i).jml) + " jadi " + jumlah.format(items.get(i).jmlBaru));
        return s + (items.size() > 10 ? "\n... dan " + (items.size() - 10) + " item lain" : "");
    }

    private void tampilDaftar() {
        jalankan(() -> {
            PengajuanHapus.siapkan();
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
            daftar = PengajuanHapus.daftarPengajuan(f.format(Tgl1.getDate()), f.format(Tgl2.getDate()), CmbStatus.getSelectedItem().toString(), CmbJenis.getSelectedItem().toString(), TCari.getText(), penyetuju);
            tmDaftar.setRowCount(0);
            for (String[] b : daftar) tmDaftar.addRow(new Object[]{b[0], menit(b[1]), b[2], b[3], b[4], b[5], b[6], b[15], b[8], rp.format(Double.parseDouble(b[9])), b[10], b[11], menit(b[12]), b[16], b[17]});
            LCount.setText("" + daftar.size());
        });
        tampilDetail();
    }

    /** "2026-12-27 21:24:50.0" menjadi "2026-12-27 21:24" */
    private static String menit(String waktu) {
        return waktu.length() > 16 ? waktu.substring(0, 16) : waktu;
    }

    private void tampilDetail() {
        tmTindakan.setRowCount(0);
        tmObat.setRowCount(0);
        TKeterangan.setText("");
        int r = tbDaftar.getSelectedRow();
        if (r >= 0 && r < daftar.size()) {
            String[] h = daftar.get(r);
            TKeterangan.setText("Kronologi: " + h[7] + (h[13].equals("") ? "" : "\nCatatan keputusan: " + h[13]));
            TKeterangan.setCaretPosition(0);
            jalankan(() -> {
                for (String[] b : PengajuanHapus.detail(h[0])) (b[0].startsWith("Obat") || b[0].equals("Resep Pulang") ? tmObat : tmTindakan).addRow(new Object[]{b[1], b[3], jumlah.format(Double.parseDouble(b[5])),
                    b[6].equals("") ? "Hapus" : jumlah.format(Double.parseDouble(b[6])), rp.format(Double.parseDouble(b[7])), b[4], b[2], b[0], b[8]});
            });
        }
        aturTombol();
    }

    private void aturTombol() {
        boolean buat = TabHapus.getSelectedIndex() == 0;
        int r = tbDaftar.getSelectedRow();
        String[] h = !buat && r >= 0 && r < daftar.size() ? daftar.get(r) : null;
        boolean menunggu = h != null && h[10].equals(PengajuanHapus.MENUNGGU);
        BtnAjukan.setEnabled(buat);
        BtnCetak.setEnabled(h != null);
        BtnBatalkan.setEnabled(menunggu && h[14].equalsIgnoreCase(akses.getkode()));
        BtnSetujui.setEnabled(menunggu);
        BtnTolak.setEnabled(menunggu);
    }

    private String[] terpilih() {
        int r = tbDaftar.getSelectedRow();
        if (r < 0 || r >= daftar.size()) {
            JOptionPane.showMessageDialog(this, "Pilih dulu pengajuan di tab Daftar Pengajuan.");
            return null;
        }
        return daftar.get(r);
    }

    private void pilihPengajuan(String no) {
        for (int r = 0; r < tmDaftar.getRowCount(); r++) {
            if (tmDaftar.getValueAt(r, D_NO).equals(no)) {
                tbDaftar.setRowSelectionInterval(r, r);
                tbDaftar.scrollRectToVisible(tbDaftar.getCellRect(r, 0, true));
            }
        }
    }

    /** Setelah keputusan: muat ulang daftar dan item kunjungan yang sedang dibuka. */
    private void segarkan(String no) {
        tampilDaftar();
        pilihPengajuan(no);
        if (!noRawat.equals("")) setNoRawat(noRawat, new ArrayList<>());
    }

    /** Ekspresi SQL tanggal Indonesia, mis. 28 Desember 2026 */
    private static String tglIndo(String kolom) {
        return "concat(day(" + kolom + "),' ',elt(month(" + kolom + "),'Januari','Februari','Maret','April','Mei','Juni','Juli','Agustus','September','Oktober','November','Desember'),' ',year(" + kolom + "))";
    }

    private void cetak(String no) {
        Map<String, Object> param = new HashMap<>();
        param.put("namars", akses.getnamars());
        param.put("alamatrs", akses.getalamatrs());
        param.put("kotars", akses.getkabupatenrs());
        param.put("propinsirs", akses.getpropinsirs());
        param.put("kontakrs", akses.getkontakrs());
        param.put("emailrs", akses.getemailrs());
        param.put("menyetujui", TMenyetujui.getText().trim());
        param.put("logo", Sequel.cariGambar("select setting.logo from setting"));
        Valid.MyReportqry("RSPKrptPengajuanHapus.jasper", "report", "::[ Surat Kronologi Pengajuan Hapus Data ]::",
                "select h.no_pengajuan,concat(" + tglIndo("h.tgl_pengajuan") + ",' ',date_format(h.tgl_pengajuan,'%H:%i')) as tgl_pengajuan," + tglIndo("h.tgl_pengajuan") + " as tanggal,h.no_rawat,h.no_rkm_medis,h.nm_pasien,"
                + "h.nm_pemohon,h.kd_pemohon,h.alasan,h.kronologi,d.nama," + tglIndo("d.tgl_perawatan") + " as waktu,"
                + "d.jml,if(d.jml_baru is null,'Hapus',concat(d.jml_baru)) as jadi from pengajuan_hapus h inner join pengajuan_hapus_detail d on d.no_pengajuan=h.no_pengajuan where h.no_pengajuan='" + no + "' order by d.tgl_perawatan,d.no_urut", param);
    }

    private interface Kerja { void jalan() throws Exception; }

    private void jalankan(Kerja k) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        String pesan = null;
        try {
            k.jalan();
        } catch (Exception e) {
            System.out.println("Notif Pengajuan Hapus : " + e);
            pesan = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
        if (pesan != null) JOptionPane.showMessageDialog(this, pesan);
    }
}
