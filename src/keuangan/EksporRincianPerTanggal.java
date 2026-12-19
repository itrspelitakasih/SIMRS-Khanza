package keuangan;

import fungsi.koneksiDB;
import java.awt.Component;
import java.awt.Cursor;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.TableModel;

/**
 * RSPK: ekspor rincian billing (Ralan / Ranap) ke Excel TANPA diskon. Billing ranap diawali sheet "Per Kelompok"
 * (susunan nota PAMA lewat NotaPAMAExcel: Laboratorium, EKG, Radiologi, USG, Obat-obatan, Alkes & BHP, Pelayanan Medis,
 * Lain-lain; di dalamnya per tanggal). Sheet lain:
 * 1. "Per Tanggal": tindakan, lab, radiologi, operasi, obat, retur & resep pulang dikelompokkan per tanggal
 *    (dibaca langsung dari tabel transaksi karena tabel billing tidak menyimpan tanggal), lalu biaya tanpa
 *    tanggal (registrasi, kamar, tambahan, potongan non-diskon, service, obat langsung, PPN obat) dari tabel billing.
 *    Bila totalnya berbeda dengan rincian billing, selisihnya ditulis supaya mudah dicek.
 * 2. "Pasca Rawat Inap" (hanya billing ralan): format klaim asuransi Perincian Biaya Pasca Rawat Inap.
 * 3. "Rincian": isi tabel billing utuh tanpa diskon (format lama tombol Ekspor Rincian billing ranap).
 * 4. "Tanpa Potongan": isi tabel billing tanpa SEMUA baris Potongan (diskon maupun potongan lain) dan angka apa adanya
 *    dengan 2 desimal (tanpa pembulatan tampilan).
 * 5. "Diskon Obat" (billing ranap dengan diskon obat): diskon tiap obat 2 desimal vs diskon per item Nota PAMA Setelah Diskon
 *    (dibulatkan), selisih per obat dan total, serta diskon yang tercatat di billing (lihat NotaPAMAExcel).
 */
public final class EksporRincianPerTanggal {
    private static final String TANPA_TANGGAL="~";
    private static final String[] URUTAN_KELOMPOK={
        "Tindakan","Laboratorium","Radiologi","Operasi","Obat & BHP","Alkes & BHP","Obat, Alkes & BHP Operasi","Retur Obat","Resep Pulang",
        "Tambahan Biaya" // RSPK 20261219: Biaya Tambahan yang diberi tanggal
    };
    /** status baris billing yang kolom Tambahan-nya (ketikan kasir) tidak ikut terbaca dari tabel transaksi */
    private static final Set<String> STATUS_TAMBAHAN_KASIR=new HashSet<>(Arrays.asList(
        "Ralan Dokter","Ralan Dokter Paramedis","Ralan Paramedis","Ranap Dokter","Ranap Dokter Paramedis","Ranap Paramedis","Radiologi"
    ));
    /** status baris billing yang tidak punya tanggal transaksi */
    private static final Set<String> STATUS_LAIN=new HashSet<>(Arrays.asList(
        "Registrasi","Kamar","Harian","Tambahan","Service"
    ));
    private static final String BIAYA_OPERASI="(operasi.biayaoperator1+operasi.biayaoperator2+operasi.biayaoperator3+operasi.biayaasisten_operator1+"+
        "operasi.biayaasisten_operator2+operasi.biayaasisten_operator3+operasi.biayainstrumen+operasi.biayadokter_anak+"+
        "operasi.biayaperawaat_resusitas+operasi.biayadokter_anestesi+operasi.biayaasisten_anestesi+operasi.biayaasisten_anestesi2+"+
        "operasi.biayabidan+operasi.biayabidan2+operasi.biayabidan3+operasi.biayaperawat_luar+operasi.biayaalat+operasi.biayasewaok+"+
        "operasi.akomodasi+operasi.bagian_rs+operasi.biaya_omloop+operasi.biaya_omloop2+operasi.biaya_omloop3+operasi.biaya_omloop4+"+
        "operasi.biaya_omloop5+operasi.biayasarpras+operasi.biaya_dokter_pjanak+operasi.biaya_dokter_umum)";

    private static final class Baris {
        final String ket,item;
        final double harga,jml,tambahan,total;
        /** nama tindakan tanpa nama dokter, untuk judul kolom sheet Pasca Rawat Inap */
        final String nama;
        Baris(String ket,String item,double harga,double jml,double tambahan,double total){
            this(ket,item,item,harga,jml,tambahan,total);
        }
        Baris(String ket,String item,String nama,double harga,double jml,double tambahan,double total){
            this.ket=ket;this.item=item;this.nama=nama;this.harga=harga;this.jml=jml;this.tambahan=tambahan;this.total=total;
        }
    }

    private final Connection koneksi=koneksiDB.condb();
    private final boolean ranapMode;
    /** null = tanpa filter status (billing ralan), selain itu pola LIKE kolom status seperti billing ranap */
    private final String polaStatus;
    private final boolean ralan,ranap;
    /** tanggal (yyyy-MM-dd) -> kelompok -> baris */
    private final TreeMap<String,Map<String,List<Baris>>> perTanggal=new TreeMap<>();
    /** RSPK 20261219: no. rawat yang dikumpulkan (ibu & bayi), untuk mencari tanggal operasi */
    private final List<String> daftarRawat=new ArrayList<>();

    private EksporRincianPerTanggal(String jenis,boolean ralan,boolean ranap){
        this.ranapMode=jenis.equals("Ranap");
        if(ranapMode){
            this.ralan=ralan;
            this.ranap=ranap;
            polaStatus=(ralan&&ranap)?"%%":(ralan?"%Ralan%":(ranap?"%Ranap%":"%Kosong%"));
        }else{
            this.ralan=true;
            this.ranap=false;
            polaStatus=null;
        }
    }

