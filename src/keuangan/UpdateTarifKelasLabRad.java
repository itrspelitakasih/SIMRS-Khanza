package keuangan;

import fungsi.akses;
import fungsi.akuntindakanlaborat;
import fungsi.akuntindakanradiologi;
import fungsi.akunobatralan;
import fungsi.akunobatranap;
import fungsi.akuntindakanranap;
import fungsi.koneksiDB;
import fungsi.sekuel;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Menyesuaikan pemeriksaan lab & radiologi pasien ke tarif kelas kamar inap, atau
 * mengembalikannya ke tarif tanpa kelas (Rawat Jalan / '-') bila pasien batal ranap.
 * Master jns_perawatan_lab / jns_perawatan_radiologi tidak diubah.
 *
 * Per pemeriksaan:
 * - dicari kode tarif dengan nm_perawatan yang sama untuk kelas tujuan,
 * - kd_jenis_prw diganti ke kode tujuan (beserta id_template hasil lab, data PA,
 *   dan permintaan/order), kecuali tidak aman (lihat alasanKodeTetap),
 * - nilai tarif diambil dari kode tujuan, status diubah ke Ranap / Ralan,
 * - dibuat jurnal pembalik sesuai status asal (nilai lama) dan jurnal status tujuan (nilai baru).
 * Pemeriksaan yang jasa medisnya sudah dibayar dilewati seluruhnya.
 *
 * Ke kelas kamar, tindakan dokter/perawat Ranap (rawat_inap_*) yang kodenya milik kelas lain (mis. pasien
 * pindah Kelas 2 -> Kelas 1) diganti ke kode jns_perawatan_inap bernama sama untuk kelas kamar terakhir
 * (mengikuti set_tarif cara bayar/ruang/kelas ranap), dengan jurnal pembalik & jurnal baru Tindakan Ranap.
 * Tindakan Ralan (rawat_jl_*) tidak diubah.
 *
 * Obat Ranap (detail_pemberian_obat status Ranap) ikut dihitung ulang ke kelas tujuan dengan rumus yang sama
 * seperti saat beri obat ranap: harga tetap kelas (set_harga_barang_tetap) bila ada, selain itu
 * h_beli x (1 + persen set_harga_obat_ranap jenis bayar & kelas), dibulatkan seperti Valid.roundUp(...,100).
 * Jurnal: pembalik Pendapatan Obat Ranap nilai lama dan posting nilai baru (HPP tidak berubah).
 * Popup bisa memilih baris yang diproses lewat proses(norawat,dipilih).
 */
public class UpdateTarifKelasLabRad {
    private final Connection koneksi=koneksiDB.condb();
    private final sekuel Sequel=new sekuel();
    private final Jurnal jur=new Jurnal();
    private final List<String> tidakDitemukan=new ArrayList<>(),kodeTetap=new ArrayList<>(),dilewati=new ArrayList<>(),
            templateDisalin=new ArrayList<>();
    private final Map<String,Boolean> adaTabel=new HashMap<>();
    private String kelas="",kdpj="",caraBayarLab="Yes",caraBayarRad="Yes",caraBayarRanap="Yes",ruangRanap="No",kelasRanap="Yes",kdBangsal="";
    private int jmlLab=0,jmlRad=0,jmlKode=0,jmlTnd=0,jmlObat=0;
    // nama|tabel tindakan -> {kd_jenis_prw, total} di jns_perawatan_inap untuk kelas tujuan
    private final Map<String,String[]> tarifTindakan=new HashMap<>();
    private static final String[] TABEL_TINDAKAN={"dr","pr","drpr"};
    private boolean keRalan=false;
    private Pantau pantau;

    // id_template pada template kode tujuan yang namanya sama dengan item t1
    private static final String MAP_TEMPLATE=
        "(select min(x.id_template) from template_laboratorium x where x.kd_jenis_prw=? and x.Pemeriksaan=t1.Pemeriksaan)";
    // ke kelas: pemeriksaan Ralan, atau Ranap yang kodenya bukan kelas kamar terakhir (tanpa kelas,
    // atau kelas kamar sebelumnya saat pasien pindah kelas). Parameter: kelas kamar terakhir.
    private static final String FILTER_KE_KELAS="(p.status='Ralan' or j.kelas<>?)";
    // kembali tanpa kelas: semua pemeriksaan Ranap
    private static final String FILTER_KE_RALAN="p.status='Ranap'";
    private static final String KELAS_TANPA_KELAS="Rawat Jalan";

    public String getKelas(){return kelas;}
    public int getJmlLab(){return jmlLab;}
    public int getJmlRad(){return jmlRad;}
    public int getJmlKode(){return jmlKode;}
    public int getJmlTindakan(){return jmlTnd;}
    public int getJmlObat(){return jmlObat;}
    public List<String> getTidakDitemukan(){return tidakDitemukan;}
    public List<String> getKodeTetap(){return kodeTetap;}
    public List<String> getDilewati(){return dilewati;}
    public List<String> getTemplateDisalin(){return templateDisalin;}

    /** Kelas kamar inap terakhir pasien, kosong jika belum masuk kamar. */
    public String cariKelas(String norawat){
        return Sequel.cariIsi(
            "select kamar.kelas from kamar inner join kamar_inap on kamar.kd_kamar=kamar_inap.kd_kamar where kamar_inap.no_rawat=? "+
            "order by STR_TO_DATE(concat(kamar_inap.tgl_masuk,' ',kamar_inap.jam_masuk),'%Y-%m-%d %H:%i:%s') desc limit 1",norawat);
    }

    /**
     * Kelas tujuan pilihan petugas (mis. kelas jatah pasien yang ditempatkan di kamar kelas lain).
     * null / kosong = kelas kamar inap terakhir.
     */
    private String kelasTujuan=null;

    public void setKelasTujuan(String kelasTujuan){
        this.kelasTujuan=kelasTujuan;
    }

    /**
     * true: obat/resep Ralan (IGD/poli sebelum masuk kamar) ikut diproses: status jadi Ranap dan harganya
     * dihitung ulang dengan persen Set Harga Obat Ranap kelas tujuan. false (bawaan): obat Ralan tidak diubah.
     */
    private boolean obatRalan=false;

    public void setObatRalan(boolean obatRalan){
        this.obatRalan=obatRalan;
    }

    /** Kelas yang dipakai sebagai tujuan: pilihan petugas, atau kelas kamar terakhir. */
    public String kelasTujuan(String norawat){
        return kelasTujuan==null||kelasTujuan.equals("")?cariKelas(norawat):kelasTujuan;
    }

