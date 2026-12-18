package keuangan;

import fungsi.WarnaTable;
import java.awt.Cursor;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.event.TableModelEvent;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Popup proses penyesuaian tarif Lab & Radiologi pasien: ke tarif kelas kamar inap
 * (dari Billing Ranap) atau kembali ke tarif tanpa kelas (saat Hapus Data Salah kamar inap).
 * Proses berjalan di thread terpisah, log & progres tampil langsung di popup.
 */
public class DlgUpdateTarifKelas extends javax.swing.JDialog {
    private final UpdateTarifKelasLabRad update=new UpdateTarifKelasLabRad();
    private String norawat="";
    private boolean keRalan=false,berjalan=false,isiTabel=false,isiKelas=false;
    private String kelasKamar="";
    private Runnable setelahSelesai;
    private final DefaultTableModel tabMode;
    private final List<UpdateTarifKelasLabRad.Banding> baris=new ArrayList<>();

    /** Creates new form DlgUpdateTarifKelas
     * @param parent
     * @param modal */
    public DlgUpdateTarifKelas(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        this.setSize(1100,600);

        Object[] judul={"P","Jenis","Tgl.Periksa","Pemeriksaan / Tindakan","Status","Kode Sekarang","Tarif Sekarang",
                        "Kode Tujuan","Tarif Tujuan","Selisih","Keterangan"};
        tabMode=new DefaultTableModel(null,judul){
            @Override public boolean isCellEditable(int rowIndex, int colIndex){
                return colIndex==0&&!berjalan&&rowIndex<baris.size()&&baris.get(rowIndex).bisaDipilih;
            }
            @Override public Class<?> getColumnClass(int columnIndex){
                return columnIndex==0?Boolean.class:Object.class;
            }
        };
        tbBanding.setModel(tabMode);
        tbBanding.setPreferredScrollableViewportSize(new Dimension(500,500));
        tbBanding.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        int[] lebar={25,150,120,220,110,100,100,100,100,90,330};
        for(int i=0;i<lebar.length;i++){
            tbBanding.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
        tbBanding.setDefaultRenderer(Object.class,new WarnaTable());
        DefaultTableCellRenderer kanan=new DefaultTableCellRenderer();
        kanan.setHorizontalAlignment(SwingConstants.RIGHT);
        for(int i:new int[]{6,8,9}){
            tbBanding.getColumnModel().getColumn(i).setCellRenderer(kanan);
        }
        tabMode.addTableModelListener(e -> {
            if(!isiTabel&&(e.getColumn()==0||e.getColumn()==TableModelEvent.ALL_COLUMNS)){
                hitungTotal();
            }
        });
        // baris yang tidak bisa dicentang: tampilkan alasannya (kolom Keterangan sering tertutup di kanan)
        tbBanding.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                int row=tbBanding.rowAtPoint(e.getPoint());
                if(row<0||berjalan||tbBanding.columnAtPoint(e.getPoint())!=0){
                    return;
                }
                int i=tbBanding.convertRowIndexToModel(row);
                if(i<baris.size()&&!baris.get(i).bisaDipilih){
                    UpdateTarifKelasLabRad.Banding b=baris.get(i);
                    javax.swing.JOptionPane.showMessageDialog(DlgUpdateTarifKelas.this,
                            b.jenis+" : "+b.nama+"\n\n"+b.keterangan+"\n\nBaris ini hanya keterangan, tidak bisa dicentang.",
                            "Keterangan",javax.swing.JOptionPane.INFORMATION_MESSAGE);
                }
            }
        });

        update.setPantau(new UpdateTarifKelasLabRad.Pantau() {
            @Override
            public void tulis(String pesan) {
                SwingUtilities.invokeLater(() -> {
                    TLog.append(pesan+"\n");
                    TLog.setCaretPosition(TLog.getDocument().getLength());
                });
            }

            @Override
            public void progres(int ke,int total) {
                // kemajuan per pemeriksaan ditampilkan di LblStatus
                SwingUtilities.invokeLater(() -> LblStatus.setText("Memproses "+ke+" dari "+total));
            }
        });
    }

    /**
     * @param norawat no. rawat pasien
     * @param pasien  teks nama pasien untuk ditampilkan
     * @param keRalan false = ke tarif kelas kamar inap, true = kembali ke tarif tanpa kelas (Ralan)
     */
    public void setData(String norawat,String pasien,boolean keRalan){
        this.norawat=norawat;
        this.keRalan=keRalan;
        LblNoRawat.setText(norawat);
        LblPasien.setText(pasien);
        kelasKamar=keRalan?"":update.cariKelas(norawat);
        isiKelas=true;
        CmbKelas.removeAllItems();
        if(keRalan){
            CmbKelas.addItem("Tanpa Kelas (Ralan)");
        }else{
            for(String k:update.daftarKelas()){
                CmbKelas.addItem(k);
            }
            CmbKelas.setSelectedItem(kelasKamar);
        }
        CmbKelas.setEnabled(!keRalan);
        isiKelas=false;
        update.setKelasTujuan(null);
        ChkResepRalan.setSelected(false);
        update.setObatRalan(false);
        segarkan();
    }

    /** Kelas tujuan yang tampil di pilihan. */
    private String kelasTujuan(){
        return CmbKelas.getSelectedItem()==null?"":CmbKelas.getSelectedItem().toString();
    }

    /** Hitung ulang perbandingan sesuai kelas tujuan terpilih. */
    private void segarkan(){
        tampilBanding();
        int jumlah=0;
        for(UpdateTarifKelasLabRad.Banding b:baris){
            if(b.bisaDipilih){
                jumlah++;
            }
        }
        if(keRalan){
            LblJumlah.setText(jumlah+" pemeriksaan Lab/Radiologi berstatus Ranap");
        }else{
            LblJumlah.setText(jumlah+" item belum bertarif "+kelasTujuan()+" (kamar terakhir : "+kelasKamar+")");
        }
        TLog.setText("");
        TLog.append((keRalan?
                "Pemeriksaan Ranap akan dikembalikan ke tarif & kode tanpa kelas, status diubah menjadi Ralan.\n":
                "Pemeriksaan Lab/Radiologi akan disesuaikan ke tarif & kode "+kelasTujuan()+" berdasarkan nama perawatan, status diubah menjadi Ranap.\n"+
                "Tindakan Ranap kelas lain (mis. pasien pindah kelas) diganti ke kode & tarif "+kelasTujuan()+". Tindakan Ralan tidak diubah.\n"+
                "Harga Obat Ranap dihitung ulang dengan persen Set Harga Obat Ranap (jenis bayar & "+kelasTujuan()+") atau Harga Barang Tetap.\n"+
                "Centang Resep Ralan bila obat/resep IGD/poli juga ikut dipindah ke Ranap dengan harga "+kelasTujuan()+".\n"+
                "Kelas tujuan bisa diganti (mis. dikembalikan ke kelas jatah pasien yang ditempatkan di kamar kelas lain).\n")+
                "Hanya baris yang dicentang (kolom P) yang diproses. Jurnal koreksi dibuat otomatis, master tarif tidak diubah.\n"+
                "Item yang jasa medisnya sudah dibayar akan dilewati.\n\n"+
                (jumlah>0?"Centang item yang mau diupdate di tab Perbandingan Tarif, lalu klik Proses.\n":"Tidak ada item yang perlu diproses.\n"));
        ChkTindakan.setEnabled(!keRalan);
        ChkObat.setEnabled(!keRalan);
        ChkResepRalan.setEnabled(!keRalan);
        BtnKeluar.setEnabled(true);
        LblStatus.setText(jumlah>0?"Siap diproses":"Tidak ada data");
        TabProses.setSelectedIndex(0);
    }

    /** Isi tab Perbandingan Tarif: kode & tarif sekarang vs yang akan dipakai (belum disimpan). */
    private void tampilBanding(){
        isiTabel=true;
        tabMode.setRowCount(0);
        baris.clear();
        for(UpdateTarifKelasLabRad.Banding b:update.bandingkan(norawat,keRalan)){
            baris.add(b);
            tabMode.addRow(new Object[]{
                b.bisaDipilih,b.jenis,b.waktu,b.nama,b.status,b.kdSekarang,rupiah(b.tarifSekarang),
                b.kdTujuan,rupiah(b.tarifTujuan),rupiah(b.tarifTujuan-b.tarifSekarang),b.keterangan
            });
        }
        isiTabel=false;
        ChkLab.setSelected(true);
        ChkRad.setSelected(true);
        ChkTindakan.setSelected(!keRalan);
        ChkObat.setSelected(!keRalan);
        hitungTotal();
    }

    /** Total tarif baris yang dicentang; tombol Proses aktif bila ada yang dicentang. */
    private void hitungTotal(){
        double sekarang=0,tujuan=0;
        int jml=0;
        for(int i=0;i<baris.size();i++){
            if(Boolean.TRUE.equals(tabMode.getValueAt(i,0))){
                sekarang+=baris.get(i).tarifSekarang;
                tujuan+=baris.get(i).tarifTujuan;
                jml++;
            }
        }
        LblTotal.setText(jml==0?"- (belum ada yang dicentang)":
                jml+" dipilih : sekarang "+rupiah(sekarang)+"   ->   "+(keRalan?"Tanpa Kelas ":kelasTujuan()+" ")+rupiah(tujuan)+
                "   (selisih "+rupiah(tujuan-sekarang)+")");
        if(!berjalan){
            BtnProses.setEnabled(jml>0);
        }
    }

    /** Centang / hapus centang semua baris satu kelompok (LAB, RAD, TND). */
    private void pilihKelompok(String kelompok,boolean pilih){
        isiTabel=true;
        for(int i=0;i<baris.size();i++){
            if(baris.get(i).kelompok.equals(kelompok)&&baris.get(i).bisaDipilih){
                tabMode.setValueAt(pilih,i,0);
            }
        }
        isiTabel=false;
        hitungTotal();
    }

    private Set<String> barisDipilih(){
        Set<String> hasil=new HashSet<>();
        for(int i=0;i<baris.size();i++){
            if(Boolean.TRUE.equals(tabMode.getValueAt(i,0))){
                hasil.add(baris.get(i).kunci);
            }
        }
        return hasil;
    }

    private String rupiah(double nilai){
        return String.format("%,.0f",nilai);
    }

    /** Dipanggil di thread layar setelah proses selesai (berhasil maupun gagal). */
    public void setSetelahSelesai(Runnable setelahSelesai){
        this.setelahSelesai=setelahSelesai;
    }

    /** Mulai proses tanpa menunggu tombol Proses ditekan. */
    public void mulai(){
        if(berjalan||norawat.equals("")){
            return;
        }
        if(tbBanding.isEditing()){
            tbBanding.getCellEditor().stopCellEditing();
        }
        final Set<String> dipilih=barisDipilih();
        if(dipilih.isEmpty()){
            JOptionPane.showMessageDialog(null,"Tidak ada item yang dicentang / bisa diupdate..!!");
            return;
        }
        berjalan=true;
        ChkLab.setEnabled(false);
        ChkRad.setEnabled(false);
        ChkTindakan.setEnabled(false);
        ChkObat.setEnabled(false);
        ChkResepRalan.setEnabled(false);
        BtnProses.setEnabled(false);
        BtnKeluar.setEnabled(false);
        TLog.append("\n");
        TabProses.setSelectedIndex(1);
        LblStatus.setText("Memproses...");
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new Thread(() -> {
            boolean ok;
            try {
                ok=keRalan?update.kembalikanTanpaKelas(norawat,dipilih):update.proses(norawat,dipilih);
            } catch (Exception e) {
                System.out.println("Notifikasi Update Tarif Kelas : "+e);
                ok=false;
            }
            final boolean hasil=ok;
            SwingUtilities.invokeLater(() -> selesai(hasil));
        },"UpdateTarifKelas").start();
    }

    private void selesai(boolean ok){
        berjalan=false;
        this.setCursor(Cursor.getDefaultCursor());
        BtnKeluar.setEnabled(true);
        if(ok){
            LblStatus.setText("Selesai");
            TLog.append("\nRINGKASAN\n"+
                    "Lab : "+update.getJmlLab()+" pemeriksaan, Radiologi : "+update.getJmlRad()+" pemeriksaan, Tindakan : "+
                    update.getJmlTindakan()+" tindakan, Obat : "+update.getJmlObat()+" baris, "+update.getJmlKode()+" kode diganti.\n");
            daftar("Tarif tujuan tidak ditemukan (harga & kode tetap) :",update.getTidakDitemukan());
            daftar("Tarif disesuaikan tetapi kode tidak diganti :",update.getKodeTetap());
            daftar("Dilewati (jasa medis sudah dibayar / tidak bisa dipindah) :",update.getDilewati());
            daftar("Item template hasil lab disalin :",update.getTemplateDisalin());
            // yang sudah diproses dikunci, sisa centangan tetap bisa diproses ulang setelah popup dibuka lagi
            isiTabel=true;
            for(int i=0;i<baris.size();i++){
                if(Boolean.TRUE.equals(tabMode.getValueAt(i,0))){
                    baris.get(i).bisaDipilih=false;
                    tabMode.setValueAt("Sudah diproses",i,10);
                }
            }
            isiTabel=false;
        }else{
            LblStatus.setText("Gagal, dibatalkan");
            BtnProses.setEnabled(true);
            ChkLab.setEnabled(true);
            ChkRad.setEnabled(true);
            ChkTindakan.setEnabled(!keRalan);
            ChkObat.setEnabled(!keRalan);
            ChkResepRalan.setEnabled(!keRalan);
        }
        TLog.setCaretPosition(TLog.getDocument().getLength());
        if(setelahSelesai!=null){
            setelahSelesai.run();
        }
    }

    private void daftar(String judul,List<String> isi){
        if(!isi.isEmpty()){
            TLog.append("\n"+judul+"\n- "+String.join("\n- ",isi)+"\n");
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
        panelInfo = new widget.panelisi();
        label1 = new widget.Label();
        LblNoRawat = new widget.Label();
        label2 = new widget.Label();
        LblPasien = new widget.Label();
        label3 = new widget.Label();
        CmbKelas = new widget.ComboBox();
        label4 = new widget.Label();
        LblJumlah = new widget.Label();
        label5 = new widget.Label();
        LblTotal = new widget.Label();
        TabProses = new widget.TabPane();
        scrollPane2 = new widget.ScrollPane();
        tbBanding = new widget.Table();
        scrollPane1 = new widget.ScrollPane();
        TLog = new widget.TextArea();
        panelBawah = new widget.panelisi();
        ChkLab = new widget.CekBox();
        ChkRad = new widget.CekBox();
        ChkTindakan = new widget.CekBox();
        ChkObat = new widget.CekBox();
        ChkResepRalan = new widget.CekBox();
        LblStatus = new widget.Label();
        BtnProses = new widget.Button();
        BtnKeluar = new widget.Button();

        setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Update Tarif Lab, Radiologi, Tindakan & Obat Sesuai Kelas ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        panelInfo.setName("panelInfo"); // NOI18N
        panelInfo.setPreferredSize(new java.awt.Dimension(100, 94));
        panelInfo.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 5));

        label1.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        label1.setText("No.Rawat :");
        label1.setName("label1"); // NOI18N
        label1.setPreferredSize(new java.awt.Dimension(65, 23));
        panelInfo.add(label1);

        LblNoRawat.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblNoRawat.setText("-");
        LblNoRawat.setName("LblNoRawat"); // NOI18N
        LblNoRawat.setPreferredSize(new java.awt.Dimension(140, 23));
        panelInfo.add(LblNoRawat);

        label2.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        label2.setText("Pasien :");
        label2.setName("label2"); // NOI18N
        label2.setPreferredSize(new java.awt.Dimension(60, 23));
        panelInfo.add(label2);

        LblPasien.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblPasien.setText("-");
        LblPasien.setName("LblPasien"); // NOI18N
        LblPasien.setPreferredSize(new java.awt.Dimension(560, 23));
        panelInfo.add(LblPasien);

        label3.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        label3.setText("Tujuan :");
        label3.setName("label3"); // NOI18N
        label3.setPreferredSize(new java.awt.Dimension(65, 23));
        panelInfo.add(label3);

        CmbKelas.setToolTipText("Kelas tarif tujuan, default kelas kamar terakhir. Ganti ke kelas jatah bila pasien ditempatkan di kamar kelas lain");
        CmbKelas.setName("CmbKelas"); // NOI18N
        CmbKelas.setPreferredSize(new java.awt.Dimension(140, 23));
        CmbKelas.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                CmbKelasActionPerformed(evt);
            }
        });
        panelInfo.add(CmbKelas);

        label4.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        label4.setText("Jumlah :");
        label4.setName("label4"); // NOI18N
        label4.setPreferredSize(new java.awt.Dimension(60, 23));
        panelInfo.add(label4);

        LblJumlah.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblJumlah.setText("-");
        LblJumlah.setName("LblJumlah"); // NOI18N
        LblJumlah.setPreferredSize(new java.awt.Dimension(430, 23));
        panelInfo.add(LblJumlah);

        label5.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        label5.setText("Total :");
        label5.setName("label5"); // NOI18N
        label5.setPreferredSize(new java.awt.Dimension(65, 23));
        panelInfo.add(label5);

        LblTotal.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblTotal.setText("-");
        LblTotal.setName("LblTotal"); // NOI18N
        LblTotal.setPreferredSize(new java.awt.Dimension(470, 23));
        panelInfo.add(LblTotal);

        internalFrame1.add(panelInfo, java.awt.BorderLayout.PAGE_START);

        TabProses.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        TabProses.setName("TabProses"); // NOI18N

        scrollPane2.setName("scrollPane2"); // NOI18N
        scrollPane2.setOpaque(true);

        tbBanding.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {},
                {},
                {},
                {}
            },
            new String [] {

            }
        ));
        tbBanding.setToolTipText("Perbandingan kode & tarif sekarang dengan kode & tarif yang akan dipakai");
        tbBanding.setName("tbBanding"); // NOI18N
        scrollPane2.setViewportView(tbBanding);

        TabProses.addTab("Perbandingan Tarif", scrollPane2);

        scrollPane1.setName("scrollPane1"); // NOI18N
        scrollPane1.setOpaque(true);

        TLog.setEditable(false);
        TLog.setColumns(20);
        TLog.setRows(5);
        TLog.setName("TLog"); // NOI18N
        scrollPane1.setViewportView(TLog);

        TabProses.addTab("Log Proses", scrollPane1);

        internalFrame1.add(TabProses, java.awt.BorderLayout.CENTER);

        panelBawah.setName("panelBawah"); // NOI18N
        panelBawah.setPreferredSize(new java.awt.Dimension(100, 56));
        panelBawah.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        ChkLab.setSelected(true);
        ChkLab.setText("Lab");
        ChkLab.setToolTipText("Centang / hapus centang semua pemeriksaan Lab");
        ChkLab.setName("ChkLab"); // NOI18N
        ChkLab.setOpaque(false);
        ChkLab.setPreferredSize(new java.awt.Dimension(60, 23));
        ChkLab.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ChkLabActionPerformed(evt);
            }
        });
        panelBawah.add(ChkLab);

        ChkRad.setSelected(true);
        ChkRad.setText("Radiologi");
        ChkRad.setToolTipText("Centang / hapus centang semua pemeriksaan Radiologi");
        ChkRad.setName("ChkRad"); // NOI18N
        ChkRad.setOpaque(false);
        ChkRad.setPreferredSize(new java.awt.Dimension(90, 23));
        ChkRad.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ChkRadActionPerformed(evt);
            }
        });
        panelBawah.add(ChkRad);

        ChkTindakan.setSelected(true);
        ChkTindakan.setText("Tindakan");
        ChkTindakan.setToolTipText("Centang / hapus centang semua tindakan dokter/perawat Ranap kelas lain");
        ChkTindakan.setName("ChkTindakan"); // NOI18N
        ChkTindakan.setOpaque(false);
        ChkTindakan.setPreferredSize(new java.awt.Dimension(90, 23));
        ChkTindakan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ChkTindakanActionPerformed(evt);
            }
        });
        panelBawah.add(ChkTindakan);

        ChkObat.setSelected(true);
        ChkObat.setText("Obat");
        ChkObat.setToolTipText("Centang / hapus centang semua obat Ranap");
        ChkObat.setName("ChkObat"); // NOI18N
        ChkObat.setOpaque(false);
        ChkObat.setPreferredSize(new java.awt.Dimension(70, 23));
        ChkObat.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ChkObatActionPerformed(evt);
            }
        });
        panelBawah.add(ChkObat);

        ChkResepRalan.setText("Resep Ralan");
        ChkResepRalan.setToolTipText("Ikutkan obat/resep Ralan (IGD/poli sebelum masuk kamar): status jadi Ranap, harga mengikuti Set Harga Obat Ranap kelas tujuan");
        ChkResepRalan.setName("ChkResepRalan"); // NOI18N
        ChkResepRalan.setOpaque(false);
        ChkResepRalan.setPreferredSize(new java.awt.Dimension(110, 23));
        ChkResepRalan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ChkResepRalanActionPerformed(evt);
            }
        });
        panelBawah.add(ChkResepRalan);

        LblStatus.setText("Siap diproses");
        LblStatus.setName("LblStatus"); // NOI18N
        LblStatus.setPreferredSize(new java.awt.Dimension(180, 23));
        panelBawah.add(LblStatus);

        BtnProses.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnProses.setMnemonic('P');
        BtnProses.setText("Proses");
        BtnProses.setToolTipText("Alt+P");
        BtnProses.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        BtnProses.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
        BtnProses.setName("BtnProses"); // NOI18N
        BtnProses.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnProses.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnProsesActionPerformed(evt);
            }
        });
        panelBawah.add(BtnProses);

        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png"))); // NOI18N
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setToolTipText("Alt+K");
        BtnKeluar.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        BtnKeluar.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
        BtnKeluar.setName("BtnKeluar"); // NOI18N
        BtnKeluar.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnKeluar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKeluarActionPerformed(evt);
            }
        });
        panelBawah.add(BtnKeluar);

        internalFrame1.add(panelBawah, java.awt.BorderLayout.PAGE_END);

        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void BtnProsesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnProsesActionPerformed
        mulai();
    }//GEN-LAST:event_BtnProsesActionPerformed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        if(!berjalan){
            dispose();
        }
    }//GEN-LAST:event_BtnKeluarActionPerformed

    private void CmbKelasActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_CmbKelasActionPerformed
        if(isiKelas||keRalan||berjalan||norawat.equals("")){
            return;
        }
        update.setKelasTujuan(kelasTujuan());
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        segarkan();
        this.setCursor(Cursor.getDefaultCursor());
    }//GEN-LAST:event_CmbKelasActionPerformed

    private void ChkObatActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChkObatActionPerformed
        pilihKelompok("OBT",ChkObat.isSelected());
    }//GEN-LAST:event_ChkObatActionPerformed

    private void ChkResepRalanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChkResepRalanActionPerformed
        update.setObatRalan(ChkResepRalan.isSelected());
        segarkan();
    }//GEN-LAST:event_ChkResepRalanActionPerformed

    private void ChkLabActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChkLabActionPerformed
        pilihKelompok("LAB",ChkLab.isSelected());
    }//GEN-LAST:event_ChkLabActionPerformed

    private void ChkRadActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChkRadActionPerformed
        pilihKelompok("RAD",ChkRad.isSelected());
    }//GEN-LAST:event_ChkRadActionPerformed

    private void ChkTindakanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChkTindakanActionPerformed
        pilihKelompok("TND",ChkTindakan.isSelected());
    }//GEN-LAST:event_ChkTindakanActionPerformed

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnKeluar;
    private widget.Button BtnProses;
    private widget.CekBox ChkLab;
    private widget.CekBox ChkRad;
    private widget.CekBox ChkObat;
    private widget.CekBox ChkResepRalan;
    private widget.CekBox ChkTindakan;
    private widget.ComboBox CmbKelas;
    private widget.Label LblJumlah;
    private widget.Label LblNoRawat;
    private widget.Label LblPasien;
    private widget.Label LblStatus;
    private widget.Label LblTotal;
    private widget.TextArea TLog;
    private widget.TabPane TabProses;
    private widget.InternalFrame internalFrame1;
    private widget.Label label1;
    private widget.Label label2;
    private widget.Label label3;
    private widget.Label label4;
    private widget.Label label5;
    private widget.panelisi panelBawah;
    private widget.panelisi panelInfo;
    private widget.ScrollPane scrollPane1;
    private widget.ScrollPane scrollPane2;
    private widget.Table tbBanding;
    // End of variables declaration//GEN-END:variables
}