    /**
     * Tombol Ekspor Rincian: pilih file, tulis Excel (Per Tanggal + Rincian), lalu buka file.
     * @param jenis "Ralan" atau "Ranap"
     * @param noRawatBayi no. rawat bayi gabung (ranap), "" bila tidak ada
     * @param ralan,ranap centang Ralan/Ranap di billing ranap (diabaikan untuk billing ralan)
     * @param m model tabel billing (kolom 1 keterangan, 2 item, 4-7 angka, 8 status)
     */
    public static void ekspor(Component induk,String jenis,String noRawat,String noRawatBayi,boolean ralan,boolean ranap,
            TableModel m,String[][] identitas,String namaPasien){
        String judulJenis=jenis.equals("Ranap")?"Rawat Inap":"Rawat Jalan";
        JFileChooser pilih=new JFileChooser();
        pilih.setDialogTitle("Simpan Rincian "+judulJenis+" (Excel)");
        pilih.setFileFilter(new FileNameExtensionFilter("Excel (*.xls)","xls"));
        pilih.setSelectedFile(new File("Rincian "+jenis+" "+noRawat.replaceAll("[^0-9A-Za-z]","")+" "+
                namaPasien.trim().replaceAll("[\\\\/:*?\"<>|]","")+".xls"));
        if(pilih.showSaveDialog(induk)!=JFileChooser.APPROVE_OPTION){
            return;
        }
        File file=pilih.getSelectedFile();
        if(!file.getName().toLowerCase().endsWith(".xls")){
            file=new File(file.getParentFile(),file.getName()+".xls");
        }
        if(file.exists()&&(JOptionPane.showConfirmDialog(null,"File "+file.getName()+" sudah ada, timpa?","Konfirmasi",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)){
            return;
        }
        induk.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            EksporRincianPerTanggal ekspor=new EksporRincianPerTanggal(jenis,ralan,ranap);
            ekspor.kumpulkanSemua(noRawat,"");
            if(ekspor.ranapMode&&(noRawatBayi!=null)&&!noRawatBayi.equals("")){
                ekspor.kumpulkanSemua(noRawatBayi," (Bayi)");
            }
            double[] hasil;
            try (org.apache.poi.hssf.usermodel.HSSFWorkbook wb=new org.apache.poi.hssf.usermodel.HSSFWorkbook();
                 java.io.FileOutputStream out=new java.io.FileOutputStream(file)) {
                Gaya g=new Gaya(wb);
                // RSPK: billing ranap -> sheet pertama seperti nota PAMA (per kelompok, di dalamnya per tanggal)
                org.apache.poi.ss.usermodel.Sheet shKelompok=ekspor.ranapMode?wb.createSheet("Per Kelompok"):null;
                org.apache.poi.ss.usermodel.Sheet shTanggal=wb.createSheet("Per Tanggal");
                // RSPK: billing ralan juga menghasilkan format klaim asuransi "Perincian Biaya Pasca Rawat Inap"
                org.apache.poi.ss.usermodel.Sheet shPasca=ekspor.ranapMode?null:wb.createSheet("Pasca Rawat Inap");
                org.apache.poi.ss.usermodel.Sheet shRincian=wb.createSheet("Rincian");
                org.apache.poi.ss.usermodel.Sheet shTanpaPotongan=wb.createSheet("Tanpa Potongan");
                double[] rincian=tulisRincian(shRincian,g,m,identitas,"RINCIAN BIAYA "+judulJenis.toUpperCase()+" (TANPA DISKON)");
                tulisRincian(shTanpaPotongan,new Gaya(wb,"#,##0.00"),m,identitas,
                        "RINCIAN BIAYA "+judulJenis.toUpperCase()+" (TANPA POTONGAN, TANPA PEMBULATAN)",true);
                double totalTanggal=ekspor.tulisPerTanggal(shTanggal,g,m,identitas,
                        "RINCIAN BIAYA "+judulJenis.toUpperCase()+" PER TANGGAL (TANPA DISKON)",rincian[0]);
                if(shPasca!=null){
                    ekspor.tulisPascaRanap(wb,shPasca,m,identitas);
                }
                if(shKelompok!=null){
                    // susunan & kelompok sama dengan nota PAMA (EKG, USG, Pelayanan Medis, Lain-lain/Biaya Perawatan)
                    NotaPAMAExcel.tulis(ekspor.koneksi,wb,shKelompok,noRawat,m,identitas,
                        "PERINCIAN BIAYA "+judulJenis.toUpperCase()+" (TANPA DISKON)",rincian[0]);
                }
                hasil=new double[]{totalTanggal,rincian[0],rincian[1]};
                wb.write(out);
            }
            induk.setCursor(Cursor.getDefaultCursor());
            double selisih=hasil[0]-hasil[1];
            JOptionPane.showMessageDialog(null,"Rincian tersimpan di:\n"+file.getAbsolutePath()+
                    "\n\nTotal tanpa diskon : "+angka(hasil[1])+
                    (hasil[2]!=0?"\nDiskon yang tidak diikutkan : "+angka(-hasil[2]):"")+
                    (Math.abs(selisih)>=1?"\n\nPerhatian: total sheet Per Tanggal "+angka(hasil[0])+" selisih "+angka(selisih)+
                        "\ndengan rincian billing, cek baris Selisih di sheet Per Tanggal.":""));
            try {
                if(java.awt.Desktop.isDesktopSupported()){
                    java.awt.Desktop.getDesktop().open(file);
                }
            } catch (Exception e) {
                System.out.println("Notif Ekspor Rincian : "+e);
            }
        } catch (Exception e) {
            induk.setCursor(Cursor.getDefaultCursor());
            System.out.println("Notif Ekspor Rincian : "+e);
            JOptionPane.showMessageDialog(null,"Gagal menyimpan file Excel:\n"+e.getMessage());
        }
    }