    /** Daftar kelas kamar yang ada (untuk pilihan kelas tujuan). */
    public List<String> daftarKelas(){
        List<String> hasil=new ArrayList<>();
        try (PreparedStatement ps=koneksi.prepareStatement("select distinct kelas from kamar where kelas<>'' order by kelas");
             ResultSet rs=ps.executeQuery()){
            while(rs.next()){
                hasil.add(rs.getString(1));
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Daftar Kelas : "+e);
        }
        return hasil;
    }

    /** Jumlah pemeriksaan yang akan diproses ke kelas kamar. */
    public int jumlahProses(String norawat){
        String kelaskamar=cariKelas(norawat);
        if(kelaskamar.equals("")){
            return 0;
        }
        return Sequel.cariInteger("select count(*) from periksa_lab p inner join jns_perawatan_lab j on j.kd_jenis_prw=p.kd_jenis_prw "+
                    "where p.no_rawat=? and "+FILTER_KE_KELAS,norawat,kelaskamar)+
               Sequel.cariInteger("select count(*) from periksa_radiologi p inner join jns_perawatan_radiologi j on j.kd_jenis_prw=p.kd_jenis_prw "+
                    "where p.no_rawat=? and "+FILTER_KE_KELAS,norawat,kelaskamar)+
               jumlahTindakan(norawat,kelaskamar);
    }

    /**
     * Tindakan Ranap yang kodenya milik kelas lain (bukan kelas kamar terakhir, bukan '-'). Satu query.
     * Tindakan Ralan tidak dihitung karena tidak diubah.
     */
    public int jumlahTindakan(String norawat,String kelaskamar){
        StringBuilder sql=new StringBuilder("select 0");
        List<String> param=new ArrayList<>();
        if(!Sequel.cariIsi("select set_tarif.kelas_ranap from set_tarif").equals("No")){
            for(String t:TABEL_TINDAKAN){
                sql.append("+(select count(*) from rawat_inap_").append(t).append(" r inner join jns_perawatan_inap j on j.kd_jenis_prw=r.kd_jenis_prw ")
                   .append("where r.no_rawat=? and j.kelas<>? and j.kelas<>'-')");
                param.add(norawat);
                param.add(kelaskamar);
            }
        }
        try {
            return hitung(sql.toString(),param.toArray(new String[0]));
        } catch (Exception e) {
            System.out.println("Notifikasi Jumlah Tindakan Kelas : "+e);
            return 0;
        }
    }

    /** Jumlah pemeriksaan Ranap yang akan dikembalikan ke tanpa kelas. */
    public int jumlahRanap(String norawat){
        return Sequel.cariInteger("select count(*) from periksa_lab p where p.no_rawat=? and "+FILTER_KE_RALAN,norawat)+
               Sequel.cariInteger("select count(*) from periksa_radiologi p where p.no_rawat=? and "+FILTER_KE_RALAN,norawat);
    }

    /**
     * Satu baris yang akan diproses. jenis: PK, PA, MB, RAD, atau TND (tindakan dokter/perawat).
     * Untuk TND, tabel = dr, pr atau drpr (rawat_jl_* / rawat_inap_* sesuai status).
     */
    private static class Periksa {
        String jenis,kd,tgl,jam,nama,status,tabel="",kdDokter="",nip="",kunci,noBatch="",noFaktur="";
        boolean dibayar=false;
        // khusus obat: nilai tersimpan & harga baru per satuan
        double hBeli,biaya,jml,embalase,tuslah,total,biayaBaru;
        String alasanObat="";
        boolean hBeliMaster=false; // harga beli diambil dari master barang (baris obat tidak menyimpan h_beli, mis. obat Ralan)
        double[] tarif; // khusus tindakan: tarif tersimpan saat dibaca, urutan sesuai akunTindakan
        Periksa(String jenis,String kd,String tgl,String jam,String nama,String status){
            this.jenis=jenis;this.kd=kd;this.tgl=tgl;this.jam=jam;this.nama=nama;this.status=status;
            this.kunci=jenis+"|"+kd+"|"+tgl+"|"+jam;
        }
        static Periksa tindakan(String tabel,String status,String kd,String kdDokter,String nip,String tgl,String jam,String nama){
            Periksa p=new Periksa("TND",kd,tgl,jam,nama,status);
            p.tabel=tabel;p.kdDokter=kdDokter;p.nip=nip;
            p.kunci="TND|"+status+"|"+tabel+"|"+kd+"|"+kdDokter+"|"+nip+"|"+tgl+"|"+jam;
            return p;
        }
        static Periksa obat(String status,String kode,String tgl,String jam,String nama,String batch,String faktur){
            Periksa p=new Periksa("OBT",kode,tgl,jam,nama,status);
            p.noBatch=batch;p.noFaktur=faktur;
            p.kunci="OBT|"+kode+"|"+tgl+"|"+jam+"|"+batch+"|"+faktur;
            return p;
        }
        boolean isObat(){return jenis.equals("OBT");}
        boolean isRalan(){return status.equals("Ralan");}
        boolean isTindakan(){return jenis.equals("TND");}
        boolean isLab(){return !jenis.equals("RAD")&&!isTindakan()&&!isObat();}
        String namaJenis(){
            if(isObat()){
                return isRalan()?"Obat/Resep Ralan":"Obat Ranap";
            }
            if(isTindakan()){
                return "Tindakan "+(tabel.equals("dr")?"Dokter":tabel.equals("pr")?"Perawat":"Dokter & Perawat")+" "+status;
            }
            return isLab()?"Lab "+jenis:"Radiologi";
        }
        String label(){return namaJenis()+" : "+nama+" ("+kd+", "+tgl+" "+jam+")";}
    }

    /** Kunci baris yang dicentang di popup; null = semua diproses. */
    private Set<String> dipilih;

    private boolean dipilih(Periksa p){
        return dipilih==null||dipilih.contains(p.kunci);
    }

    /** Sesuaikan ke tarif kelas kamar inap terakhir. Satu transaksi; true jika berhasil di-commit. */
    public boolean proses(String norawat){
        return proses(norawat,null);
    }

    /** Sama seperti proses(norawat), hanya baris yang kuncinya ada di dipilih (Banding.kunci); null = semua. */
    public boolean proses(String norawat,Set<String> dipilih){
        kelas=kelasTujuan(norawat);
        if(kelas.equals("")){
            return false;
        }
        keRalan=false;
        this.dipilih=dipilih;
        return jalankan(norawat);
    }

    /** Kembalikan pemeriksaan Ranap ke tarif tanpa kelas dan status Ralan (pasien batal ranap). */
    public boolean kembalikanTanpaKelas(String norawat){
        return kembalikanTanpaKelas(norawat,null);
    }

    public boolean kembalikanTanpaKelas(String norawat,Set<String> dipilih){
        kelas=KELAS_TANPA_KELAS;
        keRalan=true;
        this.dipilih=dipilih;
        return jalankan(norawat);
    }

    /** Satu baris perbandingan tarif sekarang dengan tarif tujuan (untuk ditampilkan sebelum diproses). */
    public static class Banding {
        public String jenis="",waktu="",nama="",status="",kdSekarang="",kdTujuan="",keterangan="",kunci="";
        public double tarifSekarang,tarifTujuan;
        /** kelompok: LAB, RAD atau TND (untuk centang cepat per kelompok). */
        public String kelompok="";
        /** false: baris hanya informasi (sudah dibayar / tarif tujuan tidak ada), tidak bisa dicentang. */
        public boolean bisaDipilih=true;
    }

    /**
     * Perkiraan hasil proses tanpa menyimpan apa pun: kode & tarif sekarang dibandingkan dengan
     * kode & tarif tujuan. keRalan=false ke kelas kamar inap, true kembali ke tarif tanpa kelas.
     */
    public List<Banding> bandingkan(String norawat,boolean keRalan){
        List<Banding> hasil=new ArrayList<>();
        this.keRalan=keRalan;
        kelas=keRalan?KELAS_TANPA_KELAS:kelasTujuan(norawat);
        if(kelas.equals("")){
            return hasil;
        }
        siapkanTarif(norawat);
        String statusBaru=keRalan?"Ralan":"Ranap";
        try {
            for(Periksa p:bacaDaftar(norawat)){
                Banding b=new Banding();
                b.jenis=p.namaJenis();
                b.kelompok=p.isLab()?"LAB":"RAD";
                b.kunci=p.kunci;
                b.waktu=p.tgl+" "+p.jam;
                b.nama=p.nama;
                b.status=p.status+" -> "+statusBaru;
                b.kdSekarang=p.kd;
                b.tarifSekarang=jumlahTarif(norawat,p)[0];
                b.kdTujuan=p.kd;
                b.tarifTujuan=b.tarifSekarang;
                if(sudahDibayar(norawat,p)){
                    b.status=p.status;
                    b.keterangan="Dilewati, jasa medis sudah dibayar";
                    b.bisaDipilih=false;
                    hasil.add(b);
                    continue;
                }
                String kdbaru=p.isLab()?
                        cariTarif("jns_perawatan_lab",p.nama,caraBayarLab,"and jns_perawatan_lab.kategori='"+p.jenis+"' "):
                        cariTarif("jns_perawatan_radiologi",p.nama,caraBayarRad,"");
                if(kdbaru.equals("")){
                    if(p.status.equals(statusBaru)){
                        continue; // tidak ada yang berubah
                    }
                    b.keterangan="Tarif "+kelas+" tidak ditemukan, harga & kode tetap";
                }else if(kdbaru.equals(p.kd)){
                    b.tarifTujuan=perkiraanTarif(norawat,p,kdbaru,false);
                    b.keterangan="Kode sudah sesuai";
                }else{
                    boolean salin=perluSalinTemplate(p,kdbaru);
                    String alasan=alasanKodeTetap(norawat,p,kdbaru,salin);
                    if(alasan.equals("")){
                        b.kdTujuan=kdbaru;
                        b.tarifTujuan=perkiraanTarif(norawat,p,kdbaru,salin);
                        b.keterangan="Kode & tarif diganti"+(salin?", item template hasil lab disalin":"");
                    }else{
                        b.tarifTujuan=perkiraanTarif(norawat,p,kdbaru,false);
                        b.keterangan="Kode tetap ("+alasan+"), tarif disesuaikan ke "+kdbaru;
                    }
                }
                if(p.status.equals(statusBaru)&&b.kdTujuan.equals(b.kdSekarang)&&b.tarifTujuan==b.tarifSekarang){
                    continue; // tidak ada yang berubah
                }
                hasil.add(b);
            }
            if(!keRalan){
                for(Periksa p:bacaTindakan(norawat)){
                    Banding b=new Banding();
                    b.jenis=p.namaJenis();
                    b.kelompok="TND";
                    b.kunci=p.kunci;
                    b.waktu=p.tgl+" "+p.jam;
                    b.nama=p.nama;
                    b.status="Ranap";
                    b.kdSekarang=p.kd;
                    b.tarifSekarang=p.tarif[0];
                    b.kdTujuan=p.kd;
                    b.tarifTujuan=b.tarifSekarang;
                    if(p.dibayar){
                        b.status=p.status;
                        b.keterangan="Dilewati, jasa medis sudah dibayar";
                        b.bisaDipilih=false;
                        hasil.add(b);
                        continue;
                    }
                    String[] tujuan=cariTarifTindakan(p);
                    if(tujuan==null){
                        b.status=p.status;
                        b.keterangan="Tarif tindakan "+kelas+" tidak ditemukan / bernilai 0, tidak bisa diproses";
                        b.bisaDipilih=false;
                        hasil.add(b);
                        continue;
                    }
                    double tarifBaru=Double.parseDouble(tujuan[1]);
                    String alasan=tujuan[0].equals(p.kd)?"":alasanTindakanTetap(norawat,p,tujuan[0]);
                    if(tujuan[0].equals(p.kd)){
                        b.tarifTujuan=tarifBaru;
                        b.keterangan="Kode sudah sesuai";
                    }else if(alasan.equals("")){
                        b.kdTujuan=tujuan[0];
                        b.tarifTujuan=tarifBaru;
                        b.keterangan="Kode & tarif diganti";
                    }else{
                        b.tarifTujuan=tarifBaru;
                        b.keterangan="Kode tetap ("+alasan+"), tarif disesuaikan ke "+tujuan[0];
                    }
                    if(b.kdTujuan.equals(b.kdSekarang)&&b.tarifTujuan==b.tarifSekarang){
                        continue; // tidak ada yang berubah
                    }
                    hasil.add(b);
                }
            }
            if(!keRalan){
                List<Periksa> obat=bacaObat(norawat,"Ranap");
                for(Periksa p:obat){
                    Banding b=new Banding();
                    b.jenis=p.namaJenis();
                    b.kelompok="OBT";
                    b.kunci=p.kunci;
                    b.waktu=p.tgl+" "+p.jam;
                    b.nama=p.nama+" ("+fmt(p.jml)+")";
                    b.status="Ranap";
                    b.kdSekarang=p.kd;
                    b.kdTujuan=p.kd;
                    b.tarifSekarang=p.total;
                    if(!p.alasanObat.equals("")){
                        b.tarifTujuan=p.total;
                        b.keterangan=p.alasanObat;
                        b.bisaDipilih=false;
                    }else{
                        b.tarifTujuan=totalObat(p,p.biayaBaru);
                        b.keterangan="Harga "+fmt(p.biaya)+" -> "+fmt(p.biayaBaru)+" per satuan"+(p.hBeliMaster?" (harga beli dari master barang)":"");
                    }
                    hasil.add(b);
                }
                tambahKeteranganObat(norawat,hasil,obat.size());
                if(obatRalan){
                    for(Periksa p:bacaObat(norawat,"Ralan")){
                        Banding b=new Banding();
                        b.jenis=p.namaJenis();
                        b.kelompok="OBT";
                        b.kunci=p.kunci;
                        b.waktu=p.tgl+" "+p.jam;
                        b.nama=p.nama+" ("+fmt(p.jml)+")";
                        b.status="Ralan -> Ranap";
                        b.kdSekarang=p.kd;
                        b.kdTujuan=p.kd;
                        b.tarifSekarang=p.total;
                        if(!p.alasanObat.equals("")){
                            b.status="Ralan";
                            b.tarifTujuan=p.total;
                            b.keterangan=p.alasanObat;
                            b.bisaDipilih=false;
                        }else{
                            b.tarifTujuan=totalObat(p,p.biayaBaru);
                            b.keterangan=(p.biayaBaru==p.biaya?"Harga sudah sama, status dipindah ke Ranap":
                                    "Harga "+fmt(p.biaya)+" -> "+fmt(p.biayaBaru)+" per satuan (Set Harga Obat Ranap "+kelas+")")+
                                    (p.hBeliMaster?", harga beli dari master barang":"");
                        }
                        hasil.add(b);
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Banding Tarif Kelas : "+e);
        }
        return hasil;
    }

    /** Total tarif setelah proses: tarif master kode tujuan + tarif item hasil lab yang terpetakan. */
    private double perkiraanTarif(String norawat,Periksa p,String kdbaru,boolean salin) throws Exception{
        String master=p.isLab()?"jns_perawatan_lab":"jns_perawatan_radiologi";
        double total;
        try (PreparedStatement ps=koneksi.prepareStatement("select ifnull(total_byr,0) from "+master+" where kd_jenis_prw=?")){
            ps.setString(1,kdbaru);
            try (ResultSet rs=ps.executeQuery()){
                total=rs.next()?rs.getDouble(1):0;
            }
        }
        if(p.isLab()){
            // item tanpa pasangan di template tujuan: tetap (atau ikut tarif item asal bila template akan disalin)
            try (PreparedStatement ps=koneksi.prepareStatement(
                    "select ifnull(sum(ifnull(t2.biaya_item,"+(salin?"t1.biaya_item":"d.biaya_item")+")),0) from detail_periksa_lab d "+
                    "inner join template_laboratorium t1 on t1.id_template=d.id_template "+
                    "left join template_laboratorium t2 on t2.id_template="+MAP_TEMPLATE+" "+
                    "where d.no_rawat=? and d.kd_jenis_prw=? and d.tgl_periksa=? and d.jam=?")){
                ps.setString(1,kdbaru);
                ps.setString(2,norawat);
                ps.setString(3,p.kd);
                ps.setString(4,p.tgl);
                ps.setString(5,p.jam);
                try (ResultSet rs=ps.executeQuery()){
                    if(rs.next()){
                        total+=rs.getDouble(1);
                    }
                }
            }
        }
        return total;
    }

    private void siapkanTarif(String norawat){
        kdpj=Sequel.cariIsi("select reg_periksa.kd_pj from reg_periksa where reg_periksa.no_rawat=?",norawat);
        caraBayarLab=Sequel.cariIsi("select set_tarif.cara_bayar_lab from set_tarif");
        caraBayarRad=Sequel.cariIsi("select set_tarif.cara_bayar_radiologi from set_tarif");
        if(caraBayarLab.equals("")){
            caraBayarLab="Yes";
        }
        if(caraBayarRad.equals("")){
            caraBayarRad="Yes";
        }
        tarifTindakan.clear();
        if(!keRalan){
            // sama seperti pilihan tarif saat input tindakan ranap (DlgCariPerawatanRanap)
            caraBayarRanap=Sequel.cariIsi("select set_tarif.cara_bayar_ranap from set_tarif");
            ruangRanap=Sequel.cariIsi("select set_tarif.ruang_ranap from set_tarif");
            kelasRanap=Sequel.cariIsi("select set_tarif.kelas_ranap from set_tarif");
            kdBangsal=Sequel.cariIsi(
                "select kamar.kd_bangsal from kamar inner join kamar_inap on kamar.kd_kamar=kamar_inap.kd_kamar where kamar_inap.no_rawat=? "+
                "order by STR_TO_DATE(concat(kamar_inap.tgl_masuk,' ',kamar_inap.jam_masuk),'%Y-%m-%d %H:%i:%s') desc limit 1",norawat);
        }
    }

    // ===================== Tindakan dokter / perawat =====================

    private String kolomTarif(String tabel){
        return tabel.equals("dr")?"tarif_tindakandr":tabel.equals("pr")?"tarif_tindakanpr":"tarif_tindakandr,tarif_tindakanpr";
    }

    private String kolomTotal(String tabel){
        return tabel.equals("dr")?"total_byrdr":tabel.equals("pr")?"total_byrpr":"total_byrdrpr";
    }

    private String tabelTindakan(Periksa p){
        return "rawat_inap_"+p.tabel;
    }

    /** where satu baris tindakan, diikuti parameter kunciTindakan(). */
    private String whereTindakan(String alias,String tabel){
        String a=alias.equals("")?"":alias+".";
        return a+"no_rawat=? and "+a+"kd_jenis_prw=? and "+a+"tgl_perawatan=? and "+a+"jam_rawat=?"+
               (tabel.equals("pr")?"":" and "+a+"kd_dokter=?")+(tabel.equals("dr")?"":" and "+a+"nip=?");
    }

    private List<String> kunciTindakan(String norawat,Periksa p){
        List<String> k=new ArrayList<>();
        k.add(norawat);k.add(p.kd);k.add(p.tgl);k.add(p.jam);
        if(!p.tabel.equals("pr")){
            k.add(p.kdDokter);
        }
        if(!p.tabel.equals("dr")){
            k.add(p.nip);
        }
        return k;
    }

    /**
     * Tindakan Ranap yang kode tarifnya milik kelas lain (ditandai dibayar bila jasa medis sudah dibayar).
     * Tarif tersimpan ikut dibaca agar tidak perlu query per baris. Tindakan Ralan tidak dibaca.
     */
    private List<Periksa> bacaTindakan(String norawat) throws Exception{
        List<Periksa> daftar=new ArrayList<>();
        if(kelasRanap.equals("No")){
            return daftar; // tarif tindakan ranap tidak dibedakan per kelas
        }
        String status="Ranap";
        for(String t:TABEL_TINDAKAN){
            String tabel="rawat_inap_"+t;
            String bayar="bayar_rawat_inap_"+t;
            String cekBayar="0"+
                    (adaTabel(bayar)?" or exists(select 1 from "+bayar+" b where b.no_rawat=r.no_rawat and b.kd_jenis_prw=r.kd_jenis_prw "+
                                     "and b.tgl_perawatan=r.tgl_perawatan and b.jam_rawat=r.jam_rawat)":"");
            String sql="select r.kd_jenis_prw,"+(t.equals("pr")?"''":"r.kd_dokter")+","+(t.equals("dr")?"''":"r.nip")+
                    ",r.tgl_perawatan,r.jam_rawat,j.nm_perawatan,("+cekBayar+"),r.biaya_rawat,"+
                    (t.equals("pr")?"0":"r.tarif_tindakandr")+","+(t.equals("dr")?"0":"r.tarif_tindakanpr")+
                    ",r.kso,r.material,r.bhp,r.menejemen from "+tabel+" r inner join jns_perawatan_inap"+
                    " j on j.kd_jenis_prw=r.kd_jenis_prw where r.no_rawat=? and j.kelas<>? and j.kelas<>'-'"+
                    " order by r.tgl_perawatan,r.jam_rawat";
            try (PreparedStatement ps=koneksi.prepareStatement(sql)){
                ps.setString(1,norawat);
                ps.setString(2,kelas);
                try (ResultSet rs=ps.executeQuery()){
                    while(rs.next()){
                        Periksa p=Periksa.tindakan(t,status,rs.getString(1),rs.getString(2),rs.getString(3),
                                rs.getString(4),rs.getString(5),rs.getString(6));
                        p.dibayar=rs.getBoolean(7);
                        p.tarif=new double[7];
                        for(int i=0;i<7;i++){
                            p.tarif[i]=rs.getDouble(8+i);
                        }
                        daftar.add(p);
                    }
                }
            }
        }
        return daftar;
    }

    /**
     * Kode tindakan ranap dengan nama sama untuk kelas kamar terakhir, mengikuti setting set_tarif
     * (cara bayar, ruang/bangsal, kelas) seperti saat input tindakan ranap, dan bertarif (>0) untuk jenis
     * petugasnya (dokter / perawat / dokter & perawat). Hasil {kd_jenis_prw, total}; null jika tidak ada.
     */
    private String[] cariTarifTindakan(Periksa p){
        String nama=p.nama,total=kolomTotal(p.tabel),cache=nama+"|"+p.tabel;
        if(tarifTindakan.containsKey(cache)){
            return tarifTindakan.get(cache);
        }
        String[] hasil=null;
        boolean pakaiPj=caraBayarRanap.equals("Yes"),pakaiRuang=ruangRanap.equals("Yes"),pakaiKelas=!kelasRanap.equals("No");
        String sql="select kd_jenis_prw,"+total+" from jns_perawatan_inap where nm_perawatan=? and status='1' and "+total+">0 "+
                (pakaiPj?"and (kd_pj=? or kd_pj='-') ":"")+
                (pakaiRuang?"and (kd_bangsal=? or kd_bangsal='-') ":"")+
                (pakaiKelas?"and (kelas=? or kelas='-') ":"")+
                "order by (kelas=?) desc,(kd_pj=?) desc,(kd_bangsal=?) desc,kd_jenis_prw limit 1";
        try (PreparedStatement ps=koneksi.prepareStatement(sql)){
            int i=1;
            ps.setString(i++,nama);
            if(pakaiPj){
                ps.setString(i++,kdpj);
            }
            if(pakaiRuang){
                ps.setString(i++,kdBangsal);
            }
            if(pakaiKelas){
                ps.setString(i++,kelas);
            }
            ps.setString(i++,kelas);
            ps.setString(i++,kdpj);
            ps.setString(i++,kdBangsal);
            try (ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    hasil=new String[]{rs.getString(1),rs.getString(2)};
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Cari Tarif Tindakan Kelas : "+e);
        }
        tarifTindakan.put(cache,hasil);
        return hasil;
    }

    /** Kosong jika kode tindakan Ranap aman diganti ke kdbaru, selain itu alasannya. */
    private String alasanTindakanTetap(String norawat,Periksa p,String kdbaru) throws Exception{
        List<String> k=kunciTindakan(norawat,p);
        k.set(1,kdbaru);
        if(hitung("select count(*) from rawat_inap_"+p.tabel+" where "+whereTindakan("",p.tabel),k.toArray(new String[0]))>0){
            return "tindakan "+kdbaru+" sudah ada di waktu yang sama";
        }
        return "";
    }

    /** Tarif tersimpan satu tindakan, urutan sesuai akunTindakan. */
    private double[] jumlahTarifTindakan(String norawat,Periksa p) throws Exception{
        double[] hasil=new double[7];
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select biaya_rawat,"+(p.tabel.equals("pr")?"0":"tarif_tindakandr")+","+(p.tabel.equals("dr")?"0":"tarif_tindakanpr")+
                ",kso,material,bhp,menejemen from "+tabelTindakan(p)+" where "+whereTindakan("",p.tabel))){
            List<String> k=kunciTindakan(norawat,p);
            for(int i=0;i<k.size();i++){
                ps.setString(i+1,k.get(i));
            }
            try (ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    for(int i=0;i<7;i++){
                        hasil[i]=rs.getDouble(i+1);
                    }
                }
            }
        }
        return hasil;
    }

    /** Sesuaikan tarif tindakan Ranap ke kdbaru; gantiKode=true sekaligus mengganti kodenya. */
    private boolean updateTindakanRanap(String norawat,Periksa p,String kdbaru,boolean gantiKode) throws Exception{
        StringBuilder set=new StringBuilder(gantiKode?"r.kd_jenis_prw=j.kd_jenis_prw,":"");
        set.append("r.material=j.material,r.bhp=j.bhp,");
        for(String kol:kolomTarif(p.tabel).split(",")){
            set.append("r.").append(kol).append("=j.").append(kol).append(",");
        }
        set.append("r.kso=j.kso,r.menejemen=j.menejemen,r.biaya_rawat=j.").append(kolomTotal(p.tabel));
        List<String> param=new ArrayList<>();
        param.add(kdbaru);
        param.addAll(kunciTindakan(norawat,p));
        return ubah("update rawat_inap_"+p.tabel+" r inner join jns_perawatan_inap j on j.kd_jenis_prw=? set "+set+
                " where "+whereTindakan("r",p.tabel),param)==1;
    }

    private int ubah(String sql,List<String> param) throws Exception{
        try (PreparedStatement ps=koneksi.prepareStatement(sql)){
            for(int i=0;i<param.size();i++){
                ps.setString(i+1,param.get(i));
            }
            int n=ps.executeUpdate();
            Sequel.SimpanTrack(sql+" |"+String.join("|",param));
            return n;
        }
    }

    private List<Periksa> bacaDaftar(String norawat) throws Exception{
        String filter=keRalan?FILTER_KE_RALAN:FILTER_KE_KELAS;
        List<Periksa> daftar=new ArrayList<>();
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select p.kategori,p.kd_jenis_prw,p.tgl_periksa,p.jam,j.nm_perawatan,p.status from periksa_lab p "+
                "inner join jns_perawatan_lab j on j.kd_jenis_prw=p.kd_jenis_prw where p.no_rawat=? and "+filter+
                " order by p.tgl_periksa,p.jam")){
            ps.setString(1,norawat);
            if(!keRalan){
                ps.setString(2,kelas);
            }
            try (ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    daftar.add(new Periksa(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6)));
                }
            }
        }
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select p.kd_jenis_prw,p.tgl_periksa,p.jam,j.nm_perawatan,p.status from periksa_radiologi p "+
                "inner join jns_perawatan_radiologi j on j.kd_jenis_prw=p.kd_jenis_prw where p.no_rawat=? and "+filter+
                " order by p.tgl_periksa,p.jam")){
            ps.setString(1,norawat);
            if(!keRalan){
                ps.setString(2,kelas);
            }
            try (ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    daftar.add(new Periksa("RAD",rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5)));
                }
            }
        }
        return daftar;
    }

    private boolean jalankan(String norawat){
        jmlLab=0;jmlRad=0;jmlKode=0;jmlTnd=0;jmlObat=0;
        tidakDitemukan.clear();kodeTetap.clear();dilewati.clear();templateDisalin.clear();
        String statusBaru=keRalan?"Ralan":"Ranap";
        siapkanTarif(norawat);
        if(akuntindakanlaborat.getSuspen_Piutang_Laborat_Ralan().equals("")||akuntindakanlaborat.getSuspen_Piutang_Laborat_Ranap().equals("")){
            akuntindakanlaborat.SetAkunTindakanLaborat();
        }
        if(akuntindakanradiologi.getSuspen_Piutang_Radiologi_Ralan().equals("")||akuntindakanradiologi.getSuspen_Piutang_Radiologi_Ranap().equals("")){
            akuntindakanradiologi.SetAkunTindakanRadiologi();
        }

        boolean sukses=true;
        double[] lamaLabRalan=new double[8],lamaLabRanap=new double[8],baruLab=new double[8],
                 lamaRadRalan=new double[8],lamaRadRanap=new double[8],baruRad=new double[8],
                 lamaTndRanap=new double[7],baruTnd=new double[7],lamaObat=new double[1],baruObat=new double[1],
                 lamaObatRalan=new double[1];
        if(!keRalan&&akunobatranap.getSuspen_Piutang_Obat_Ranap().equals("")){
            akunobatranap.SetAkunObatRanap();
        }
        if(!keRalan&&obatRalan&&akunobatralan.getSuspen_Piutang_Obat_Ralan().equals("")){
            akunobatralan.SetAkunObatRalan();
        }
        if(!keRalan&&(akuntindakanranap.getSuspen_Piutang_Tindakan_Ranap().equals("")||akuntindakanranap.getTindakan_Ranap().equals(""))){
            akuntindakanranap.SetAkunTindakanRanap();
        }
        Sequel.AutoComitFalse();
        try {
            List<Periksa> semua=bacaDaftar(norawat);
            if(!keRalan){
                semua.addAll(bacaTindakan(norawat));
                semua.addAll(bacaObat(norawat,"Ranap"));
                if(obatRalan){
                    semua.addAll(bacaObat(norawat,"Ralan"));
                }
            }
            List<Periksa> daftar=new ArrayList<>();
            for(Periksa p:semua){
                if(dipilih(p)){
                    daftar.add(p);
                }
            }
            log("Ditemukan "+daftar.size()+" item terpilih untuk diproses ke "+(keRalan?"tarif tanpa kelas (Ralan)":"tarif "+kelas)+".");
            int ke=0;
            progres(0,daftar.size());
            for(Periksa p:daftar){
                if(!sukses){
                    break;
                }
                ke++;
                log("");
                log("["+ke+"/"+daftar.size()+"] "+p.label()+" - status "+p.status);
                if(p.isTindakan()){
                    sukses=prosesTindakan(norawat,p,lamaTndRanap,baruTnd);
                    progres(ke,daftar.size());
                    continue;
                }
                if(p.isObat()){
                    sukses=prosesObat(norawat,p,p.isRalan()?lamaObatRalan:lamaObat,baruObat);
                    progres(ke,daftar.size());
                    continue;
                }
                if(sudahDibayar(norawat,p)){
                    dilewati.add(p.label());
                    log("    Dilewati, jasa medis/perujuk sudah dibayar.");
                    progres(ke,daftar.size());
                    continue;
                }
                double[] lama=jumlahTarif(norawat,p);
                String kdlama=p.kd;
                String kdbaru=p.isLab()?
                        cariTarif("jns_perawatan_lab",p.nama,caraBayarLab,"and jns_perawatan_lab.kategori='"+p.jenis+"' "):
                        cariTarif("jns_perawatan_radiologi",p.nama,caraBayarRad,"");
                if(kdbaru.equals("")){
                    if(p.status.equals(statusBaru)){
                        log("    Tidak ada tarif "+kelas+", tidak ada perubahan.");
                        progres(ke,daftar.size());
                        continue; // status sudah sesuai dan memang tidak ada tarif tujuannya
                    }
                    tidakDitemukan.add(p.label());
                    log("    Tarif "+kelas+" tidak ditemukan, harga & kode tetap.");
                }else if(!kdbaru.equals(p.kd)){
                    log("    Kode tujuan : "+kdbaru);
                    if(!salinTemplate(p,kdbaru)){
                        log("    GAGAL menyalin item template ke "+kdbaru+".");
                        sukses=false;
                        break;
                    }
                    String alasan=alasanKodeTetap(norawat,p,kdbaru);
                    if(alasan.equals("")){
                        sukses=gantiKode(norawat,p,kdbaru);
                        if(sukses){
                            jmlKode++;
                            p.kd=kdbaru;
                            log("    Kode diganti "+kdlama+" -> "+kdbaru+".");
                        }
                    }else{
                        kodeTetap.add(p.label()+" -> "+alasan);
                        log("    Kode tetap ("+alasan+"), tarif disesuaikan.");
                        sukses=updateTarif(norawat,p,kdbaru);
                    }
                }else{
                    log("    Kode sudah sesuai, tarif disegarkan.");
                    sukses=updateTarif(norawat,p,kdbaru);
                }
                if(sukses){
                    sukses=Sequel.queryu2tf("update "+(p.isLab()?"periksa_lab":"periksa_radiologi")+" set status=? "+
                            "where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",5,new String[]{statusBaru,norawat,p.kd,p.tgl,p.jam});
                }
                if(sukses){
                    double[] baru=jumlahTarif(norawat,p);
                    if(p.status.equals(statusBaru)&&p.kd.equals(kdlama)&&java.util.Arrays.equals(lama,baru)){
                        // mis. kode harus tetap & tarif sudah sama: tidak perlu jurnal koreksi bernilai nol
                        log("    Tidak ada perubahan tarif.");
                        progres(ke,daftar.size());
                        continue;
                    }
                    log("    Tarif "+rupiah(lama[0])+" -> "+rupiah(baru[0])+", status "+p.status+" -> "+statusBaru+".");
                    if(p.isLab()){
                        tambahKe(p.isRalan()?lamaLabRalan:lamaLabRanap,lama);tambahKe(baruLab,baru);jmlLab++;
                    }else{
                        tambahKe(p.isRalan()?lamaRadRalan:lamaRadRanap,lama);tambahKe(baruRad,baru);jmlRad++;
                    }
                }else{
                    log("    GAGAL memperbarui data pemeriksaan.");
                }
                progres(ke,daftar.size());
            }

            // ===== Jurnal: balik nilai lama sesuai status asal, posting nilai baru sesuai status tujuan =====
            if(sukses){
                log("");
                log("Membuat jurnal koreksi...");
            }
            String oleh=" OLEH "+akses.getkode(),tujuan=keRalan?"RAWAT JALAN (BATAL RAWAT INAP)":"RAWAT INAP "+kelas.toUpperCase();
            if(sukses&&adaNilai(lamaLabRalan)){
                sukses=posting(akunLabRalan(),lamaLabRalan,true,norawat,"KOREKSI PEMERIKSAAN LABORAT RAWAT JALAN KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(lamaLabRanap)){
                sukses=posting(akunLabRanap(),lamaLabRanap,true,norawat,"KOREKSI PEMERIKSAAN LABORAT RAWAT INAP KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(baruLab)){
                sukses=posting(keRalan?akunLabRalan():akunLabRanap(),baruLab,false,norawat,"PEMERIKSAAN LABORAT "+tujuan+" (PENYESUAIAN TARIF)"+oleh);
            }
            if(sukses&&adaNilai(lamaRadRalan)){
                sukses=posting(akunRadRalan(),lamaRadRalan,true,norawat,"KOREKSI PEMERIKSAAN RADIOLOGI RAWAT JALAN KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(lamaRadRanap)){
                sukses=posting(akunRadRanap(),lamaRadRanap,true,norawat,"KOREKSI PEMERIKSAAN RADIOLOGI RAWAT INAP KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(baruRad)){
                sukses=posting(keRalan?akunRadRalan():akunRadRanap(),baruRad,false,norawat,"PEMERIKSAAN RADIOLOGI "+tujuan+" (PENYESUAIAN TARIF)"+oleh);
            }
            if(sukses&&adaNilai(lamaTndRanap)){
                sukses=posting(akunTndRanap(),lamaTndRanap,true,norawat,"KOREKSI TINDAKAN RAWAT INAP KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(baruTnd)){
                sukses=posting(akunTndRanap(),baruTnd,false,norawat,"TINDAKAN "+tujuan+" (PENYESUAIAN TARIF)"+oleh);
            }
            if(sukses&&adaNilai(lamaObatRalan)){
                sukses=posting(akunObatRalan(),lamaObatRalan,true,norawat,"KOREKSI OBAT RAWAT JALAN/UGD KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(lamaObat)){
                sukses=posting(akunObatRanap(),lamaObat,true,norawat,"KOREKSI OBAT RAWAT INAP KE "+tujuan+oleh);
            }
            if(sukses&&adaNilai(baruObat)){
                sukses=posting(akunObatRanap(),baruObat,false,norawat,"OBAT "+tujuan+" (PENYESUAIAN HARGA)"+oleh);
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Update Tarif Kelas : "+e);
            log("ERROR : "+e.getMessage());
            sukses=false;
        }

        log("");
        if(sukses){
            Sequel.Commit();
            log("SELESAI. Semua perubahan disimpan.");
        }else{
            Sequel.RollBack();
            log("GAGAL. Semua perubahan dibatalkan (rollback), data kembali seperti semula.");
        }
        Sequel.AutoComitTrue();
        return sukses;
    }

    /**
     * Satu tindakan Ranap kelas lain: kode & tarif diganti ke kelas kamar terakhir.
     * Nilai lama/baru ditambahkan ke penampung jurnal. false hanya bila query gagal (seluruh proses di-rollback).
     */
    private boolean prosesTindakan(String norawat,Periksa p,double[] lamaRanap,double[] baru) throws Exception{
        if(p.dibayar){
            dilewati.add(p.label());
            log("    Dilewati, jasa medis sudah dibayar.");
            return true;
        }
        String[] tujuan=cariTarifTindakan(p);
        if(tujuan==null){
            tidakDitemukan.add(p.label());
            log("    Tarif tindakan "+kelas+" tidak ditemukan / bernilai 0, tidak ada perubahan.");
            return true;
        }
        String kdbaru=tujuan[0],kdlama=p.kd;
        double[] lama=jumlahTarifTindakan(norawat,p);
        String alasan=kdbaru.equals(p.kd)?"":alasanTindakanTetap(norawat,p,kdbaru);
        if(kdbaru.equals(p.kd)){
            log("    Kode sudah sesuai, tarif disegarkan.");
            if(!updateTindakanRanap(norawat,p,kdbaru,false)){
                log("    GAGAL memperbarui tarif tindakan.");
                return false;
            }
        }else if(alasan.equals("")){
            if(!updateTindakanRanap(norawat,p,kdbaru,true)){
                log("    GAGAL mengganti kode tindakan.");
                return false;
            }
            p.kd=kdbaru;
            jmlKode++;
            log("    Kode diganti "+kdlama+" -> "+kdbaru+".");
        }else{
            kodeTetap.add(p.label()+" -> "+alasan);
            log("    Kode tetap ("+alasan+"), tarif disesuaikan.");
            if(!updateTindakanRanap(norawat,p,kdbaru,false)){
                log("    GAGAL memperbarui tarif tindakan.");
                return false;
            }
        }
        double[] sesudah=jumlahTarifTindakan(norawat,p);
        if(p.kd.equals(kdlama)&&java.util.Arrays.equals(lama,sesudah)){
            log("    Tidak ada perubahan tarif.");
            return true;
        }
        log("    Tarif "+rupiah(lama[0])+" -> "+rupiah(sesudah[0])+".");
        tambahKe(lamaRanap,lama);
        tambahKe(baru,sesudah);
        jmlTnd++;
        return true;
    }

    /** Penerima laporan jalannya proses, dipanggil dari thread proses. */
    public interface Pantau {
        void tulis(String pesan);
        void progres(int ke,int total);
    }

    public void setPantau(Pantau pantau){
        this.pantau=pantau;
    }

    private void log(String pesan){
        if(pantau!=null){
            pantau.tulis(pesan);
        }
    }

    private void progres(int ke,int total){
        if(pantau!=null){
            pantau.progres(ke,total);
        }
    }

    private String rupiah(double nilai){
        return String.format("Rp %,.0f",nilai);
    }

    /** Jasa medis/perujuk yang sudah dibayar tidak boleh diubah nilainya. */
    private boolean sudahDibayar(String norawat,Periksa p) throws Exception{
        String[] tabel=p.isLab()?
                new String[]{"bayar_periksa_lab","bayar_periksa_lab_perujuk","bayar_detail_periksa_lab","bayar_detail_periksa_lab_perujuk"}:
                new String[]{"bayar_periksa_radiologi","bayar_periksa_radiologi_perujuk"};
        for(String t:tabel){
            if(adaTabel(t)&&hitung("select count(*) from "+t+" where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",
                    norawat,p.kd,p.tgl,p.jam)>0){
                return true;
            }
        }
        return false;
    }

    /**
     * Kode tarif kelas umumnya dibuat tanpa item template hasil lab. Jika kode tujuan belum punya
     * item sama sekali, item disalin dari kode asal (nama item, satuan, nilai rujukan, tarif item,
     * urutan) agar hasil lab bisa ikut dipindah. Kode yang sudah punya item tidak disentuh.
     */
    private boolean salinTemplate(Periksa p,String kdbaru) throws Exception{
        if(!perluSalinTemplate(p,kdbaru)){
            return true;
        }
        boolean ok=Sequel.queryu2tf(
            "insert into template_laboratorium (kd_jenis_prw,Pemeriksaan,satuan,nilai_rujukan_ld,nilai_rujukan_la,nilai_rujukan_pd,"+
            "nilai_rujukan_pa,bagian_rs,bhp,bagian_perujuk,bagian_dokter,bagian_laborat,kso,menejemen,biaya_item,urut) "+
            "select ?,Pemeriksaan,satuan,nilai_rujukan_ld,nilai_rujukan_la,nilai_rujukan_pd,nilai_rujukan_pa,bagian_rs,bhp,"+
            "bagian_perujuk,bagian_dokter,bagian_laborat,kso,menejemen,biaya_item,urut from template_laboratorium "+
            "where kd_jenis_prw=? order by id_template",2,new String[]{kdbaru,p.kd});
        if(ok){
            templateDisalin.add(p.kd+" -> "+kdbaru);
            log("    Kode "+kdbaru+" belum punya item hasil lab, item template disalin dari "+p.kd+".");
        }
        return ok;
    }

    /** Kode tujuan lab PK/MB belum punya item template sama sekali, sedangkan kode asal punya. */
    private boolean perluSalinTemplate(Periksa p,String kdbaru) throws Exception{
        return (p.jenis.equals("PK")||p.jenis.equals("MB"))&&
                hitung("select count(*) from template_laboratorium where kd_jenis_prw=?",kdbaru)==0&&
                hitung("select count(*) from template_laboratorium where kd_jenis_prw=?",p.kd)>0;
    }

    /** Kosong jika kode aman diganti, selain itu alasan kode dipertahankan. */
    private String alasanKodeTetap(String norawat,Periksa p,String kdbaru) throws Exception{
        return alasanKodeTetap(norawat,p,kdbaru,false);
    }

    /** templateAkanDisalin=true: cek kecocokan item dilewati karena item tujuan disalin dari kode asal. */
    private String alasanKodeTetap(String norawat,Periksa p,String kdbaru,boolean templateAkanDisalin) throws Exception{
        String tabelPeriksa=p.isLab()?"periksa_lab":"periksa_radiologi";
        if(hitung("select count(*) from "+tabelPeriksa+" where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",
                norawat,kdbaru,p.tgl,p.jam)>0){
            return "kode "+kdbaru+" sudah ada di waktu periksa yang sama";
        }
        if(p.isLab()&&!templateAkanDisalin&&!templateCocok(
                "from detail_periksa_lab d inner join template_laboratorium t1 on t1.id_template=d.id_template "+
                "where d.no_rawat=? and d.kd_jenis_prw=? and d.tgl_periksa=? and d.jam=?",kdbaru,norawat,p.kd,p.tgl,p.jam)){
            return "item hasil lab tidak semua ada di template "+kdbaru;
        }
        if(p.jenis.equals("RAD")&&adaTabel("satu_sehat_imagingstudy")&&hitung(
                "select count(*) from satu_sehat_imagingstudy where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",
                norawat,p.kd,p.tgl,p.jam)>0){
            return "sudah dikirim ke SatuSehat";
        }
        for(String noorder:cariOrder(norawat,p)){
            if(hitung("select count(*) from "+tabelPemeriksaanOrder(p)+" where noorder=? and kd_jenis_prw=?",noorder,kdbaru)>0){
                return "kode "+kdbaru+" sudah ada di permintaan "+noorder;
            }
            String detail=tabelDetailOrder(p);
            if(detail!=null&&!templateAkanDisalin&&!templateCocok(
                    "from "+detail+" d inner join template_laboratorium t1 on t1.id_template=d.id_template "+
                    "where d.noorder=? and d.kd_jenis_prw=?",kdbaru,noorder,p.kd)){
                return "item permintaan "+noorder+" tidak semua ada di template "+kdbaru;
            }
            for(String t:tabelSatuSehat(p)){
                if(adaTabel(t)&&hitung("select count(*) from "+t+" where noorder=? and kd_jenis_prw=?",noorder,p.kd)>0){
                    return "sudah dikirim ke SatuSehat";
                }
            }
        }
        return "";
    }

    /** Ganti kd_jenis_prw beserta tarif, id_template hasil, data PA dan permintaan. */
    private boolean gantiKode(String norawat,Periksa p,String kdbaru) throws Exception{
        boolean ok;
        String[] kunci={norawat,p.kd,p.tgl,p.jam};
        if(p.isLab()){
            ok=Sequel.queryu2tf(
                "update periksa_lab p inner join jns_perawatan_lab j on j.kd_jenis_prw=? set p.kd_jenis_prw=j.kd_jenis_prw,"+
                "p.bagian_rs=j.bagian_rs,p.bhp=j.bhp,p.tarif_perujuk=j.tarif_perujuk,p.tarif_tindakan_dokter=j.tarif_tindakan_dokter,"+
                "p.tarif_tindakan_petugas=j.tarif_tindakan_petugas,p.kso=j.kso,p.menejemen=j.menejemen,p.biaya=j.total_byr "+
                "where p.no_rawat=? and p.kd_jenis_prw=? and p.tgl_periksa=? and p.jam=?",5,gabung(kdbaru,kunci));
            ok=ok&&Sequel.queryu2tf(
                "update detail_periksa_lab d inner join template_laboratorium t1 on t1.id_template=d.id_template "+
                "inner join template_laboratorium t2 on t2.id_template="+MAP_TEMPLATE+" "+
                "set d.kd_jenis_prw=t2.kd_jenis_prw,d.id_template=t2.id_template,d.bagian_rs=t2.bagian_rs,d.bhp=t2.bhp,"+
                "d.bagian_perujuk=t2.bagian_perujuk,d.bagian_dokter=t2.bagian_dokter,d.bagian_laborat=t2.bagian_laborat,"+
                "d.kso=t2.kso,d.menejemen=t2.menejemen,d.biaya_item=t2.biaya_item "+
                "where d.no_rawat=? and d.kd_jenis_prw=? and d.tgl_periksa=? and d.jam=?",5,gabung(kdbaru,kunci));
            if(p.jenis.equals("PA")){
                ok=ok&&Sequel.queryu2tf("update detail_periksa_labpa set kd_jenis_prw=? where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",
                        5,gabung(kdbaru,kunci));
                ok=ok&&Sequel.queryu2tf("update detail_periksa_labpa_gambar set kd_jenis_prw=? where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",
                        5,gabung(kdbaru,kunci));
            }
        }else{
            ok=Sequel.queryu2tf(
                "update periksa_radiologi p inner join jns_perawatan_radiologi j on j.kd_jenis_prw=? set p.kd_jenis_prw=j.kd_jenis_prw,"+
                "p.bagian_rs=j.bagian_rs,p.bhp=j.bhp,p.tarif_perujuk=j.tarif_perujuk,p.tarif_tindakan_dokter=j.tarif_tindakan_dokter,"+
                "p.tarif_tindakan_petugas=j.tarif_tindakan_petugas,p.kso=j.kso,p.menejemen=j.menejemen,p.biaya=j.total_byr "+
                "where p.no_rawat=? and p.kd_jenis_prw=? and p.tgl_periksa=? and p.jam=?",5,gabung(kdbaru,kunci));
        }
        for(String noorder:cariOrder(norawat,p)){
            if(!ok){
                break;
            }
            String detail=tabelDetailOrder(p);
            if(detail!=null){
                ok=Sequel.queryu2tf(
                    "update "+detail+" d inner join template_laboratorium t1 on t1.id_template=d.id_template "+
                    "inner join template_laboratorium t2 on t2.id_template="+MAP_TEMPLATE+" "+
                    "set d.kd_jenis_prw=t2.kd_jenis_prw,d.id_template=t2.id_template where d.noorder=? and d.kd_jenis_prw=?",
                    3,new String[]{kdbaru,noorder,p.kd});
            }
            ok=ok&&Sequel.queryu2tf("update "+tabelPemeriksaanOrder(p)+" set kd_jenis_prw=? where noorder=? and kd_jenis_prw=?",
                    3,new String[]{kdbaru,noorder,p.kd});
        }
        return ok;
    }

    /** Hanya nilai tarif yang disesuaikan, kode tetap. */
    private boolean updateTarif(String norawat,Periksa p,String kdbaru){
        String[] param=gabung(kdbaru,new String[]{norawat,p.kd,p.tgl,p.jam});
        if(!p.isLab()){
            return Sequel.queryu2tf(
                "update periksa_radiologi p inner join jns_perawatan_radiologi j on j.kd_jenis_prw=? set p.bagian_rs=j.bagian_rs,p.bhp=j.bhp,"+
                "p.tarif_perujuk=j.tarif_perujuk,p.tarif_tindakan_dokter=j.tarif_tindakan_dokter,p.tarif_tindakan_petugas=j.tarif_tindakan_petugas,"+
                "p.kso=j.kso,p.menejemen=j.menejemen,p.biaya=j.total_byr where p.no_rawat=? and p.kd_jenis_prw=? and p.tgl_periksa=? and p.jam=?",5,param);
        }
        return Sequel.queryu2tf(
                "update periksa_lab p inner join jns_perawatan_lab j on j.kd_jenis_prw=? set p.bagian_rs=j.bagian_rs,p.bhp=j.bhp,"+
                "p.tarif_perujuk=j.tarif_perujuk,p.tarif_tindakan_dokter=j.tarif_tindakan_dokter,p.tarif_tindakan_petugas=j.tarif_tindakan_petugas,"+
                "p.kso=j.kso,p.menejemen=j.menejemen,p.biaya=j.total_byr where p.no_rawat=? and p.kd_jenis_prw=? and p.tgl_periksa=? and p.jam=?",5,param)&&
            Sequel.queryu2tf(
                "update detail_periksa_lab d inner join template_laboratorium t1 on t1.id_template=d.id_template "+
                "inner join template_laboratorium t2 on t2.id_template="+MAP_TEMPLATE+" "+
                "set d.bagian_rs=t2.bagian_rs,d.bhp=t2.bhp,d.bagian_perujuk=t2.bagian_perujuk,d.bagian_dokter=t2.bagian_dokter,"+
                "d.bagian_laborat=t2.bagian_laborat,d.kso=t2.kso,d.menejemen=t2.menejemen,d.biaya_item=t2.biaya_item "+
                "where d.no_rawat=? and d.kd_jenis_prw=? and d.tgl_periksa=? and d.jam=?",5,param);
    }

    /** Setiap item harus punya pasangan nama di template kode tujuan, dan pasangannya tidak boleh dobel. */
    private boolean templateCocok(String fromWhere,String kdbaru,String... param) throws Exception{
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select count(*),count(m),count(distinct m) from (select "+MAP_TEMPLATE+" m "+fromWhere+") z")){
            ps.setString(1,kdbaru);
            for(int i=0;i<param.length;i++){
                ps.setString(i+2,param[i]);
            }
            try (ResultSet rs=ps.executeQuery()){
                rs.next();
                return rs.getInt(1)==rs.getInt(2)&&rs.getInt(2)==rs.getInt(3);
            }
        }
    }

    /** No. order permintaan yang hasilnya adalah pemeriksaan ini. */
    private List<String> cariOrder(String norawat,Periksa p) throws Exception{
        String tabel=p.jenis.equals("RAD")?"permintaan_radiologi":p.jenis.equals("PA")?"permintaan_labpa":p.jenis.equals("MB")?"permintaan_labmb":"permintaan_lab";
        List<String> hasil=new ArrayList<>();
        if(!adaTabel(tabel)){
            return hasil;
        }
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select o.noorder from "+tabel+" o inner join "+tabelPemeriksaanOrder(p)+" d on d.noorder=o.noorder "+
                "where o.no_rawat=? and o.tgl_hasil=? and o.jam_hasil=? and d.kd_jenis_prw=?")){
            ps.setString(1,norawat);
            ps.setString(2,p.tgl);
            ps.setString(3,p.jam);
            ps.setString(4,p.kd);
            try (ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    hasil.add(rs.getString(1));
                }
            }
        }
        return hasil;
    }

    private String tabelPemeriksaanOrder(Periksa p){
        return p.jenis.equals("RAD")?"permintaan_pemeriksaan_radiologi":p.jenis.equals("PA")?"permintaan_pemeriksaan_labpa":
               p.jenis.equals("MB")?"permintaan_pemeriksaan_labmb":"permintaan_pemeriksaan_lab";
    }

    private String tabelDetailOrder(Periksa p){
        return p.jenis.equals("PK")?"permintaan_detail_permintaan_lab":p.jenis.equals("MB")?"permintaan_detail_permintaan_labmb":null;
    }

    private String[] tabelSatuSehat(Periksa p){
        if(p.jenis.equals("RAD")){
            return new String[]{"satu_sehat_servicerequest_radiologi","satu_sehat_specimen_radiologi","satu_sehat_observation_radiologi","satu_sehat_diagnosticreport_radiologi"};
        }else if(p.jenis.equals("PK")){
            return new String[]{"satu_sehat_servicerequest_lab","satu_sehat_specimen_lab","satu_sehat_observation_lab","satu_sehat_diagnosticreport_lab"};
        }else if(p.jenis.equals("MB")){
            return new String[]{"satu_sehat_servicerequest_lab_mb","satu_sehat_specimen_lab_mb","satu_sehat_observation_lab_mb","satu_sehat_diagnosticreport_lab_mb"};
        }
        return new String[]{};
    }

    /** Total tarif satu pemeriksaan (header + item detail lab), urutan sesuai akun jurnal. */
    private double[] jumlahTarif(String norawat,Periksa p) throws Exception{
        double[] hasil=jumlah(
            "select ifnull(sum(biaya),0),ifnull(sum(tarif_tindakan_dokter),0),ifnull(sum(tarif_tindakan_petugas),0),ifnull(sum(bhp),0),"+
            "ifnull(sum(kso),0),ifnull(sum(bagian_rs),0),ifnull(sum(tarif_perujuk),0),ifnull(sum(menejemen),0) from "+
            (p.isLab()?"periksa_lab":"periksa_radiologi")+" where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",norawat,p);
        if(p.isLab()){
            tambahKe(hasil,jumlah(
                "select ifnull(sum(biaya_item),0),ifnull(sum(bagian_dokter),0),ifnull(sum(bagian_laborat),0),ifnull(sum(bhp),0),"+
                "ifnull(sum(kso),0),ifnull(sum(bagian_rs),0),ifnull(sum(bagian_perujuk),0),ifnull(sum(menejemen),0) from detail_periksa_lab "+
                "where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?",norawat,p));
        }
        return hasil;
    }

    private double[] jumlah(String sql,String norawat,Periksa p) throws Exception{
        double[] hasil=new double[8];
        try (PreparedStatement ps=koneksi.prepareStatement(sql)){
            ps.setString(1,norawat);
            ps.setString(2,p.kd);
            ps.setString(3,p.tgl);
            ps.setString(4,p.jam);
            try (ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    for(int i=0;i<8;i++){
                        hasil[i]=rs.getDouble(i+1);
                    }
                }
            }
        }
        return hasil;
    }

    private void tambahKe(double[] tujuan,double[] nilai){
        for(int i=0;i<tujuan.length;i++){
            tujuan[i]+=nilai[i];
        }
    }

    private int hitung(String sql,String... param) throws Exception{
        try (PreparedStatement ps=koneksi.prepareStatement(sql)){
            for(int i=0;i<param.length;i++){
                ps.setString(i+1,param[i]);
            }
            try (ResultSet rs=ps.executeQuery()){
                return rs.next()?rs.getInt(1):0;
            }
        }
    }

    /** Beberapa tabel (SatuSehat, PA/MB, bayar perujuk) belum tentu ada di semua versi database. */
    private boolean adaTabel(String tabel) throws Exception{
        Boolean ada=adaTabel.get(tabel);
        if(ada==null){
            ada=hitung("select count(*) from information_schema.tables where table_schema=database() and table_name=?",tabel)>0;
            adaTabel.put(tabel,ada);
        }
        return ada;
    }

    private String[] gabung(String awal,String[] sisa){
        String[] hasil=new String[sisa.length+1];
        hasil[0]=awal;
        System.arraycopy(sisa,0,hasil,1,sisa.length);
        return hasil;
    }

    /**
     * Kode tarif dengan nama sama untuk kelas tujuan; utamakan cara bayar yang persis.
     * Ke kelas kamar: kelas harus persis sama. Kembali tanpa kelas: kelas 'Rawat Jalan' atau '-'
     * (sama seperti pilihan tarif saat input lab/radiologi Ralan), utamakan 'Rawat Jalan'.
     */
    private String cariTarif(String tabel,String nama,String caraBayar,String filterTambahan){
        String filterPj=caraBayar.equals("Yes")?"and ("+tabel+".kd_pj=? or "+tabel+".kd_pj='-') ":"";
        String filterKelas=keRalan?"and ("+tabel+".kelas=? or "+tabel+".kelas='-') ":"and "+tabel+".kelas=? ";
        String sql="select "+tabel+".kd_jenis_prw from "+tabel+" where "+tabel+".nm_perawatan=? and "+tabel+".status='1' "+
                   filterKelas+filterPj+filterTambahan+
                   "order by ("+tabel+".kd_pj=?) desc,("+tabel+".kelas='"+KELAS_TANPA_KELAS+"') desc limit 1";
        try (PreparedStatement ps=koneksi.prepareStatement(sql)){
            int i=1;
            ps.setString(i++,nama);
            ps.setString(i++,kelas);
            if(caraBayar.equals("Yes")){
                ps.setString(i++,kdpj);
            }
            ps.setString(i++,kdpj);
            try (ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    return rs.getString(1);
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Cari Tarif Kelas : "+e);
        }
        return "";
    }

    private boolean adaNilai(double[] nilai){
        for(double n:nilai){
            if(n>0){
                return true;
            }
        }
        return false;
    }

    /**
     * akun[i] = {rek debet, nama debet, rek kredit, nama kredit} saat posting normal,
     * dengan urutan i sama seperti urutan nilai total. balik=true menukar posisi debet/kredit.
     */
    private boolean posting(String[][] akun,double[] nilai,boolean balik,String norawat,String keterangan){
        boolean ok=Sequel.queryutf("delete from tampjurnal");
        for(int i=0;i<akun.length&&ok;i++){
            if(nilai[i]>0){
                ok=simpanTamp(akun[i][0],akun[i][1],nilai[i],!balik)&&simpanTamp(akun[i][2],akun[i][3],nilai[i],balik);
            }
        }
        if(ok){
            ok=jur.simpanJurnal(norawat,"U",keterangan);
        }
        log("    "+(ok?"Jurnal : ":"GAGAL jurnal : ")+keterangan+" ("+rupiah(nilai[0])+")");
        return ok;
    }

    private boolean simpanTamp(String rek,String nama,double nilai,boolean debet){
        if(debet){
            return Sequel.menyimpantf("tampjurnal","'"+rek+"','"+nama+"','"+nilai+"','0'","debet=debet+'"+nilai+"'","kd_rek='"+rek+"'");
        }
        return Sequel.menyimpantf("tampjurnal","'"+rek+"','"+nama+"','0','"+nilai+"'","kredit=kredit+'"+nilai+"'","kd_rek='"+rek+"'");
    }

    private String[][] akunLabRanap(){
        return new String[][]{
            {akuntindakanlaborat.getSuspen_Piutang_Laborat_Ranap(),"Suspen Piutang Laborat Ranap",akuntindakanlaborat.getLaborat_Ranap(),"Pendapatan Laborat Rawat Inap"},
            {akuntindakanlaborat.getBeban_Jasa_Medik_Dokter_Laborat_Ranap(),"Beban Jasa Medik Dokter Laborat Ranap",akuntindakanlaborat.getUtang_Jasa_Medik_Dokter_Laborat_Ranap(),"Utang Jasa Medik Dokter Laborat Ranap"},
            {akuntindakanlaborat.getBeban_Jasa_Medik_Petugas_Laborat_Ranap(),"Beban Jasa Medik Petugas Laborat Ranap",akuntindakanlaborat.getUtang_Jasa_Medik_Petugas_Laborat_Ranap(),"Utang Jasa Medik Petugas Laborat Ranap"},
            {akuntindakanlaborat.getHPP_Persediaan_Laborat_Rawat_inap(),"HPP Persediaan Laborat Rawat Inap",akuntindakanlaborat.getPersediaan_BHP_Laborat_Rawat_Inap(),"Persediaan BHP Laborat Rawat Inap"},
            {akuntindakanlaborat.getBeban_Kso_Laborat_Ranap(),"Beban KSO Laborat Ranap",akuntindakanlaborat.getUtang_Kso_Laborat_Ranap(),"Utang KSO Laborat Ranap"},
            {akuntindakanlaborat.getBeban_Jasa_Sarana_Laborat_Ranap(),"Beban Jasa Sarana Laborat Ranap",akuntindakanlaborat.getUtang_Jasa_Sarana_Laborat_Ranap(),"Utang Jasa Sarana Laborat Ranap"},
            {akuntindakanlaborat.getBeban_Jasa_Perujuk_Laborat_Ranap(),"Beban Jasa Perujuk Laborat Ranap",akuntindakanlaborat.getUtang_Jasa_Perujuk_Laborat_Ranap(),"Utang Jasa Perujuk Laborat Ranap"},
            {akuntindakanlaborat.getBeban_Jasa_Menejemen_Laborat_Ranap(),"Beban Jasa Menejemen Laborat Ranap",akuntindakanlaborat.getUtang_Jasa_Menejemen_Laborat_Ranap(),"Utang Jasa Menejemen Laborat Ranap"}
        };
    }

    private String[][] akunLabRalan(){
        return new String[][]{
            {akuntindakanlaborat.getSuspen_Piutang_Laborat_Ralan(),"Suspen Piutang Laborat Ralan",akuntindakanlaborat.getLaborat_Ralan(),"Pendapatan Laborat Rawat Jalan"},
            {akuntindakanlaborat.getBeban_Jasa_Medik_Dokter_Laborat_Ralan(),"Beban Jasa Medik Dokter Laborat Ralan",akuntindakanlaborat.getUtang_Jasa_Medik_Dokter_Laborat_Ralan(),"Utang Jasa Medik Dokter Laborat Ralan"},
            {akuntindakanlaborat.getBeban_Jasa_Medik_Petugas_Laborat_Ralan(),"Beban Jasa Medik Petugas Laborat Ralan",akuntindakanlaborat.getUtang_Jasa_Medik_Petugas_Laborat_Ralan(),"Utang Jasa Medik Petugas Laborat Ralan"},
            {akuntindakanlaborat.getHPP_Persediaan_Laborat_Rawat_Jalan(),"HPP Persediaan Laborat Rawat Jalan",akuntindakanlaborat.getPersediaan_BHP_Laborat_Rawat_Jalan(),"Persediaan BHP Laborat Rawat Jalan"},
            {akuntindakanlaborat.getBeban_Kso_Laborat_Ralan(),"Beban KSO Laborat Ralan",akuntindakanlaborat.getUtang_Kso_Laborat_Ralan(),"Utang KSO Laborat Ralan"},
            {akuntindakanlaborat.getBeban_Jasa_Sarana_Laborat_Ralan(),"Beban Jasa Sarana Laborat Ralan",akuntindakanlaborat.getUtang_Jasa_Sarana_Laborat_Ralan(),"Utang Jasa Sarana Laborat Ralan"},
            {akuntindakanlaborat.getBeban_Jasa_Perujuk_Laborat_Ralan(),"Beban Jasa Perujuk Laborat Ralan",akuntindakanlaborat.getUtang_Jasa_Perujuk_Laborat_Ralan(),"Utang Jasa Perujuk Laborat Ralan"},
            {akuntindakanlaborat.getBeban_Jasa_Menejemen_Laborat_Ralan(),"Beban Jasa Menejemen Laborat Ralan",akuntindakanlaborat.getUtang_Jasa_Menejemen_Laborat_Ralan(),"Utang Jasa Menejemen Laborat Ralan"}
        };
    }

    private String[][] akunRadRanap(){
        return new String[][]{
            {akuntindakanradiologi.getSuspen_Piutang_Radiologi_Ranap(),"Suspen Piutang Radiologi Ranap",akuntindakanradiologi.getRadiologi_Ranap(),"Pendapatan Radiologi Rawat Inap"},
            {akuntindakanradiologi.getBeban_Jasa_Medik_Dokter_Radiologi_Ranap(),"Beban Jasa Medik Dokter Radiologi Ranap",akuntindakanradiologi.getUtang_Jasa_Medik_Dokter_Radiologi_Ranap(),"Utang Jasa Medik Dokter Radiologi Ranap"},
            {akuntindakanradiologi.getBeban_Jasa_Medik_Petugas_Radiologi_Ranap(),"Beban Jasa Medik Petugas Radiologi Ranap",akuntindakanradiologi.getUtang_Jasa_Medik_Petugas_Radiologi_Ranap(),"Utang Jasa Medik Petugas Radiologi Ranap"},
            {akuntindakanradiologi.getHPP_Persediaan_Radiologi_Rawat_Inap(),"HPP Persediaan Radiologi Rawat Inap",akuntindakanradiologi.getPersediaan_BHP_Radiologi_Rawat_Inap(),"Persediaan BHP Radiologi Rawat Inap"},
            {akuntindakanradiologi.getBeban_Kso_Radiologi_Ranap(),"Beban KSO Radiologi Ranap",akuntindakanradiologi.getUtang_Kso_Radiologi_Ranap(),"Utang KSO Radiologi Ranap"},
            {akuntindakanradiologi.getBeban_Jasa_Sarana_Radiologi_Ranap(),"Beban Jasa Sarana Radiologi Ranap",akuntindakanradiologi.getUtang_Jasa_Sarana_Radiologi_Ranap(),"Utang Jasa Sarana Radiologi Ranap"},
            {akuntindakanradiologi.getBeban_Jasa_Perujuk_Radiologi_Ranap(),"Beban Jasa Perujuk Radiologi Ranap",akuntindakanradiologi.getUtang_Jasa_Perujuk_Radiologi_Ranap(),"Utang Jasa Perujuk Radiologi Ranap"},
            {akuntindakanradiologi.getBeban_Jasa_Menejemen_Radiologi_Ranap(),"Beban Jasa Menejemen Radiologi Ranap",akuntindakanradiologi.getUtang_Jasa_Menejemen_Radiologi_Ranap(),"Utang Jasa Menejemen Radiologi Ranap"}
        };
    }

    /** Urutan sesuai jumlahTarifTindakan: biaya, jm dokter, jm perawat, kso, jasa sarana (material), bhp, menejemen. */

    /** Hanya pendapatan obat; HPP/persediaan tidak berubah karena harga dasar tetap. */
    private String[][] akunObatRalan(){
        return new String[][]{
            {akunobatralan.getSuspen_Piutang_Obat_Ralan(),"Suspen Piutang Obat Ralan",akunobatralan.getObat_Ralan(),"Pendapatan Obat Rawat Jalan"}
        };
    }

    private String[][] akunObatRanap(){
        return new String[][]{
            {akunobatranap.getSuspen_Piutang_Obat_Ranap(),"Suspen Piutang Obat Ranap",akunobatranap.getObat_Ranap(),"Pendapatan Obat Rawat Inap"}
        };
    }

    // ===================== Obat Ranap =====================

    /**
     * Obat pasien berstatus status (Ranap / Ralan) beserta harga baru untuk kelas tujuan. Obat Ranap yang
     * harganya sudah sama tidak ikut; obat Ralan selalu ikut (statusnya dipindah ke Ranap).
     * alasanObat terisi bila harga baru tidak bisa dihitung (baris tetap tampil, tidak bisa dicentang).
     */
    private List<Periksa> bacaObat(String norawat,String status) throws Exception{
        List<Periksa> daftar=new ArrayList<>();
        boolean ralan=status.equals("Ralan");
        if(!ralan){
            obatSesuai=0;obatSesuaiTotal=0;obatTetap=0;
        }
        String kolom=fungsi.HargaBarangTetap.kolomKelas(kelas);
        String persen="";
        try (PreparedStatement ps=koneksi.prepareStatement("select hargajual from set_harga_obat_ranap where kd_pj=? and kelas=?")){
            ps.setString(1,kdpj);
            ps.setString(2,kelas);
            try (ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    persen=rs.getString(1);
                }
            }
        }
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select d.kode_brng,d.tgl_perawatan,d.jam,b.nama_brng,d.no_batch,d.no_faktur,d.h_beli,d.biaya_obat,d.jml,"+
                "d.embalase,d.tuslah,d.total,"+fungsi.HargaBarangTetap.tetap("d",kolom)+" as hargatetap,b.h_beli "+
                "from detail_pemberian_obat d inner join databarang b on b.kode_brng=d.kode_brng "+
                "where d.no_rawat=? and d.status=? order by d.tgl_perawatan,d.jam,b.nama_brng")){
            ps.setString(1,norawat);
            ps.setString(2,status);
            try (ResultSet rs=ps.executeQuery()){
                while(rs.next()){
                    Periksa p=Periksa.obat(status,rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6));
                    p.hBeli=rs.getDouble(7);p.biaya=rs.getDouble(8);p.jml=rs.getDouble(9);
                    p.embalase=rs.getDouble(10);p.tuslah=rs.getDouble(11);p.total=rs.getDouble(12);
                    double tetap=rs.getDouble(13);
                    boolean hargaTetap=!rs.wasNull();
                    if(p.hBeli<=0&&rs.getDouble(14)>0){
                        // obat Ralan tidak menyimpan harga beli: pakai harga beli master barang
                        p.hBeli=rs.getDouble(14);
                        p.hBeliMaster=true;
                    }
                    if(hargaTetap){
                        p.hBeliMaster=false; // harga tetap, harga beli tidak dipakai
                        p.biayaBaru=bulatHargaObat(tetap);
                    }else if(persen.equals("")){
                        p.alasanObat="Persen jenis bayar "+kdpj+" "+kelas+" belum diset di Set Harga Obat Ranap";
                        p.biayaBaru=p.biaya;
                    }else if(p.hBeli<=0){
                        p.alasanObat="Harga beli tidak tersimpan (juga di master barang), harga tidak bisa dihitung ulang";
                        p.biayaBaru=p.biaya;
                    }else{
                        p.biayaBaru=bulatHargaObat(p.hBeli*(1+Double.parseDouble(persen)/100));
                    }
                    if(!ralan&&p.alasanObat.equals("")&&p.biayaBaru==p.biaya){
                        obatSesuai++; // sudah sesuai kelas tujuan
                        obatSesuaiTotal+=p.total;
                        if(hargaTetap){
                            obatTetap++;
                        }
                        continue;
                    }
                    daftar.add(p);
                }
            }
        }
        if(!ralan){
            obatPersen=persen;
        }
        return daftar;
    }

    // ringkasan bacaObat terakhir: baris yang harganya sudah sesuai kelas tujuan (tidak tampil sebagai baris obat)
    private int obatSesuai,obatTetap;
    private double obatSesuaiTotal;
    private String obatPersen="";

    /** Persen dengan koma desimal, mis. 40.91 -> 40,91%. */
    private String teksPersen(String persen){
        return persen.equals("")?"belum diset":new java.math.BigDecimal(persen.trim()).stripTrailingZeros().toPlainString().replace(".",",")+"%";
    }

    /**
     * Baris keterangan (tidak bisa dicentang) untuk obat yang tidak berubah, supaya daftar Obat tidak kosong
     * tanpa penjelasan: obat Ranap yang harganya sudah sesuai kelas tujuan dan obat Ralan/UGD yang tidak diubah.
     */
    private void tambahKeteranganObat(String norawat,List<Banding> hasil,int obatBerubah){
        if(obatSesuai>0){
            Banding b=new Banding();
            b.jenis="Obat Ranap";
            b.kelompok="OBT";
            b.waktu="-";
            b.nama=obatSesuai+" baris obat Ranap"+(obatBerubah>0?" lainnya":"")+" (sudah sesuai)";
            b.status="Ranap";
            b.kdSekarang="-";
            b.kdTujuan="-";
            b.tarifSekarang=obatSesuaiTotal;
            b.tarifTujuan=obatSesuaiTotal;
            b.keterangan="Harga sudah sesuai "+kelas+" (persen "+kdpj+" "+kelas+" = "+teksPersen(obatPersen)+
                    (obatTetap>0?", "+obatTetap+" baris Harga Barang Tetap":"")+"), tidak ada perubahan";
            b.bisaDipilih=false;
            hasil.add(b);
        }else if(obatBerubah==0){
            Banding b=new Banding();
            b.jenis="Obat Ranap";
            b.kelompok="OBT";
            b.waktu="-";
            b.nama="Tidak ada obat Ranap";
            b.status="Ranap";
            b.kdSekarang="-";
            b.kdTujuan="-";
            b.keterangan="Belum ada pemberian obat berstatus Ranap";
            b.bisaDipilih=false;
            hasil.add(b);
        }
        double[] ralan=new double[2];
        try (PreparedStatement ps=koneksi.prepareStatement(
                "select count(*),ifnull(sum(total),0) from detail_pemberian_obat where no_rawat=? and status='Ralan'")){
            ps.setString(1,norawat);
            try (ResultSet rs=ps.executeQuery()){
                if(rs.next()){
                    ralan[0]=rs.getDouble(1);ralan[1]=rs.getDouble(2);
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi Keterangan Obat Ralan : "+e);
        }
        if(ralan[0]>0&&!obatRalan){
            Banding b=new Banding();
            b.jenis="Obat Ralan/UGD";
            b.kelompok="OBT";
            b.waktu="-";
            b.nama=fmt(ralan[0])+" baris obat Ralan/UGD (tidak diubah)";
            b.status="Ralan";
            b.kdSekarang="-";
            b.kdTujuan="-";
            b.tarifSekarang=ralan[1];
            b.tarifTujuan=ralan[1];
            b.keterangan="Mengikuti Set Harga Obat Ralan, tidak diubah (centang Resep Ralan untuk ikut diupdate ke "+kelas+")";
            b.bisaDipilih=false;
            hasil.add(b);
        }
    }

    /** Sama seperti Valid.roundUp(harga,100) di form beri obat. */
    private double bulatHargaObat(double harga){
        if(koneksiDB.PEMBULATANHARGAOBAT().equals("yes")){
            return harga%100==0?(int)harga:((int)(harga/100)+1)*100;
        }
        return Math.round(harga);
    }

    /** Total satu baris obat seperti saat disimpan: round(embalase + tuslah + harga x jml). */
    private double totalObat(Periksa p,double harga){
        return Math.round(p.embalase+p.tuslah+harga*p.jml);
    }

    private boolean prosesObat(String norawat,Periksa p,double[] lama,double[] baru) throws Exception{
        if(!p.alasanObat.equals("")){
            tidakDitemukan.add(p.label()+" -> "+p.alasanObat);
            log("    "+p.alasanObat+", tidak ada perubahan.");
            return true;
        }
        double totalBaru=totalObat(p,p.biayaBaru);
        List<String> param=new ArrayList<>();
        param.add(String.valueOf(p.biayaBaru));param.add(String.valueOf(totalBaru));
        param.add(p.tgl);param.add(p.jam);param.add(norawat);param.add(p.kd);param.add(p.noBatch);param.add(p.noFaktur);param.add(p.status);
        if(ubah("update detail_pemberian_obat set biaya_obat=?,total=?,status='Ranap' where tgl_perawatan=? and jam=? and no_rawat=? "+
                "and kode_brng=? and no_batch=? and no_faktur=? and status=?",param)!=1){
            log("    GAGAL memperbarui harga obat.");
            return false;
        }
        log("    Harga "+rupiah(p.biaya)+" -> "+rupiah(p.biayaBaru)+" x "+fmt(p.jml)+", total "+rupiah(p.total)+" -> "+rupiah(totalBaru)+
                (p.isRalan()?", status Ralan -> Ranap.":"."));
        lama[0]+=p.total;
        baru[0]+=totalBaru;
        jmlObat++;
        return true;
    }

    private String fmt(double n){
        return n==Math.rint(n)?String.format("%,.0f",n):String.format("%,.2f",n);
    }

    private String[][] akunTndRanap(){
        return new String[][]{
            {akuntindakanranap.getSuspen_Piutang_Tindakan_Ranap(),"Suspen Piutang Tindakan Ranap",akuntindakanranap.getTindakan_Ranap(),"Pendapatan Tindakan Rawat Inap"},
            {akuntindakanranap.getBeban_Jasa_Medik_Dokter_Tindakan_Ranap(),"Beban Jasa Medik Dokter Tindakan Ranap",akuntindakanranap.getUtang_Jasa_Medik_Dokter_Tindakan_Ranap(),"Utang Jasa Medik Dokter Tindakan Ranap"},
            {akuntindakanranap.getBeban_Jasa_Medik_Paramedis_Tindakan_Ranap(),"Beban Jasa Medik Paramedis Tindakan Ranap",akuntindakanranap.getUtang_Jasa_Medik_Paramedis_Tindakan_Ranap(),"Utang Jasa Medik Paramedis Tindakan Ranap"},
            {akuntindakanranap.getBeban_KSO_Tindakan_Ranap(),"Beban KSO Tindakan Ranap",akuntindakanranap.getUtang_KSO_Tindakan_Ranap(),"Utang KSO Tindakan Ranap"},
            {akuntindakanranap.getBeban_Jasa_Sarana_Tindakan_Ranap(),"Beban Jasa Sarana Tindakan Ranap",akuntindakanranap.getUtang_Jasa_Sarana_Tindakan_Ranap(),"Utang Jasa Sarana Tindakan Ranap"},
            {akuntindakanranap.getHPP_BHP_Tindakan_Ranap(),"HPP BHP Tindakan Ranap",akuntindakanranap.getPersediaan_BHP_Tindakan_Ranap(),"Persediaan BHP Tindakan Ranap"},
            {akuntindakanranap.getBeban_Jasa_Menejemen_Tindakan_Ranap(),"Beban Jasa Menejemen Tindakan Ranap",akuntindakanranap.getUtang_Jasa_Menejemen_Tindakan_Ranap(),"Utang Jasa Menejemen Tindakan Ranap"}
        };
    }

    private String[][] akunRadRalan(){
        return new String[][]{
            {akuntindakanradiologi.getSuspen_Piutang_Radiologi_Ralan(),"Suspen Piutang Radiologi Ralan",akuntindakanradiologi.getRadiologi_Ralan(),"Pendapatan Radiologi Rawat Jalan"},
            {akuntindakanradiologi.getBeban_Jasa_Medik_Dokter_Radiologi_Ralan(),"Beban Jasa Medik Dokter Radiologi Ralan",akuntindakanradiologi.getUtang_Jasa_Medik_Dokter_Radiologi_Ralan(),"Utang Jasa Medik Dokter Radiologi Ralan"},
            {akuntindakanradiologi.getBeban_Jasa_Medik_Petugas_Radiologi_Ralan(),"Beban Jasa Medik Petugas Radiologi Ralan",akuntindakanradiologi.getUtang_Jasa_Medik_Petugas_Radiologi_Ralan(),"Utang Jasa Medik Petugas Radiologi Ralan"},
            {akuntindakanradiologi.getHPP_Persediaan_Radiologi_Rawat_Jalan(),"HPP Persediaan Radiologi Rawat Jalan",akuntindakanradiologi.getPersediaan_BHP_Radiologi_Rawat_Jalan(),"Persediaan BHP Radiologi Rawat Jalan"},
            {akuntindakanradiologi.getBeban_Kso_Radiologi_Ralan(),"Beban KSO Radiologi Ralan",akuntindakanradiologi.getUtang_Kso_Radiologi_Ralan(),"Utang KSO Radiologi Ralan"},
            {akuntindakanradiologi.getBeban_Jasa_Sarana_Radiologi_Ralan(),"Beban Jasa Sarana Radiologi Ralan",akuntindakanradiologi.getUtang_Jasa_Sarana_Radiologi_Ralan(),"Utang Jasa Sarana Radiologi Ralan"},
            {akuntindakanradiologi.getBeban_Jasa_Perujuk_Radiologi_Ralan(),"Beban Jasa Perujuk Radiologi Ralan",akuntindakanradiologi.getUtang_Jasa_Perujuk_Radiologi_Ralan(),"Utang Jasa Perujuk Radiologi Ralan"},
            {akuntindakanradiologi.getBeban_Jasa_Menejemen_Radiologi_Ralan(),"Beban Jasa Menejemen Radiologi Ralan",akuntindakanradiologi.getUtang_Jasa_Menejemen_Radiologi_Ralan(),"Utang Jasa Menejemen Radiologi Ralan"}
        };
    }
}