    // ===================== pengumpulan data per tanggal =====================

    private void kumpulkanSemua(String noRawat,String akhiran) throws Exception {
        daftarRawat.add(noRawat);
        if(ralan){
            tindakan(noRawat,akhiran,"rawat_jl_dr","jns_perawatan",true,"t.biaya_rawat");
            tindakan(noRawat,akhiran,"rawat_jl_drpr","jns_perawatan",true,"t.biaya_rawat");
            // billing ranap memakai tarif master untuk tindakan perawat, billing ralan memakai biaya_rawat
            tindakan(noRawat,akhiran,"rawat_jl_pr","jns_perawatan",false,ranapMode?"j.total_byrpr":"t.biaya_rawat");
        }
        if(ranapMode&&ranap){
            tindakan(noRawat,akhiran,"rawat_inap_dr","jns_perawatan_inap",true,"t.biaya_rawat");
            tindakan(noRawat,akhiran,"rawat_inap_drpr","jns_perawatan_inap",true,"t.biaya_rawat");
            tindakan(noRawat,akhiran,"rawat_inap_pr","jns_perawatan_inap",false,"j.total_byrpr");
        }
        laboratorium(noRawat,akhiran);
        kumpulkan("Radiologi",akhiran,
            "select date_format(p.tgl_periksa,'%Y-%m-%d') as tgl,j.nm_perawatan as item,p.biaya as harga,count(p.kd_jenis_prw) as jml,"+
            "0 as tambahan,sum(p.biaya) as total from periksa_radiologi p inner join jns_perawatan_radiologi j on j.kd_jenis_prw=p.kd_jenis_prw "+
            "where p.no_rawat=?"+filterStatus("p.status")+" group by p.tgl_periksa,p.kd_jenis_prw,p.biaya order by p.tgl_periksa,j.nm_perawatan",
            noRawat);
        kumpulkan("Operasi",akhiran,
            "select date_format(operasi.tgl_operasi,'%Y-%m-%d') as tgl,paket_operasi.nm_perawatan as item,"+BIAYA_OPERASI+" as harga,1 as jml,"+
            "0 as tambahan,"+BIAYA_OPERASI+" as total from operasi inner join paket_operasi on operasi.kode_paket=paket_operasi.kode_paket "+
            "where operasi.no_rawat=?"+filterStatus("operasi.status")+" order by operasi.tgl_operasi",
            noRawat);
        kumpulkan(null,akhiran,
            "select date_format(d.tgl_perawatan,'%Y-%m-%d') as tgl,"+
            (ranapMode?"if(d.kd_bangsal='OK01','Obat, Alkes & BHP Operasi',"+
                "if(ifnull((select kategori_barang.nama from kategori_barang where kategori_barang.kode=b.kode_kategori),'')='"+
                fungsi.DiskonPenjamin.KATEGORI_ALKES+"','Alkes & BHP','Obat & BHP'))":"'Obat & BHP'")+" as kelompok,"+
            "concat(b.nama_brng,' (',jn.nama,')') as item,d.biaya_obat as harga,sum(d.jml) as jml,sum(d.embalase+d.tuslah) as tambahan,"+
            "sum(d.total) as total from detail_pemberian_obat d inner join databarang b on d.kode_brng=b.kode_brng "+
            "inner join jenis jn on b.kdjns=jn.kdjns where d.no_rawat=?"+filterStatus("d.status")+" "+
            "group by d.tgl_perawatan,kelompok,d.kode_brng,d.biaya_obat order by d.tgl_perawatan,kelompok,jn.nama,b.nama_brng",
            noRawat);
        kumpulkan("Obat, Alkes & BHP Operasi",akhiran,
            "select date_format(bo.tanggal,'%Y-%m-%d') as tgl,o.nm_obat as item,bo.hargasatuan as harga,sum(bo.jumlah) as jml,0 as tambahan,"+
            "sum(bo.hargasatuan*bo.jumlah) as total from beri_obat_operasi bo inner join obatbhp_ok o on bo.kd_obat=o.kd_obat "+
            "where bo.no_rawat=? group by date(bo.tanggal),bo.kd_obat,bo.hargasatuan order by bo.tanggal,o.nm_obat",
            noRawat);
        if(ranapMode){
            kumpulkan("Retur Obat",akhiran,
                "select date_format(r.tgl_retur,'%Y-%m-%d') as tgl,b.nama_brng as item,dr.h_retur as harga,sum(dr.jml_retur*-1) as jml,"+
                "0 as tambahan,sum(dr.subtotal*-1) as total from detreturjual dr inner join returjual r on r.no_retur_jual=dr.no_retur_jual "+
                "inner join databarang b on dr.kode_brng=b.kode_brng where r.no_retur_jual like ? "+
                "group by r.tgl_retur,dr.kode_brng,dr.h_retur order by r.tgl_retur,b.nama_brng",
                "%"+noRawat+"%");
            kumpulkan("Resep Pulang",akhiran,
                "select date_format(rp.tanggal,'%Y-%m-%d') as tgl,concat(b.nama_brng,' ',rp.dosis) as item,rp.harga as harga,"+
                "rp.jml_barang as jml,(ifnull(rp.embalase,0)+ifnull(rp.tuslah,0)) as tambahan,rp.total as total "+
                "from resep_pulang rp inner join databarang b on rp.kode_brng=b.kode_brng where rp.no_rawat=? order by rp.tanggal,b.nama_brng",
                noRawat);
        }
    }

    private String filterStatus(String kolom){
        return polaStatus==null?"":" and "+kolom+" like '"+polaStatus+"'";
    }

    /** tindakan dokter / dokter+perawat / perawat, satu baris per tanggal, jenis tindakan, dokter & tarif */
    private void tindakan(String noRawat,String akhiran,String tabel,String master,boolean denganDokter,String harga) throws Exception {
        kumpulkan("Tindakan",akhiran,
            "select date_format(t.tgl_perawatan,'%Y-%m-%d') as tgl,"+
            (denganDokter?"left(concat(j.nm_perawatan,' (',d.nm_dokter,')'),100)":"j.nm_perawatan")+" as item,j.nm_perawatan as nama,"+
            harga+" as harga,count(t.kd_jenis_prw) as jml,0 as tambahan,sum("+harga+") as total "+
            "from "+tabel+" t inner join "+master+" j on t.kd_jenis_prw=j.kd_jenis_prw "+
            (denganDokter?"inner join dokter d on t.kd_dokter=d.kd_dokter ":"")+
            "where t.no_rawat=? group by t.tgl_perawatan,t.kd_jenis_prw"+(denganDokter?",t.kd_dokter":"")+","+harga+" "+
            "order by t.tgl_perawatan,j.nm_perawatan",
            noRawat);
    }

    /** lab per tanggal & jenis pemeriksaan; detail item lab di kolom Tambahan seperti billing */
    private void laboratorium(String noRawat,String akhiran) throws Exception {
        Map<String,Double> detail=new HashMap<>();
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select date_format(tgl_periksa,'%Y-%m-%d') as tgl,kd_jenis_prw,sum(biaya_item) as total from detail_periksa_lab "+
                "where no_rawat=? group by tgl_periksa,kd_jenis_prw")) {
            ps.setString(1,noRawat);
            try (ResultSet rs=ps.executeQuery()) {
                while(rs.next()){
                    detail.put(rs.getString("tgl")+"|"+rs.getString("kd_jenis_prw"),rs.getDouble("total"));
                }
            }
        }
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select date_format(p.tgl_periksa,'%Y-%m-%d') as tgl,p.kd_jenis_prw,j.nm_perawatan,count(p.kd_jenis_prw) as jml,sum(p.biaya) as total "+
                "from periksa_lab p inner join jns_perawatan_lab j on j.kd_jenis_prw=p.kd_jenis_prw "+
                "where p.no_rawat=?"+filterStatus("p.status")+" group by p.tgl_periksa,p.kd_jenis_prw order by p.tgl_periksa,j.nm_perawatan")) {
            ps.setString(1,noRawat);
            try (ResultSet rs=ps.executeQuery()) {
                while(rs.next()){
                    Double tambahan=detail.get(rs.getString("tgl")+"|"+rs.getString("kd_jenis_prw"));
                    double t=tambahan==null?0:tambahan;
                    double jml=rs.getDouble("jml");
                    tambah(rs.getString("tgl"),"Laboratorium",new Baris("",rs.getString("nm_perawatan")+akhiran,
                            jml==0?0:rs.getDouble("total")/jml,jml,t,rs.getDouble("total")+t));
                }
            }
        }
    }

    /** jalankan query yang menghasilkan kolom tgl, item, harga, jml, tambahan, total (dan kelompok bila kelompok==null) */
    private void kumpulkan(String kelompok,String akhiran,String sql,String parameter) throws Exception {
        try (PreparedStatement ps=koneksi.prepareStatement(sql)) {
            ps.setString(1,parameter);
            try (ResultSet rs=ps.executeQuery()) {
                boolean adaNama=false;
                for(int i=1;i<=rs.getMetaData().getColumnCount();i++){
                    if(rs.getMetaData().getColumnLabel(i).equals("nama")){
                        adaNama=true;
                    }
                }
                while(rs.next()){
                    String item=rs.getString("item")+akhiran;
                    tambah(rs.getString("tgl"),kelompok==null?rs.getString("kelompok"):kelompok,
                        new Baris("",item,adaNama?rs.getString("nama")+akhiran:item,rs.getDouble("harga"),rs.getDouble("jml"),
                                rs.getDouble("tambahan"),rs.getDouble("total")));
                }
            }
        }
    }

    private void tambah(String tgl,String kelompok,Baris b){
        if((tgl==null)||tgl.equals("")||tgl.startsWith("0000")){
            tgl=TANPA_TANGGAL;
        }
        Map<String,List<Baris>> grup=perTanggal.get(tgl);
        if(grup==null){
            grup=new LinkedHashMap<>();
            for(String k:URUTAN_KELOMPOK){
                grup.put(k,new ArrayList<Baris>());
            }
            perTanggal.put(tgl,grup);
        }
        List<Baris> daftar=grup.get(kelompok);
        if(daftar==null){
            daftar=new ArrayList<>();
            grup.put(kelompok,daftar);
        }
        daftar.add(b);
    }

    private Map<String,String> tglTambahan=null;
    private String tglOperasi=null;

    /**
     * RSPK 20261219: billing ranap -> Biaya Tambahan dipindah dari "Biaya Lain (tanpa tanggal)" ke tanggalnya:
     * tanggal isian petugas (tambahan_biaya_tgl) bila ada; bila kosong, Sevoflurane & Jasa Tim memakai tanggal operasi
     * (sama dengan nota & sheet Per Kelompok). Kelompok: Sevoflurane -> Obat, Alkes & BHP Operasi, Jasa Tim -> Operasi,
     * lainnya -> Tambahan Biaya. Total tidak berubah. Kembalian {tanggal, kelompok}, null bila tetap tanpa tanggal.
     */
    private String[] tujuanTambahan(TableModel m,int r){
        if(!ranapMode||!"Tambahan".equals(String.valueOf(m.getValueAt(r,8)))||!(m.getValueAt(r,7) instanceof Number)){
            return null;
        }
        String nama=teks(m.getValueAt(r,2));
        String kelompok=NotaPAMAExcel.isTambahanObatOK(nama)?"Obat, Alkes & BHP Operasi":
                (NotaPAMAExcel.isTambahanJasaTim(nama)?"Operasi":"Tambahan Biaya");
        if(tglTambahan==null){
            tglTambahan=TanggalTambahanBiaya.baca(koneksi,daftarRawat.toArray(new String[0]));
        }
        String tgl=tglTambahan.get(TanggalTambahanBiaya.kunci(nama));
        if(tgl==null){
            if(kelompok.equals("Tambahan Biaya")){
                return null;
            }
            if(tglOperasi==null){
                tglOperasi=NotaPAMAExcel.tanggalOperasi(koneksi,daftarRawat.toArray(new String[0]));
            }
            tgl=tglOperasi;
        }
        return new String[]{tgl,kelompok};
    }

    private void pindahTambahanOperasi(TableModel m){
        for(int r=0;r<m.getRowCount();r++){
            String[] tujuan=tujuanTambahan(m,r);
            if(tujuan==null){
                continue;
            }
            String item=teks(m.getValueAt(r,2)).trim();
            tambah(tujuan[0],tujuan[1],new Baris("Tambahan Biaya",item,angka(m.getValueAt(r,4)),angka(m.getValueAt(r,5)),
                    0,((Number)m.getValueAt(r,7)).doubleValue()));
        }
    }

    /** biaya tanpa tanggal, diambil dari tabel billing */
    private List<Baris> biayaLain(TableModel m){
        List<Baris> hasil=new ArrayList<>();
        for(int r=0;r<m.getRowCount();r++){
            String st=String.valueOf(m.getValueAt(r,8));
            if(st.startsWith("Ttl")||(tujuanTambahan(m,r)!=null)){
                continue;
            }
            String ket=teks(m.getValueAt(r,1));
            String item=teks(m.getValueAt(r,2)).replaceAll("\\s*\\[Diskon [^\\]]*\\]$","");
            String nama=(item.equals("")||item.equals(":"))?ket:item;
            Object total=m.getValueAt(r,7);
            if(total instanceof Number){
                boolean ambil=STATUS_LAIN.contains(st)
                        ||(st.equals("Potongan")&&!item.toLowerCase().contains("diskon"))
                        ||(st.equals("Obat")&&(item.equals("Obat & BHP")||item.equals("PPN Obat")));
                if(ambil){
                    hasil.add(new Baris(st,nama,angka(m.getValueAt(r,4)),angka(m.getValueAt(r,5)),angka(m.getValueAt(r,6)),((Number)total).doubleValue()));
                }
            }
            if(STATUS_TAMBAHAN_KASIR.contains(st)&&(m.getValueAt(r,6) instanceof Number)&&(((Number)m.getValueAt(r,6)).doubleValue()!=0)){
                double tambahan=((Number)m.getValueAt(r,6)).doubleValue();
                hasil.add(new Baris("Tambahan","Tambahan "+nama,tambahan,1,0,tambahan));
            }
        }
        return hasil;
    }

    // ===================== penulisan sheet =====================

    private static final class Gaya {
        final org.apache.poi.ss.usermodel.CellStyle tebal,angka,angkaTebal;
        Gaya(org.apache.poi.ss.usermodel.Workbook wb){
            this(wb,"#,##0");
        }
        Gaya(org.apache.poi.ss.usermodel.Workbook wb,String format){
            org.apache.poi.ss.usermodel.Font f=wb.createFont();
            f.setBold(true);
            tebal=wb.createCellStyle();
            tebal.setFont(f);
            angka=wb.createCellStyle();
            angka.setDataFormat(wb.createDataFormat().getFormat(format));
            angkaTebal=wb.createCellStyle();
            angkaTebal.setDataFormat(wb.createDataFormat().getFormat(format));
            angkaTebal.setFont(f);
        }
    }

    /** judul, identitas pasien & header kolom; mengembalikan nomor baris berikutnya */
    private static int tulisKepala(org.apache.poi.ss.usermodel.Sheet sh,Gaya g,String judul,String[][] identitas){
        return tulisKepala(sh,g,judul,identitas,"Keterangan");
    }

    private static int tulisKepala(org.apache.poi.ss.usermodel.Sheet sh,Gaya g,String judul,String[][] identitas,String kolomPertama){
        int b=0;
        org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
        sel(row,0,judul,g.tebal);
        for(String[] id:identitas){
            row=sh.createRow(b++);
            row.createCell(0).setCellValue(id[0]);
            row.createCell(1).setCellValue(": "+(id[1]==null?"":id[1]));
        }
        b++;
        row=sh.createRow(b++);
        String[] judulKolom={kolomPertama,"Item","Harga","Jumlah","Tambahan","Total"};
        for(int k=0;k<judulKolom.length;k++){
            sel(row,k,judulKolom[k],g.tebal);
        }
        sh.createFreezePane(0,b);
        sh.setColumnWidth(0,30*256);
        sh.setColumnWidth(1,60*256);
        for(int k=2;k<=5;k++){
            sh.setColumnWidth(k,16*256);
        }
        return b;
    }

    private double tulisPerTanggal(org.apache.poi.ss.usermodel.Sheet sh,Gaya g,TableModel m,String[][] identitas,String judul,double totalRincian){
        int b=tulisKepala(sh,g,judul,identitas);
        double total=0;
        pindahTambahanOperasi(m);
        for(Map.Entry<String,Map<String,List<Baris>>> tgl:perTanggal.entrySet()){
            String label=labelTanggal(tgl.getKey());
            org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
            sel(row,0,label,g.tebal);
            double subtotal=0;
            for(Map.Entry<String,List<Baris>> grup:tgl.getValue().entrySet()){
                if(grup.getValue().isEmpty()){
                    continue;
                }
                row=sh.createRow(b++);
                sel(row,0,"   "+grup.getKey(),g.tebal);
                for(Baris br:grup.getValue()){
                    tulisBaris(sh.createRow(b++),g,br);
                    subtotal=subtotal+br.total;
                }
            }
            row=sh.createRow(b++);
            sel(row,1,"Subtotal "+label,g.tebal);
            nilai(row,5,subtotal,g.angkaTebal);
            total=total+subtotal;
            b++;
        }
        List<Baris> lain=biayaLain(m);
        if(!lain.isEmpty()){
            org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
            sel(row,0,"Biaya Lain (tanpa tanggal)",g.tebal);
            double subtotal=0;
            for(Baris br:lain){
                tulisBaris(sh.createRow(b++),g,br);
                subtotal=subtotal+br.total;
            }
            row=sh.createRow(b++);
            sel(row,1,"Subtotal Biaya Lain",g.tebal);
            nilai(row,5,subtotal,g.angkaTebal);
            total=total+subtotal;
            b++;
        }
        org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
        sel(row,1,"TOTAL (TANPA DISKON)",g.tebal);
        nilai(row,5,total,g.angkaTebal);
        if(Math.abs(total-totalRincian)>=1){
            b++;
            row=sh.createRow(b++);
            sel(row,1,"Total sheet Rincian (tabel billing)",null);
            nilai(row,5,totalRincian,g.angka);
            row=sh.createRow(b++);
            sel(row,1,"Selisih (data transaksi berubah setelah billing dimuat/disimpan, atau tambahan kasir)",g.tebal);
            nilai(row,5,total-totalRincian,g.angkaTebal);
        }
        return total;
    }

    /**
     * Format klaim asuransi "Perincian Biaya Pasca Rawat Inap" (billing ralan): satu blok per tanggal berobat,
     * kolom Biaya Pendaftaran, satu kolom per tindakan/pemeriksaan (judul = nama tindakan), lalu Obat & Alkes
     * (Nama, Banyak) dan Harga Obat; di bawahnya Sub Total per kolom dan TOTAL. Tanpa diskon.
     */
    private double tulisPascaRanap(org.apache.poi.ss.usermodel.Workbook wb,org.apache.poi.ss.usermodel.Sheet sh,TableModel m,String[][] identitas){
        final String PENDAFTARAN="Biaya Pendaftaran";
        TreeMap<String,Map<String,Double>> biaya=new TreeMap<>();
        TreeMap<String,List<Baris>> obat=new TreeMap<>();
        java.util.LinkedHashSet<String> kolom=new java.util.LinkedHashSet<>();
        kolom.add(PENDAFTARAN);
        for(Map.Entry<String,Map<String,List<Baris>>> tgl:perTanggal.entrySet()){
            for(Map.Entry<String,List<Baris>> grup:tgl.getValue().entrySet()){
                boolean grupObat=grup.getKey().startsWith("Obat")||grup.getKey().equals("Alkes & BHP")||grup.getKey().equals("Retur Obat")||grup.getKey().equals("Resep Pulang");
                for(Baris b:grup.getValue()){
                    if(grupObat){
                        daftar(obat,tgl.getKey()).add(b);
                    }else{
                        tambahBiaya(biaya,tgl.getKey(),b.nama,b.total);
                        kolom.add(b.nama);
                    }
                }
            }
        }
        // biaya tanpa tanggal (registrasi, tambahan, obat langsung, PPN obat, ...) masuk ke tanggal berobat pertama
        String tglPertama=perTanggal.isEmpty()?TANPA_TANGGAL:perTanggal.firstKey();
        for(Baris b:biayaLain(m)){
            if(b.ket.equals("Registrasi")){
                tambahBiaya(biaya,tglPertama,PENDAFTARAN,b.total);
            }else if(b.ket.equals("Obat")){
                daftar(obat,tglPertama).add(b);
            }else{
                tambahBiaya(biaya,tglPertama,b.item,b.total);
                kolom.add(b.item);
            }
        }
        java.util.TreeSet<String> tanggal=new java.util.TreeSet<>(biaya.keySet());
        tanggal.addAll(obat.keySet());
        List<String> kolomBiaya=new ArrayList<>(kolom);
        int kNama=3+kolomBiaya.size(),kBanyak=kNama+1,kHarga=kNama+2;

        org.apache.poi.ss.usermodel.Font tebal=wb.createFont();
        tebal.setBold(true);
        org.apache.poi.ss.usermodel.CellStyle judul=wb.createCellStyle();
        judul.setFont(tebal);
        org.apache.poi.ss.usermodel.CellStyle kepala=bingkai(wb);
        kepala.setFont(tebal);
        kepala.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        kepala.setVerticalAlignment(org.apache.poi.ss.usermodel.VerticalAlignment.CENTER);
        kepala.setWrapText(true);
        org.apache.poi.ss.usermodel.CellStyle teks=bingkai(wb);
        org.apache.poi.ss.usermodel.CellStyle tengah=bingkai(wb);
        tengah.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER);
        org.apache.poi.ss.usermodel.CellStyle uang=bingkai(wb);
        uang.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
        org.apache.poi.ss.usermodel.CellStyle uangTebal=bingkai(wb);
        uangTebal.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
        uangTebal.setFont(tebal);
        org.apache.poi.ss.usermodel.CellStyle teksTebal=bingkai(wb);
        teksTebal.setFont(tebal);

        String periode=tanggal.isEmpty()||tanggal.first().equals(TANPA_TANGGAL)?"":formatTanggal(tanggal.first(),"MMMM yyyy").toUpperCase();
        int b=0;
        sel(sh.createRow(b++),0,"PERINCIAN BIAYA PASCA RAWAT INAP",judul);
        String penjamin=nilaiIdentitas(identitas,"Jenis Bayar").trim().toUpperCase();
        sel(sh.createRow(b++),0,penjamin.startsWith("ASURANSI")?penjamin:"ASURANSI "+penjamin,judul);
        sel(sh.createRow(b++),0,"PERIODE "+periode,judul);
        b++;
        int h1=b++,h2=b++;
        org.apache.poi.ss.usermodel.Row r1=sh.createRow(h1),r2=sh.createRow(h2);
        r1.setHeightInPoints(30);
        for(int k=0;k<=kHarga;k++){
            r1.createCell(k).setCellStyle(kepala);
            r2.createCell(k).setCellStyle(kepala);
        }
        String[] kiri={"No.","Tgl Berobat","Nama Pasien"};
        for(int k=0;k<kiri.length;k++){
            r1.getCell(k).setCellValue(kiri[k]);
            sh.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(h1,h2,k,k));
        }
        for(int k=0;k<kolomBiaya.size();k++){
            r1.getCell(3+k).setCellValue(kolomBiaya.get(k));
            sh.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(h1,h2,3+k,3+k));
        }
        r1.getCell(kNama).setCellValue("Obat & Alkes");
        sh.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(h1,h1,kNama,kBanyak));
        r2.getCell(kNama).setCellValue("Nama");
        r2.getCell(kBanyak).setCellValue("Banyak");
        r1.getCell(kHarga).setCellValue("Harga Obat");
        sh.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(h1,h2,kHarga,kHarga));

        double[] subtotal=new double[kolomBiaya.size()];
        double subtotalObat=0;
        int no=1;
        for(String tgl:tanggal){
            List<Baris> daftarObat=obat.containsKey(tgl)?obat.get(tgl):new ArrayList<Baris>();
            Map<String,Double> nilai=biaya.containsKey(tgl)?biaya.get(tgl):new HashMap<String,Double>();
            int jumlahBaris=Math.max(1,daftarObat.size());
            for(int i=0;i<jumlahBaris;i++){
                org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
                for(int k=0;k<=kHarga;k++){
                    row.createCell(k).setCellStyle(k==0||k==kBanyak?tengah:(k>=3&&k<kNama)||k==kHarga?uang:teks);
                }
                if(i==0){
                    row.getCell(0).setCellValue(no++);
                    row.getCell(1).setCellValue(tgl.equals(TANPA_TANGGAL)?"-":formatTanggal(tgl,"dd-MMM-yy"));
                    row.getCell(2).setCellValue(nilaiIdentitas(identitas,"Nama Pasien"));
                    for(int k=0;k<kolomBiaya.size();k++){
                        Double v=nilai.get(kolomBiaya.get(k));
                        if(v!=null){
                            row.getCell(3+k).setCellValue(v);
                            subtotal[k]=subtotal[k]+v;
                        }
                    }
                }
                if(i<daftarObat.size()){
                    Baris o=daftarObat.get(i);
                    row.getCell(kNama).setCellValue(o.item.replaceAll("\\s*\\([^()]*\\)$",""));
                    row.getCell(kBanyak).setCellValue(o.jml);
                    row.getCell(kHarga).setCellValue(o.total);
                    subtotalObat=subtotalObat+o.total;
                }
            }
        }
        double total=subtotalObat;
        org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
        for(int k=0;k<=kHarga;k++){
            row.createCell(k).setCellStyle(k>=3&&k!=kNama&&k!=kBanyak?uangTebal:teksTebal);
        }
        row.getCell(2).setCellValue("Sub Total");
        for(int k=0;k<subtotal.length;k++){
            row.getCell(3+k).setCellValue(subtotal[k]);
            total=total+subtotal[k];
        }
        row.getCell(kHarga).setCellValue(subtotalObat);
        row=sh.createRow(b++);
        for(int k=0;k<=kHarga;k++){
            row.createCell(k).setCellStyle(k==kHarga?uangTebal:teksTebal);
        }
        row.getCell(2).setCellValue("TOTAL");
        row.getCell(kHarga).setCellValue(total);

        sh.setColumnWidth(0,5*256);
        sh.setColumnWidth(1,12*256);
        sh.setColumnWidth(2,30*256);
        for(int k=3;k<kNama;k++){
            sh.setColumnWidth(k,18*256);
        }
        sh.setColumnWidth(kNama,32*256);
        sh.setColumnWidth(kBanyak,9*256);
        sh.setColumnWidth(kHarga,15*256);
        return total;
    }

    private static org.apache.poi.ss.usermodel.CellStyle bingkai(org.apache.poi.ss.usermodel.Workbook wb){
        org.apache.poi.ss.usermodel.CellStyle s=wb.createCellStyle();
        s.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        s.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        s.setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        s.setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        return s;
    }

    private static List<Baris> daftar(Map<String,List<Baris>> peta,String kunci){
        List<Baris> d=peta.get(kunci);
        if(d==null){
            d=new ArrayList<>();
            peta.put(kunci,d);
        }
        return d;
    }

    private static void tambahBiaya(Map<String,Map<String,Double>> peta,String tgl,String kolom,double nilai){
        Map<String,Double> isi=peta.get(tgl);
        if(isi==null){
            isi=new HashMap<>();
            peta.put(tgl,isi);
        }
        Double lama=isi.get(kolom);
        isi.put(kolom,(lama==null?0:lama)+nilai);
    }

    private static String nilaiIdentitas(String[][] identitas,String kunci){
        for(String[] id:identitas){
            if(id[0].equals(kunci)){
                return id[1]==null?"":id[1];
            }
        }
        return "";
    }

    private static void tulisBaris(org.apache.poi.ss.usermodel.Row row,Gaya g,Baris br){
        row.createCell(0).setCellValue(br.ket.equals("")?"":br.ket);
        row.createCell(1).setCellValue(br.item);
        nilai(row,2,br.harga,g.angka);
        nilai(row,3,br.jml,g.angka);
        if(br.tambahan!=0){
            nilai(row,4,br.tambahan,g.angka);
        }
        nilai(row,5,br.total,g.angka);
    }

    /**
     * Isi tabel billing TANPA diskon: baris Potongan yang namanya mengandung "Diskon" (otomatis Jenis Bayar maupun
     * ketikan kasir) dan baris subtotal (status Ttl...) tidak ditulis, teks " [Diskon ...]" di nama obat dibuang,
     * lalu total tanpa diskon dihitung ulang dari baris yang ditulis.
     * Kembalian: {total tanpa diskon, jumlah diskon yang dilewati (negatif)}.
     */
    private static double[] tulisRincian(org.apache.poi.ss.usermodel.Sheet sh,Gaya g,TableModel m,String[][] identitas,String judul){
        return tulisRincian(sh,g,m,identitas,judul,false);
    }

    /** tanpaPotongan: semua baris Potongan dilewati (sheet "Tanpa Potongan"); jumlah ditulis tanpa format angka */
    private static double[] tulisRincian(org.apache.poi.ss.usermodel.Sheet sh,Gaya g,TableModel m,String[][] identitas,String judul,boolean tanpaPotongan){
        double total=0,diskon=0;
        boolean adaPotonganLain=false;
        for(int r=0;r<m.getRowCount();r++){
            String st=String.valueOf(m.getValueAt(r,8));
            if(st.equals("Potongan")&&(m.getValueAt(r,7) instanceof Number)&&!teks(m.getValueAt(r,2)).toLowerCase().contains("diskon")){
                adaPotonganLain=true;
            }
        }
        int b=tulisKepala(sh,g,judul,identitas);
        for(int r=0;r<m.getRowCount();r++){
            String st=String.valueOf(m.getValueAt(r,8));
            String ket=teks(m.getValueAt(r,1));
            String item=teks(m.getValueAt(r,2));
            if(st.startsWith("Ttl")){
                continue;
            }
            if(st.equals("Potongan")){
                if(tanpaPotongan){
                    continue;
                }
                if((m.getValueAt(r,7) instanceof Number)&&item.toLowerCase().contains("diskon")){
                    diskon=diskon+((Number)m.getValueAt(r,7)).doubleValue();
                    continue;
                }
                if(!(m.getValueAt(r,7) instanceof Number)&&!adaPotonganLain){
                    continue;
                }
            }
            item=item.replaceAll("\\s*\\[Diskon [^\\]]*\\]$","");
            if(ket.equals("")&&item.equals("")&&!(m.getValueAt(r,7) instanceof Number)){
                continue;
            }
            org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
            row.createCell(0).setCellValue(ket);
            row.createCell(1).setCellValue(item.equals(":")?"":item);
            for(int k=4;k<=7;k++){
                Object v=m.getValueAt(r,k);
                if(v instanceof Number){
                    if(tanpaPotongan&&(k==5)){
                        row.createCell(k-2).setCellValue(((Number)v).doubleValue());
                        continue;
                    }
                    nilai(row,k-2,((Number)v).doubleValue(),g.angka);
                }
            }
            if(m.getValueAt(r,7) instanceof Number){
                total=total+((Number)m.getValueAt(r,7)).doubleValue();
            }else if(!ket.equals("")){
                row.getCell(0).setCellStyle(g.tebal);
            }
        }
        b++;
        org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
        sel(row,1,tanpaPotongan?"TOTAL (TANPA POTONGAN)":"TOTAL (TANPA DISKON)",g.tebal);
        nilai(row,5,total,g.angkaTebal);
        return new double[]{total,diskon};
    }

    // ===================== utilitas =====================

    private static void sel(org.apache.poi.ss.usermodel.Row row,int k,String isi,org.apache.poi.ss.usermodel.CellStyle gaya){
        org.apache.poi.ss.usermodel.Cell c=row.createCell(k);
        c.setCellValue(isi);
        if(gaya!=null){
            c.setCellStyle(gaya);
        }
    }

    private static void nilai(org.apache.poi.ss.usermodel.Row row,int k,double isi,org.apache.poi.ss.usermodel.CellStyle gaya){
        org.apache.poi.ss.usermodel.Cell c=row.createCell(k);
        c.setCellValue(isi);
        c.setCellStyle(gaya);
    }

    private static String teks(Object o){
        return o==null?"":o.toString().trim();
    }

    private static double angka(Object o){
        return (o instanceof Number)?((Number)o).doubleValue():0;
    }

    private static String angka(double v){
        java.text.DecimalFormat f=new java.text.DecimalFormat("#,##0");
        f.setRoundingMode(java.math.RoundingMode.HALF_UP);
        return f.format(v);
    }

    private static String labelTanggal(String tgl){
        if(tgl.equals(TANPA_TANGGAL)){
            return "Tanpa Tanggal";
        }
        return formatTanggal(tgl,"EEEE, d MMMM yyyy");
    }

    /** tanggal yyyy-MM-dd ke pola tertentu dengan nama hari/bulan Indonesia */
    private static String formatTanggal(String tgl,String pola){
        try {
            java.util.Date d=new java.text.SimpleDateFormat("yyyy-MM-dd").parse(tgl);
            return new java.text.SimpleDateFormat(pola,new Locale("id","ID")).format(d);
        } catch (Exception e) {
            return tgl;
        }
    }
}
