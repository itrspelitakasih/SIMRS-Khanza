package keuangan;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.table.TableModel;

/**
 * RSPK: sheet "Per Kelompok" Ekspor Rincian billing ranap = susunan nota PAMA (webapps billing/LaporanBillingPAMA.php),
 * tanpa diskon. Kelompok & urutan sama dengan nota: LABORATORIUM, EKG, RADIOLOGI, USG, OBAT-OBATAN, ALKES & BHP,
 * PELAYANAN MEDIS, LAIN-LAIN. EKG (pemeriksaan radiologi maupun tindakan bernama EKG/ECG) dan USG berdiri sendiri.
 * Aturan pemetaan tindakan diambil dari pengaturan nota PHP; bila nota diubah, sesuaikan juga di sini.
 * Bedanya dengan nota: semua potongan bernama "Diskon" dilewati (sama dengan sheet lain ekspor ini) dan
 * acuan Penyesuaian Tagihan = total billing tanpa diskon.
 */
final class NotaPAMAExcel {
    // ===================== pengaturan (sama dengan LaporanBillingPAMA.php) =====================
    private static final Object[][] PETA_TINDAKAN={
        {Pattern.compile("^\\s*BHP\\s+Kecil\\b",Pattern.CASE_INSENSITIVE),"ALKES",null},
        {Pattern.compile("\\b(EKG|ECG)\\b",Pattern.CASE_INSENSITIVE),"EKG",null},
        {Pattern.compile("USG",Pattern.CASE_INSENSITIVE),"USG",null},
        {Pattern.compile("SP\\s*O2",Pattern.CASE_INSENSITIVE),"MEDIS","SPO2"},
        {Pattern.compile("Biaya Pendaftaran",Pattern.CASE_INSENSITIVE),"AWAL","Pendaftaran UGD"},
        {Pattern.compile("Penggunaan Ruang UGD",Pattern.CASE_INSENSITIVE),"AWAL","Biaya Penggunaan UGD"},
        {Pattern.compile("^Jasa Perawatan",Pattern.CASE_INSENSITIVE),"PERAWATAN",null},
        {Pattern.compile("Biaya Administrasi",Pattern.CASE_INSENSITIVE),"AKHIR",null}
    };
    private static final List<String> KATEGORI_AKHIR=Arrays.asList("KP026");
    // RSPK 20261215: biaya racik juga Pelayanan Medis; 20261219: salah ketik "Jasas Tim" ikut
    private static final Pattern PAKSA_MEDIS=Pattern.compile("Jasa\\w*\\s+Tim\\b|racik",Pattern.CASE_INSENSITIVE);
    // RSPK 20261219: Jasa Tim dari Biaya Tambahan dicetak pada tanggal operasi (= nota PHP $POLA_JASA_TIM)
    private static final Pattern POLA_JASA_TIM=Pattern.compile("Jasa\\w*\\s+Tim\\b",Pattern.CASE_INSENSITIVE);
    // RSPK 20261219: Biaya Tambahan Sevoflurane (juga "Sevolfurane") masuk Obat, Alkes & BHP Operasi (= nota PHP $TAMBAHAN_OBAT_OK);
    // dipakai juga oleh layar Billing Ranap dan sheet Per Tanggal Ekspor Rincian
    private static final Pattern TAMBAHAN_OBAT_OK=Pattern.compile("sev\\w*rane",Pattern.CASE_INSENSITIVE);
    private static final Pattern EKG=Pattern.compile("\\b(EKG|ECG)\\b",Pattern.CASE_INSENSITIVE);
    private static final String KATEGORI_ALKES="K13";
    private static final Pattern DISKON_BUKAN_OBAT=Pattern.compile("^\\s*Diskon\\s+(Alkes|Tindakan|Operasi|Laboratorium|Radiologi|Kamar)\\b",Pattern.CASE_INSENSITIVE);
    private static final Pattern MATERAI=Pattern.compile("m[ae]t[ae]rai",Pattern.CASE_INSENSITIVE);
    private static final Pattern PERSEN=Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*%");
    private static final Pattern TAMBAHAN_ALKES=Pattern.compile("hand\\s*s?c?o+n|han?sa\\s*pla|plester|sarung\\s+tangan|\\bgloves?\\b",Pattern.CASE_INSENSITIVE);
    private static final List<String> STATUS_TINDAKAN=Arrays.asList(
        "Ralan Dokter","Ralan Dokter Paramedis","Ralan Paramedis","Ranap Dokter","Ranap Dokter Paramedis","Ranap Paramedis");
    private static final Pattern TAMBAHAN_PA=Pattern.compile("pemeriksaan\\s+P\\.?\\s?A\\b",Pattern.CASE_INSENSITIVE);
    /** Biaya Tambahan yang tetap di Lain-lain walau tanggalnya diisi */
    private static final Pattern TAMBAHAN_TETAP=Pattern.compile("\\badmin|\\bmat[ae]?rai|\\bmet[ae]rai|\\bppn\\b|\\bpajak|\\be[xk][cs]*es+|selisih|pembulatan|\\bdiskon",Pattern.CASE_INSENSITIVE);
    private static final Pattern TAMBAHAN_JASA=Pattern.compile("jasa|biaya|racik|oksigen|oxygen|pemeriksaan",Pattern.CASE_INSENSITIVE);
    private static final String TANPA_TGL="9999-12-31";
    private static final String BIAYA_TIM_BEDAH="operasi.biayaoperator1+operasi.biayaoperator2+operasi.biayaoperator3+operasi.biayaasisten_operator1+"+
        "operasi.biayaasisten_operator2+operasi.biayaasisten_operator3+operasi.biayainstrumen+operasi.biayadokter_anak+operasi.biayaperawaat_resusitas+"+
        "operasi.biayabidan+operasi.biayabidan2+operasi.biayabidan3+operasi.biayaperawat_luar+operasi.biaya_omloop+operasi.biaya_omloop2+"+
        "operasi.biaya_omloop3+operasi.biaya_omloop4+operasi.biaya_omloop5+operasi.biaya_dokter_pjanak+operasi.biaya_dokter_umum";
    private static final String BIAYA_TIM_ANESTESI="operasi.biayadokter_anestesi+operasi.biayaasisten_anestesi+operasi.biayaasisten_anestesi2";

    /** satu baris nota: tgl ("judul"/"indent"/"" untuk Lain-lain), keterangan, jumlah (null = kosong), info, nilai */
    private static final class R {
        String tgl,ket,info;
        Double qty;
        double nilai;
        int urut,asal;
        boolean tebal;
        R(String tgl,String ket,Double qty,String info,double nilai,int urut){
            this.tgl=tgl;this.ket=ket;this.qty=qty;this.info=info==null?"":info;this.nilai=nilai;this.urut=urut;
        }
    }

    /** rekap lintas tanggal (Lain-lain): jumlah, total, urutan aturan, nama tindakan asli */
    private static final class Rekap {
        double jml,total;
        int urut;
        final List<String> kunci=new ArrayList<>();
    }

    private final Connection koneksi;
    private final List<String> rawat=new ArrayList<>();
    private final String in;
    private final Map<String,String> cacheDokter=new HashMap<>();
    private final Map<String,Boolean> cacheNamaDokter=new HashMap<>();

    private NotaPAMAExcel(Connection koneksi,String noRawat) throws Exception {
        this.koneksi=koneksi;
        rawat.add(noRawat);
        // rawat gabung ibu & bayi: tagihan bayi ikut seperti di billing
        try (PreparedStatement ps=koneksi.prepareStatement("select no_rawat2 from ranap_gabung where no_rawat=?")) {
            ps.setString(1,noRawat);
            try (ResultSet rs=ps.executeQuery()) {
                while(rs.next()){
                    rawat.add(rs.getString(1));
                }
            }
        }
        StringBuilder s=new StringBuilder();
        for(int i=0;i<rawat.size();i++){
            s.append(i==0?"?":",?");
        }
        in=s.toString();
    }

    /** kategori: judul -> baris */
    private final LinkedHashMap<String,List<R>> kategori=new LinkedHashMap<>();

    // RSPK: info selisih pembulatan diskon obat (ditulis di bawah Grand Total, tidak ikut dijumlah)
    private double persenObat=0,dasarObat=0,diskonPerItem=0,diskonBilling=0;
    private boolean adaDiskonBilling=false;
    // baris obat yang didiskon: {R, diskon 2 desimal, diskon dibulatkan (nota)}
    private final List<Object[]> barisDiskon=new ArrayList<>();
    // total billing tanpa diskon (acuan) dan jumlah semua potongan bernama Diskon (negatif)
    private double totalAcuanBilling=0,diskonSemua=0;

    /**
     * Tulis sheet nota PAMA. totalAcuan = total billing tanpa diskon (sheet Rincian); bila beda, selisihnya ditulis
     * sebagai "Penyesuaian Tagihan" di Lain-lain seperti nota. Kembalian: Grand Total.
     */
    static double tulis(Connection koneksi,org.apache.poi.ss.usermodel.Workbook wb,org.apache.poi.ss.usermodel.Sheet sh,
            String noRawat,TableModel m,String[][] identitas,String judul,double totalAcuan) throws Exception {
        NotaPAMAExcel n=new NotaPAMAExcel(koneksi,noRawat);
        n.susun(m,totalAcuan);
        double grand=n.tulisSheet(wb,sh,identitas,judul);
        n.tulisSheetDiskon(wb,identitas);
        return grand;
    }

    // ===================== susun data (urutan sama dengan nota PHP) =====================

    private void susun(TableModel m,double totalAcuan) throws Exception {
        totalAcuanBilling=totalAcuan;
        List<R> lab=new ArrayList<>(),ekg=new ArrayList<>(),usg=new ArrayList<>(),radiologi=new ArrayList<>(),obat=new ArrayList<>(),
                obatok=new ArrayList<>(),alkes=new ArrayList<>(),medis=new ArrayList<>(),perawatan=new ArrayList<>();

        // ---------- LABORATORIUM ----------
        query("select periksa_lab.tgl_periksa as tgl,jns_perawatan_lab.nm_perawatan as nama,count(periksa_lab.kd_jenis_prw) as jml,"+
            "sum(periksa_lab.biaya)+ifnull((select sum(detail_periksa_lab.biaya_item) from detail_periksa_lab where detail_periksa_lab.no_rawat=periksa_lab.no_rawat "+
            "and detail_periksa_lab.kd_jenis_prw=periksa_lab.kd_jenis_prw and detail_periksa_lab.tgl_periksa=periksa_lab.tgl_periksa),0) as total "+
            "from periksa_lab inner join jns_perawatan_lab on periksa_lab.kd_jenis_prw=jns_perawatan_lab.kd_jenis_prw "+
            "where periksa_lab.no_rawat in ("+in+") group by periksa_lab.no_rawat,periksa_lab.tgl_periksa,periksa_lab.kd_jenis_prw "+
            "order by periksa_lab.tgl_periksa,min(periksa_lab.jam),jns_perawatan_lab.nm_perawatan",
            rs->lab.add(new R(rs.getString("tgl"),rs.getString("nama"),rs.getDouble("jml"),"",rs.getDouble("total"),0)));

        // ---------- RADIOLOGI (EKG & USG dipisah ke kelompok masing-masing) ----------
        query("select periksa_radiologi.tgl_periksa as tgl,jns_perawatan_radiologi.nm_perawatan as nama,count(periksa_radiologi.kd_jenis_prw) as jml,"+
            "sum(periksa_radiologi.biaya) as total from periksa_radiologi inner join jns_perawatan_radiologi on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw "+
            "where periksa_radiologi.no_rawat in ("+in+") group by periksa_radiologi.no_rawat,periksa_radiologi.tgl_periksa,periksa_radiologi.kd_jenis_prw "+
            "order by periksa_radiologi.tgl_periksa,min(periksa_radiologi.jam),jns_perawatan_radiologi.nm_perawatan",
            rs->{
                R r=new R(rs.getString("tgl"),rs.getString("nama"),rs.getDouble("jml"),"",rs.getDouble("total"),0);
                if(EKG.matcher(r.ket).find()){
                    ekg.add(r);
                }else if(r.ket.toUpperCase().contains("USG")){
                    usg.add(r);
                }else{
                    radiologi.add(r);
                }
            });

        // ---------- OBAT & BHP ----------
        final double[] ttlobat={0},ttlretur={0};
        query("select detail_pemberian_obat.tgl_perawatan as tgl,databarang.nama_brng as nama,databarang.kode_kategori as kategori,sum(detail_pemberian_obat.jml) as jml,"+
            "sum(detail_pemberian_obat.total) as total,if(detail_pemberian_obat.kd_bangsal='OK01',1,0) as depook "+
            "from detail_pemberian_obat inner join databarang on detail_pemberian_obat.kode_brng=databarang.kode_brng where detail_pemberian_obat.no_rawat in ("+in+") "+
            "group by detail_pemberian_obat.tgl_perawatan,depook,detail_pemberian_obat.kode_brng order by detail_pemberian_obat.tgl_perawatan,min(detail_pemberian_obat.jam),databarang.nama_brng",
            rs->{
                R r=new R(rs.getString("tgl"),rs.getString("nama"),rs.getDouble("jml"),"",rs.getDouble("total"),2);
                if(rs.getInt("depook")==1){
                    obatok.add(r);
                }else if(KATEGORI_ALKES.equals(rs.getString("kategori"))){
                    alkes.add(r);
                }else{
                    obat.add(r);
                }
                ttlobat[0]+=rs.getDouble("total");
            });
        query("select date(beri_obat_operasi.tanggal) as tgl,obatbhp_ok.nm_obat as nama,sum(beri_obat_operasi.jumlah) as jml,"+
            "sum(beri_obat_operasi.hargasatuan*beri_obat_operasi.jumlah) as total from beri_obat_operasi inner join obatbhp_ok on beri_obat_operasi.kd_obat=obatbhp_ok.kd_obat "+
            "where beri_obat_operasi.no_rawat in ("+in+") group by date(beri_obat_operasi.tanggal),beri_obat_operasi.kd_obat order by tgl,nama",
            rs->obatok.add(new R(rs.getString("tgl"),rs.getString("nama"),rs.getDouble("jml"),"",rs.getDouble("total"),3)));
        query("select resep_pulang.tanggal as tgl,databarang.nama_brng as nama,databarang.kode_kategori as kategori,sum(resep_pulang.jml_barang) as jml,sum(resep_pulang.total) as total "+
            "from resep_pulang inner join databarang on resep_pulang.kode_brng=databarang.kode_brng where resep_pulang.no_rawat in ("+in+") "+
            "group by resep_pulang.tanggal,resep_pulang.kode_brng order by resep_pulang.tanggal,min(resep_pulang.jam),databarang.nama_brng",
            rs->(KATEGORI_ALKES.equals(rs.getString("kategori"))?alkes:obat).add(
                new R(rs.getString("tgl"),rs.getString("nama"),rs.getDouble("jml"),"",rs.getDouble("total"),4)));
        for(String rw:rawat){
            queryParam("select returjual.tgl_retur as tgl,databarang.nama_brng as nama,databarang.kode_kategori as kategori,sum(detreturjual.jml_retur) as jml,"+
                "sum(detreturjual.subtotal) as total,if(returjual.kd_bangsal='OK01',1,0) as depook "+
                "from detreturjual inner join databarang on detreturjual.kode_brng=databarang.kode_brng inner join returjual on returjual.no_retur_jual=detreturjual.no_retur_jual "+
                "where returjual.no_retur_jual like ? group by returjual.tgl_retur,depook,databarang.kode_brng order by returjual.tgl_retur,databarang.nama_brng",
                new String[]{"%"+rw+"%"},
                rs->{
                    R r=new R(rs.getString("tgl"),"Retur "+rs.getString("nama"),-1*rs.getDouble("jml"),"",-1*rs.getDouble("total"),5);
                    if(rs.getInt("depook")==1){
                        obatok.add(r);
                    }else if(KATEGORI_ALKES.equals(rs.getString("kategori"))){
                        alkes.add(r);
                    }else{
                        obat.add(r);
                    }
                    ttlretur[0]-=rs.getDouble("total");
                });
        }
        double obatlangsung=satuAngka("select ifnull(sum(besar_tagihan),0) from tagihan_obat_langsung where no_rawat in ("+in+")");
        if(obatlangsung>0){
            obat.add(new R(TANPA_TGL,"Obat & BHP Langsung",1d,"",obatlangsung,6));
        }
        if("Yes".equals(satuTeks("select tampilkan_ppnobat_ranap from set_nota"))&&((ttlobat[0]+ttlretur[0])>0)){
            obat.add(new R(TANPA_TGL,"PPN Obat",null,"",Math.round((ttlobat[0]+ttlretur[0])*0.11),7));
        }

        // ---------- TINDAKAN (ralan & ranap, dokter/perawat) + OPERASI ----------
        LinkedHashMap<String,Rekap> rekapAwal=new LinkedHashMap<>(),rekapPerawatan=new LinkedHashMap<>(),rekapAkhir=new LinkedHashMap<>();
        Map<String,Integer> posMedis=new HashMap<>();
        List<String> param=new ArrayList<>();
        for(int i=0;i<8;i++){
            param.addAll(rawat);
        }
        queryParam("select * from ("+
            tindakanSql("rawat_jl_dr","jns_perawatan","1",true)+" union all "+
            tindakanSql("rawat_jl_drpr","jns_perawatan","1",true)+" union all "+
            tindakanSql("rawat_jl_pr","jns_perawatan","1",false)+" union all "+
            tindakanSql("rawat_inap_dr","jns_perawatan_inap","2",true)+" union all "+
            tindakanSql("rawat_inap_drpr","jns_perawatan_inap","2",true)+" union all "+
            tindakanSql("rawat_inap_pr","jns_perawatan_inap","2",false)+" union all "+
            "select date(operasi.tgl_operasi),min(time(operasi.tgl_operasi)),3,'Jasa Tim Bedah','',ifnull(dokter.nm_dokter,''),count(*),sum("+BIAYA_TIM_BEDAH+") "+
            "from operasi left join dokter on operasi.operator1=dokter.kd_dokter where operasi.no_rawat in ("+in+") "+
            "group by date(operasi.tgl_operasi),operasi.operator1 having sum("+BIAYA_TIM_BEDAH+")<>0 union all "+
            "select date(operasi.tgl_operasi),addtime(min(time(operasi.tgl_operasi)),'00:00:01'),3,'Jasa Tim Anestesi','',ifnull(dokter.nm_dokter,''),count(*),sum("+BIAYA_TIM_ANESTESI+") "+
            "from operasi left join dokter on operasi.dokter_anestesi=dokter.kd_dokter where operasi.no_rawat in ("+in+") "+
            "group by date(operasi.tgl_operasi),operasi.dokter_anestesi having sum("+BIAYA_TIM_ANESTESI+")<>0"+
            ") as tindakan order by tgl,jam,urut,nama",
            param.toArray(new String[0]),
            rs->{
                String nama=rs.getString("nama"),tgl=rs.getString("tgl");
                double jml=rs.getDouble("jml"),total=rs.getDouble("total");
                Object[] peta=petaTindakan(nama,rs.getString("kategori"));
                String kelompok=(String)peta[0],label=(String)peta[1];
                int urutPeta=(Integer)peta[2];
                switch(kelompok){
                    case "EKG": ekg.add(new R(tgl,label,jml,"",total,1)); break;
                    case "USG": usg.add(new R(tgl,label,jml,"",total,1)); break;
                    case "OBAT": obat.add(new R(tgl,label,jml,"",total,1)); break;
                    case "ALKES": alkes.add(new R(tgl,label,jml,"",total,1)); break;
                    case "AWAL": tambahRekap(rekapAwal,label,jml,total,urutPeta,nama); break;
                    case "PERAWATAN": tambahRekap(rekapPerawatan,label,jml,total,urutPeta,nama); break;
                    case "AKHIR": tambahRekap(rekapAkhir,label,jml,total,urutPeta,nama); break;
                    default:
                        // tindakan sama di tanggal sama digabung; dokter hanya ditulis bila semuanya sama
                        String dokter=dokterTindakan(nama,rs.getString("dokter"));
                        String kunci=tgl+"|"+label;
                        Integer p=posMedis.get(kunci);
                        if(p!=null){
                            R r=medis.get(p);
                            r.qty=r.qty+jml;
                            r.nilai+=total;
                            if(!r.info.equals(dokter)){
                                r.info="";
                            }
                        }else{
                            posMedis.put(kunci,medis.size());
                            medis.add(new R(tgl,label,jml,dokter,total,0));
                        }
                }
            });
        // jumlah tindakan hanya ditulis bila lebih dari 1; injeksi selalu ditulis banyak pemberiannya
        for(R r:medis){
            if(!((r.qty>1)||r.ket.toLowerCase().contains("injek"))){
                r.qty=null;
            }
        }
        urutkanTanggal(ekg);
        urutkanTanggal(usg);
        urutkanTanggal(obat);
        urutkanTanggal(obatok);
        urutkanTanggal(alkes);
        urutkanRekap(rekapAwal);
        urutkanRekap(rekapPerawatan);
        urutkanRekap(rekapAkhir);

        // ---------- LAIN-LAIN dari isi billing (layar) ----------
        Map<String,double[]> billingTindakan=new HashMap<>();
        for(int r=0;r<m.getRowCount();r++){
            if(STATUS_TINDAKAN.contains(String.valueOf(m.getValueAt(r,8)))){
                String k=kunciNama(buangNamaDokter(teks(m.getValueAt(r,2))));
                double[] v=billingTindakan.get(k);
                if(v==null){
                    v=new double[2];
                    billingTindakan.put(k,v);
                }
                v[0]+=angka(m.getValueAt(r,5));
                v[1]+=angka(m.getValueAt(r,7));
            }
        }
        rekapDariBilling(rekapAwal,billingTindakan);
        rekapDariBilling(rekapPerawatan,billingTindakan);
        rekapDariBilling(rekapAkhir,billingTindakan);

        Map<String,String> namaKamar=new HashMap<>();
        final String[] tglMasuk={""},tglKeluar={""};
        final int[] jmlKamar={0};
        query("select kamar_inap.kd_kamar,bangsal.nm_bangsal,kamar_inap.tgl_masuk,if(kamar_inap.tgl_keluar='0000-00-00',current_date(),kamar_inap.tgl_keluar) as tgl_keluar "+
            "from kamar_inap inner join kamar on kamar_inap.kd_kamar=kamar.kd_kamar inner join bangsal on kamar.kd_bangsal=bangsal.kd_bangsal "+
            "where kamar_inap.no_rawat=? order by kamar_inap.tgl_masuk,kamar_inap.jam_masuk",
            rs->{
                jmlKamar[0]++;
                if(tglMasuk[0].equals("")||(rs.getString("tgl_masuk").compareTo(tglMasuk[0])<0)) tglMasuk[0]=rs.getString("tgl_masuk");
                if(rs.getString("tgl_keluar").compareTo(tglKeluar[0])>0) tglKeluar[0]=rs.getString("tgl_keluar");
                namaKamar.put(kunciNama(rs.getString("kd_kamar")+", "+rs.getString("nm_bangsal")),rs.getString("nm_bangsal"));
            },true);

        List<R> registrasi=new ArrayList<>(),tambahan=new ArrayList<>(),penutup=new ArrayList<>();
        for(int r=0;r<m.getRowCount();r++){
            String st=String.valueOf(m.getValueAt(r,8));
            Object tot=m.getValueAt(r,7);
            if(!Arrays.asList("Registrasi","Kamar","Harian","Tambahan","Potongan","Service").contains(st)||!(tot instanceof Number)||(((Number)tot).doubleValue()==0)){
                continue;
            }
            double total=((Number)tot).doubleValue();
            String nama=teks(m.getValueAt(r,2)).replace("`","'").trim();
            switch(st){
                case "Registrasi":
                    registrasi.add(new R("","Pendaftaran",null,"",total,0));
                    break;
                case "Kamar":
                case "Harian":
                    String dasar=nama.replace(" (Ibu)","").replace(" (Bayi)","").trim();
                    if(st.equals("Kamar")&&namaKamar.containsKey(kunciNama(dasar))){
                        String label="Kamar Perawatan & Pelayanan Gizi"+((jmlKamar[0]>1)?" ("+namaKamar.get(kunciNama(dasar))+")":"");
                        if(!nama.equals(dasar)) label+=" "+nama.substring(Math.min(dasar.length(),nama.length())).trim();
                        perawatan.add(new R("indent",label,angka(m.getValueAt(r,5)),"hari @ "+rp(angka(m.getValueAt(r,4))),total,0));
                    }else if(st.equals("Harian")){
                        perawatan.add(new R("indent",nama,angka(m.getValueAt(r,5)),"hari @ "+rp(angka(m.getValueAt(r,4))),total,0));
                    }else{
                        perawatan.add(new R("indent",nama,null,"",total,0));
                    }
                    break;
                case "Service":
                    penutup.add(new R("",teks(m.getValueAt(r,1)).trim(),null,"",total,0));
                    break;
                case "Potongan":
                    // ekspor tanpa diskon: semua potongan bernama Diskon (otomatis Jenis Bayar maupun ketikan kasir) dilewati
                    if(nama.toLowerCase().contains("diskon")){
                        diskonSemua+=total;
                    }
                    if(!nama.toLowerCase().contains("diskon")){
                        penutup.add(new R("",nama,null,"",total,0));
                    }else if(!DISKON_BUKAN_OBAT.matcher(nama).find()){
                        diskonBilling+=total;
                        adaDiskonBilling=true;
                        if(persenObat<=0){
                            Matcher mp=PERSEN.matcher(nama);
                            if(mp.find()) persenObat=Double.parseDouble(mp.group(1).replace(",","."));
                        }
                    }
                    break;
                default:
                    if(isTambahanObatOK(nama)){
                        obatok.add(new R(tglTambahan(nama),nama,1.0,"",total,8)); // RSPK 20261219: jumlah 1 seperti nota
                    }else if(!grupTambahan(nama).equals("")){ // RSPK 20261228: tanggal diisi -> masuk grup tanggalnya, seperti nota
                        String grup=grupTambahan(nama);
                        (grup.equals("MEDIS")?medis:(grup.equals("ALKES")?alkes:obat)).add(new R(tglTambahan(nama),nama,null,"",total,grup.equals("MEDIS")?0:1));
                    }else if(TAMBAHAN_PA.matcher(nama).find()){ // RSPK 20261228: Pemeriksaan PA = tindakan medis, seperti nota
                        medis.add(new R(tglTambahan(nama),nama,null,"",total,0));
                    }else if(PAKSA_MEDIS.matcher(nama).find()){
                        medis.add(new R(POLA_JASA_TIM.matcher(nama).find()?tglTambahan(nama):TANPA_TGL,nama,null,"",total,0));
                    }else if(TAMBAHAN_ALKES.matcher(nama).find()){
                        alkes.add(new R(TANPA_TGL,nama,null,"",total,8));
                    }else{
                        tambahan.add(new R("",nama,null,"",total,0));
                    }
            }
        }
        for(Map.Entry<String,Rekap> e:rekapPerawatan.entrySet()){
            Rekap v=e.getValue();
            perawatan.add(new R("indent",e.getKey(),v.jml,"hari @ "+rp(v.jml!=0?v.total/v.jml:0),v.total,0));
        }
        // operasi: Biaya Sewa Kamar Operasi di bawah Biaya Perawatan
        query("select date(operasi.tgl_operasi) as tgl,sum(operasi.biayaalat+operasi.biayasewaok+operasi.akomodasi+operasi.bagian_rs+operasi.biayasarpras) as total from operasi "+
            "where operasi.no_rawat in ("+in+") group by date(operasi.tgl_operasi) order by tgl",
            rs->{
                if(rs.getDouble("total")!=0) perawatan.add(new R("indent","Biaya Sewa Kamar Operasi Tgl "+tglNota(rs.getString("tgl")),null,"",rs.getDouble("total"),0));
            });

        List<R> lain=new ArrayList<>(registrasi);
        for(Map.Entry<String,Rekap> e:rekapAwal.entrySet()){
            lain.add(new R("",e.getKey(),null,"",e.getValue().total,0));
        }
        lain.addAll(tambahan);
        if(!perawatan.isEmpty()){
            lain.add(new R("judul","Biaya Perawatan"+(!tglMasuk[0].equals("")?" tgl "+tglNota(tglMasuk[0])+" - "+tglNota(tglKeluar[0]):"")+" :",null,"",0,0));
            lain.addAll(perawatan);
        }
        for(Map.Entry<String,Rekap> e:rekapAkhir.entrySet()){
            lain.add(new R("",e.getKey(),null,"",e.getValue().total,0));
        }
        // RSPK: materai bukan obat -> keluar dari Obat/Alkes/BHP Operasi, di bawah Administrasi (sebelum diskon obat dihitung,
        // jadi tidak ikut didiskon), sama dengan nota PAMA
        LinkedHashMap<String,R> materai=new LinkedHashMap<>();
        keluarkanMaterai(obat,materai);
        keluarkanMaterai(obatok,materai);
        keluarkanMaterai(alkes,materai);
        for(R r:materai.values()){
            if(Math.round(r.nilai)!=0) lain.add(r);
        }
        lain.addAll(penutup);

        // pelayanan medis: per tanggal, visite paling atas
        for(int i=0;i<medis.size();i++){
            medis.get(i).asal=i;
        }
        medis.sort((a,b)->{
            if(!a.tgl.equals(b.tgl)) return a.tgl.compareTo(b.tgl);
            int va=a.ket.toLowerCase().contains("visit")?0:1,vb=b.ket.toLowerCase().contains("visit")?0:1;
            if(va!=vb) return va-vb;
            return a.asal-b.asal;
        });
        urutkanTanggal(obat); // Biaya Tambahan bertanggal ditambahkan setelah pengurutan pertama
        // BHP Operasi: barang depo OK01 (retur ikut dikurangkan) + paket obat/BHP operasi = satu baris tebal per tanggal
        LinkedHashMap<String,Double> bhpok=new LinkedHashMap<>();
        for(R r:obatok){
            bhpok.merge(r.tgl,r.nilai,Double::sum);
        }
        for(Map.Entry<String,Double> e:bhpok.entrySet()){
            if(e.getValue()!=0){
                R r=new R(e.getKey(),"BHP Operasi",null,"",e.getValue(),9);
                r.tebal=true;
                alkes.add(r);
            }
        }
        urutkanTanggal(alkes);
        for(R r:medis){
            if(r.ket.startsWith("Jasa Tim ")) r.qty=null;
        }

        if(!lab.isEmpty()) kategori.put("LABORATORIUM",lab);
        if(!ekg.isEmpty()) kategori.put("EKG",ekg);
        if(!radiologi.isEmpty()) kategori.put("RADIOLOGI",radiologi);
        if(!usg.isEmpty()) kategori.put("USG",usg);
        hitungDiskonObat(obat);
        if(!obat.isEmpty()) kategori.put("OBAT-OBATAN",obat);
        if(!alkes.isEmpty()) kategori.put("ALKES & BHP",alkes);
        if(!medis.isEmpty()) kategori.put("PELAYANAN MEDIS",medis);
        double grand=0;
        for(List<R> k:kategori.values()) for(R r:k) grand+=r.nilai;
        for(R r:lain) grand+=r.nilai;
        // samakan dengan total billing tanpa diskon (tambahan per item, kamar bayi, tarif berubah setelah disimpan)
        long selisih=Math.round(totalAcuan-grand);
        if(Math.abs(selisih)>=1){
            lain.add(new R("","Penyesuaian Tagihan",null,"",selisih,0));
        }
        if(!lain.isEmpty()) kategori.put("LAIN-LAIN",lain);
    }

    /**
     * RSPK: hitung diskon obat seperti nota PAMA Setelah Diskon (LaporanBillingPAMAdiskon.php): persen dari Diskon Jenis
     * Bayar (set_diskon_penjab, Ranap, Obat), bila tidak ada dari nama potongan diskon di billing. Yang didiskon hanya baris
     * obat (bukan tindakan/PPN) dan bukan barang Harga Tetap ikut_diskon='Tidak'. Diskon per item dibulatkan per baris
     * (cara nota), dibandingkan dengan diskon dari total obat yang dibulatkan sekali.
     */
    /**
     * RSPK: sheet "Diskon Obat": diskon tiap baris obat 2 desimal (dasar diskon billing) dibanding diskon per item yang
     * dibulatkan di Nota PAMA Setelah Diskon, beserta selisih per obat dan total (billing membulatkan jumlahnya sekali).
     */
    private void tulisSheetDiskon(org.apache.poi.ss.usermodel.Workbook wb,String[][] identitas){
        if((persenObat<=0)||barisDiskon.isEmpty()) return;
        org.apache.poi.ss.usermodel.Sheet sh=wb.createSheet("Diskon Obat");
        org.apache.poi.ss.usermodel.Font f=wb.createFont();
        f.setBold(true);
        org.apache.poi.ss.usermodel.CellStyle tebal=wb.createCellStyle();
        tebal.setFont(f);
        org.apache.poi.ss.usermodel.CellStyle angka=wb.createCellStyle();
        angka.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
        org.apache.poi.ss.usermodel.CellStyle angkaTebal=wb.createCellStyle();
        angkaTebal.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
        angkaTebal.setFont(f);
        String ps=new java.text.DecimalFormat("0.##").format(persenObat);
        int b=0;
        sel(sh.createRow(b++),0,"SELISIH DISKON OBAT "+ps+"% PER OBAT (2 DESIMAL)",tebal);
        for(String[] id:identitas){
            org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
            row.createCell(0).setCellValue(id[0]);
            row.createCell(1).setCellValue(": "+(id[1]==null?"":id[1]));
        }
        b++;
        String[] kolom={"Tanggal","Obat","Harga","Diskon "+ps+"% (2 desimal)","Diskon Nota (dibulatkan)","Selisih (Nota - 2 desimal)","Harga Setelah Diskon Nota"};
        org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
        for(int k=0;k<kolom.length;k++){
            sel(row,k,kolom[k],tebal);
        }
        sh.createFreezePane(0,b);
        int[] lebar={12,50,16,20,20,22,22};
        for(int k=0;k<lebar.length;k++){
            sh.setColumnWidth(k,lebar[k]*256);
        }
        barisDiskon.sort((x,y)->((R)x[0]).tgl.compareTo(((R)y[0]).tgl)); // stabil: urutan dalam tanggal tetap
        double[] jml=new double[5];
        String sebelum=null;
        for(Object[] d:barisDiskon){
            R r=(R)d[0];
            double dua=(Double)d[1],bulat=(Double)d[2];
            double[] isi={r.nilai,dua,bulat,bulat-dua,r.nilai-bulat};
            row=sh.createRow(b++);
            sel(row,0,r.tgl.equals(sebelum)?"":tglNota(r.tgl),null);
            sebelum=r.tgl;
            sel(row,1,r.ket,null);
            for(int k=0;k<isi.length;k++){
                org.apache.poi.ss.usermodel.Cell c=row.createCell(k+2);
                c.setCellValue(isi[k]);
                c.setCellStyle(angka);
                jml[k]+=isi[k];
            }
        }
        row=sh.createRow(b++);
        sel(row,1,"TOTAL",tebal);
        for(int k=0;k<jml.length;k++){
            org.apache.poi.ss.usermodel.Cell c=row.createCell(k+2);
            c.setCellValue(Math.round(jml[k]*100)/100.0);
            c.setCellStyle(angkaTebal);
        }
        b++;
        double diskonBulat=new java.math.BigDecimal(jml[1]).setScale(2,java.math.RoundingMode.HALF_UP).setScale(0,java.math.RoundingMode.HALF_UP).doubleValue();
        List<Object[]> info=new ArrayList<>();
        info.add(new Object[]{"Jumlah diskon 2 desimal",Math.round(jml[1]*100)/100.0});
        info.add(new Object[]{"Diskon billing (jumlah 2 desimal dibulatkan sekali)",diskonBulat});
        if(adaDiskonBilling){
            info.add(new Object[]{"Diskon obat tercatat di billing",-diskonBilling});
        }
        info.add(new Object[]{"Diskon Nota PAMA Setelah Diskon (jumlah per item)",jml[2]});
        info.add(new Object[]{"Selisih Nota - billing",jml[2]-(adaDiskonBilling?-diskonBilling:diskonBulat)});
        for(Object[] o:info){
            row=sh.createRow(b++);
            sel(row,1,(String)o[0],tebal);
            org.apache.poi.ss.usermodel.Cell c=row.createCell(4);
            c.setCellValue((Double)o[1]);
            c.setCellStyle(angkaTebal);
        }
    }

    /** RSPK: huruf besar di awal tiap kata, sisanya kecil (mis. "MATERAI 10000" -> "Materai 10000"). */
    private static String hurufAwalBesar(String s){
        StringBuilder b=new StringBuilder(s.toLowerCase());
        for(int i=0;i<b.length();i++){
            if(i==0||Character.isWhitespace(b.charAt(i-1))) b.setCharAt(i,Character.toUpperCase(b.charAt(i)));
        }
        return b.toString();
    }

    /** RSPK: pindahkan baris materai/meterai (termasuk retur) dari daftar, dijumlah per nama barang */
    private static void keluarkanMaterai(List<R> daftar,LinkedHashMap<String,R> materai){
        for(java.util.Iterator<R> it=daftar.iterator();it.hasNext();){
            R b=it.next();
            if(b.ket==null||!MATERAI.matcher(b.ket).find()) continue;
            String nama=hurufAwalBesar(b.ket.replaceFirst("(?i)^\\s*Retur\\s+","").trim()); // RSPK: MATERAI -> Materai
            materai.computeIfAbsent(nama.toUpperCase(),k->new R("",nama,null,"",0,0)).nilai+=b.nilai;
            it.remove();
        }
    }

    private void hitungDiskonObat(List<R> obat){
        try {
            String kdpj=satuTeksParam("select kd_pj from reg_periksa where no_rawat=?",rawat.get(0));
            if(!satuTeks("show tables like 'set_diskon_penjab'").equals("")){
                boolean adaJenis=!satuTeks("show columns from set_diskon_penjab like 'jenis_rawat'").equals("");
                String filter=adaJenis?" and jenis_rawat='Ranap'":"";
                if(!satuTeksParam("select count(*) from set_diskon_penjab where kd_pj=?"+filter,kdpj).equals("0")){
                    String p=satuTeksParam("select ifnull(max(persen),0) from set_diskon_penjab where kd_pj=?"+filter+" and kategori='Obat'",kdpj);
                    persenObat=Double.parseDouble(p.equals("")?"0":p);
                }
            }
        } catch (Exception e) {
            System.out.println("Notif diskon obat : "+e);
        }
        if(persenObat<=0) return;
        List<String> tidakDiskon=new ArrayList<>();
        try {
            if(!satuTeks("show tables like 'set_harga_barang_tetap'").equals("")){
                try (PreparedStatement ps=koneksi.prepareStatement("select databarang.nama_brng from set_harga_barang_tetap inner join databarang on "+
                        "databarang.kode_brng=set_harga_barang_tetap.kode_brng where set_harga_barang_tetap.ikut_diskon='Tidak'");ResultSet rs=ps.executeQuery()) {
                    while(rs.next()){
                        tidakDiskon.add(rs.getString(1));
                        tidakDiskon.add("Retur "+rs.getString(1));
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Notif barang tetap : "+e);
        }
        for(R r:obat){
            if((r.urut==1)||(r.urut==7)||tidakDiskon.contains(r.ket)) continue;
            dasarObat+=r.nilai;
            // sama dengan PHP round(round(x,2)): 2 desimal lalu rupiah bulat, 0,5 menjauhi nol
            java.math.BigDecimal dua=new java.math.BigDecimal(r.nilai*persenObat/100).setScale(2,java.math.RoundingMode.HALF_UP);
            double bulat=dua.setScale(0,java.math.RoundingMode.HALF_UP).doubleValue();
            diskonPerItem+=bulat;
            barisDiskon.add(new Object[]{r,dua.doubleValue(),bulat});
        }
    }

    private String satuTeksParam(String sql,String param) throws Exception {
        try (PreparedStatement ps=koneksi.prepareStatement(sql)) {
            ps.setString(1,param);
            try (ResultSet rs=ps.executeQuery()) {
                return rs.next()?rs.getString(1):"";
            }
        }
    }

    private String tindakanSql(String tabel,String master,String urut,boolean denganDokter){
        return "select "+tabel+".tgl_perawatan as tgl,min("+tabel+".jam_rawat) as jam,"+urut+" as urut,"+master+".nm_perawatan as nama,"+master+".kd_kategori as kategori,"+
            (denganDokter?"dokter.nm_dokter":"''")+" as dokter,count(*) as jml,sum("+tabel+".biaya_rawat) as total "+
            "from "+tabel+" inner join "+master+" on "+tabel+".kd_jenis_prw="+master+".kd_jenis_prw "+
            (denganDokter?"inner join dokter on "+tabel+".kd_dokter=dokter.kd_dokter ":"")+
            "where "+tabel+".no_rawat in ("+in+") group by "+tabel+".tgl_perawatan,"+tabel+".kd_jenis_prw"+(denganDokter?","+tabel+".kd_dokter":"");
    }

    private static Object[] petaTindakan(String nama,String kdKategori){
        if(PAKSA_MEDIS.matcher(nama).find()){
            return new Object[]{"MEDIS",nama,999};
        }
        for(int i=0;i<PETA_TINDAKAN.length;i++){
            if(((Pattern)PETA_TINDAKAN[i][0]).matcher(nama).find()){
                return new Object[]{PETA_TINDAKAN[i][1],PETA_TINDAKAN[i][2]==null?nama:PETA_TINDAKAN[i][2],i};
            }
        }
        if(KATEGORI_AKHIR.contains(kdKategori)){
            return new Object[]{"AKHIR",nama,100};
        }
        return new Object[]{"MEDIS",nama,999};
    }

    /** Jasa Tim = dokter tercatat; visite/konsul yang menyebut dokter = dokter yang disebut; lainnya tanpa dokter */
    private String dokterTindakan(String nama,String dokter) throws Exception {
        if(nama.matches("(?i)^Jasa Tim .*")){
            return dokter;
        }
        if(!Pattern.compile("(visit|konsul)",Pattern.CASE_INSENSITIVE).matcher(nama).find()){
            return "";
        }
        Matcher mt=Pattern.compile("\\b(dr\\.?\\s*.+)$",Pattern.CASE_INSENSITIVE).matcher(nama);
        if(!mt.find()){
            return dokter;
        }
        String sebut=mt.group(1).trim();
        if(!cacheDokter.containsKey(sebut)){
            String inti=sebut.split(",")[0].replaceAll("(?i)^dr\\.?\\s*","").trim();
            String hasil="";
            if(!inti.equals("")){
                try (PreparedStatement ps=koneksi.prepareStatement("select nm_dokter from dokter where nm_dokter like ? order by status desc limit 1")) {
                    ps.setString(1,"%"+inti+"%");
                    try (ResultSet rs=ps.executeQuery()) {
                        if(rs.next()) hasil=rs.getString(1);
                    }
                }
            }
            cacheDokter.put(sebut,hasil.equals("")?sebut:hasil);
        }
        return cacheDokter.get(sebut);
    }

    /** "Nama Tindakan (nama dokter)" di billing -> nama tindakan asli */
    private String buangNamaDokter(String nama) throws Exception {
        Matcher mt=Pattern.compile("^(.*) \\(([^()]*)\\)?$").matcher(nama);
        if(!mt.find()||(mt.group(2)==null)||mt.group(2).trim().equals("")){
            return nama;
        }
        String d=mt.group(2);
        if(!cacheNamaDokter.containsKey(d)){
            try (PreparedStatement ps=koneksi.prepareStatement("select count(kd_dokter) from dokter where nm_dokter like ?")) {
                ps.setString(1,d+"%");
                try (ResultSet rs=ps.executeQuery()) {
                    cacheNamaDokter.put(d,rs.next()&&rs.getInt(1)>0);
                }
            }
        }
        return cacheNamaDokter.get(d)?mt.group(1):nama;
    }

    private static String kunciNama(String nama){
        return nama.replace("`","'").trim().toLowerCase();
    }

    private static void tambahRekap(Map<String,Rekap> rekap,String nama,double jml,double total,int urut,String namaAsli){
        Rekap v=rekap.get(nama);
        if(v==null){
            v=new Rekap();
            v.urut=urut;
            rekap.put(nama,v);
        }
        v.jml+=jml;
        v.total+=total;
        String k=kunciNama(namaAsli);
        if(!v.kunci.contains(k)) v.kunci.add(k);
    }

    /** jumlah & total rekap diganti nilai di billing; item yang tidak ada di billing dibuang */
    private static void rekapDariBilling(Map<String,Rekap> rekap,Map<String,double[]> billing){
        rekap.entrySet().removeIf(e->{
            double jml=0,total=0;
            boolean ada=false;
            for(String k:e.getValue().kunci){
                double[] v=billing.get(k);
                if(v!=null){
                    jml+=v[0];
                    total+=v[1];
                    ada=true;
                }
            }
            if(ada&&(total!=0)){
                e.getValue().jml=jml;
                e.getValue().total=total;
                return false;
            }
            return true;
        });
    }

    private static void urutkanRekap(LinkedHashMap<String,Rekap> rekap){
        List<Map.Entry<String,Rekap>> isi=new ArrayList<>(rekap.entrySet());
        isi.sort((a,b)->a.getValue().urut-b.getValue().urut);
        rekap.clear();
        for(Map.Entry<String,Rekap> e:isi) rekap.put(e.getKey(),e.getValue());
    }

    /** urut stabil: tanggal, urutan sumber, urutan asli */
    private static void urutkanTanggal(List<R> baris){
        for(int i=0;i<baris.size();i++) baris.get(i).asal=i;
        baris.sort((a,b)->{
            if(!a.tgl.equals(b.tgl)) return a.tgl.compareTo(b.tgl);
            if(a.urut!=b.urut) return a.urut-b.urut;
            return a.asal-b.asal;
        });
    }

    // ===================== tulis sheet =====================

    private double tulisSheet(org.apache.poi.ss.usermodel.Workbook wb,org.apache.poi.ss.usermodel.Sheet sh,String[][] identitas,String judul){
        org.apache.poi.ss.usermodel.Font f=wb.createFont();
        f.setBold(true);
        org.apache.poi.ss.usermodel.CellStyle tebal=wb.createCellStyle();
        tebal.setFont(f);
        org.apache.poi.ss.usermodel.CellStyle angka=wb.createCellStyle();
        angka.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
        org.apache.poi.ss.usermodel.CellStyle qty=wb.createCellStyle();
        qty.setDataFormat(wb.createDataFormat().getFormat("#,##0.##"));
        qty.setAlignment(org.apache.poi.ss.usermodel.HorizontalAlignment.RIGHT);
        org.apache.poi.ss.usermodel.CellStyle angkaTebal=wb.createCellStyle();
        angkaTebal.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
        angkaTebal.setFont(f);
        org.apache.poi.ss.usermodel.CellStyle garis=wb.createCellStyle();
        garis.setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        garis.setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN);
        garis.setFont(f);

        int b=0;
        org.apache.poi.ss.usermodel.Row row=sh.createRow(b++);
        sel(row,0,judul,tebal);
        for(String[] id:identitas){
            row=sh.createRow(b++);
            row.createCell(0).setCellValue(id[0]);
            row.createCell(1).setCellValue(": "+(id[1]==null?"":id[1]));
        }
        b++;
        row=sh.createRow(b++);
        String[] kolom={"Tanggal","Keterangan","Jumlah","","Harga"};
        for(int k=0;k<kolom.length;k++){
            sel(row,k,kolom[k],garis);
        }
        sh.createFreezePane(0,b);
        sh.setColumnWidth(0,14*256);
        sh.setColumnWidth(1,55*256);
        sh.setColumnWidth(2,9*256);
        sh.setColumnWidth(3,30*256);
        sh.setColumnWidth(4,16*256);

        double grand=0;
        for(Map.Entry<String,List<R>> k:kategori.entrySet()){
            b++;
            sel(sh.createRow(b++),0,k.getKey(),tebal);
            double subtotal=0;
            String sebelum=null;
            for(R r:k.getValue()){
                subtotal+=r.nilai;
                row=sh.createRow(b++);
                if(r.tgl.equals("judul")){
                    sel(row,0,r.ket,null);
                    continue;
                }
                if(r.tgl.equals("indent")){
                    sel(row,1,r.ket,null);
                }else if(k.getKey().equals("LAIN-LAIN")){
                    sel(row,0,r.ket,null);
                }else{
                    sel(row,0,r.tgl.equals(sebelum)?"":tglNota(r.tgl),null);
                    sebelum=r.tgl;
                    sel(row,1,r.ket,r.tebal?tebal:null);
                }
                if(r.qty!=null){
                    org.apache.poi.ss.usermodel.Cell c=row.createCell(2);
                    c.setCellValue(r.qty);
                    c.setCellStyle(qty);
                }
                if(!r.info.equals("")){
                    sel(row,3,r.info,null);
                }
                org.apache.poi.ss.usermodel.Cell c=row.createCell(4);
                c.setCellValue(r.nilai);
                c.setCellStyle(angka);
            }
            row=sh.createRow(b++);
            sel(row,3,"Sub Total",tebal);
            org.apache.poi.ss.usermodel.Cell c=row.createCell(4);
            c.setCellValue(subtotal);
            c.setCellStyle(angkaTebal);
            grand+=subtotal;
        }
        b++;
        row=sh.createRow(b++);
        sel(row,3,"Grand Total",tebal);
        org.apache.poi.ss.usermodel.Cell c=row.createCell(4);
        c.setCellValue(grand);
        c.setCellStyle(angkaTebal);
        if(persenObat>0){
            // RSPK: rincian diskon obat & selisih pembulatan (informasi, tidak masuk Grand Total)
            String ps=new java.text.DecimalFormat("0.##").format(persenObat);
            double diskonTotal=new java.math.BigDecimal(dasarObat*persenObat/100).setScale(2,java.math.RoundingMode.HALF_UP)
                    .setScale(0,java.math.RoundingMode.HALF_UP).doubleValue();
            b++;
            sel(sh.createRow(b++),0,"DISKON OBAT "+ps+"% (informasi, tidak termasuk Grand Total di atas)",tebal);
            List<Object[]> info=new ArrayList<>();
            info.add(new Object[]{"Obat-obatan yang didiskon (sebelum diskon)",dasarObat,false});
            info.add(new Object[]{"Diskon "+ps+"% dari total obat (dibulatkan sekali)",diskonTotal,false});
            info.add(new Object[]{"Diskon "+ps+"% per item obat (nota PAMA setelah diskon)",diskonPerItem,false});
            if(adaDiskonBilling){
                info.add(new Object[]{"Diskon obat tercatat di billing",-diskonBilling,false});
            }
            info.add(new Object[]{"Obat setelah diskon (dari total)",dasarObat-diskonTotal,false});
            info.add(new Object[]{"Obat setelah diskon (nota per item)",dasarObat-diskonPerItem,false});
            info.add(new Object[]{"Selisih pembulatan (per item - total)",diskonPerItem-diskonTotal,true});
            if(adaDiskonBilling){
                // Nota PAMA Setelah Diskon = billing, tetapi diskon obat billing diganti jumlah diskon per item
                double ttlBilling=totalAcuanBilling+diskonSemua;
                double ttlNota=ttlBilling-diskonBilling-diskonPerItem;
                info.add(new Object[]{"Total tagihan billing (setelah diskon)",ttlBilling,false});
                info.add(new Object[]{"Total Nota PAMA Setelah Diskon",ttlNota,false});
                info.add(new Object[]{"Selisih billing - Nota PAMA Setelah Diskon",ttlBilling-ttlNota,true});
            }
            for(Object[] o:info){
                row=sh.createRow(b++);
                sel(row,1,(String)o[0],((Boolean)o[2])?tebal:null);
                org.apache.poi.ss.usermodel.Cell ci=row.createCell(4);
                ci.setCellValue((Double)o[1]);
                ci.setCellStyle(((Boolean)o[2])?angkaTebal:angka);
            }
        }
        return grand;
    }

    // ===================== bantuan =====================

    /** RSPK 20261219: nama Biaya Tambahan yang ditampilkan di kelompok Obat, Alkes & BHP Operasi (Sevoflurane). */
    static boolean isTambahanObatOK(String nama){
        return nama!=null&&TAMBAHAN_OBAT_OK.matcher(nama).find();
    }

    /** RSPK 20261219: nama Biaya Tambahan Jasa Tim Bedah/Anestesi (dicetak pada tanggal operasi). */
    static boolean isTambahanJasaTim(String nama){
        return nama!=null&&POLA_JASA_TIM.matcher(nama).find();
    }

    /**
     * RSPK 20261219: Biaya Tambahan tidak punya tanggal; item operasi (Jasa Tim, Sevoflurane) diberi tanggal operasi =
     * tanggal paling awal dari jadwal operasi, paket obat/BHP operasi, obat depo OK01, atau tindakan ranap bernama
     * "operasi" (sama dengan tanggalOperasi() di nota PHP). Kembalian yyyy-MM-dd, "" bila tidak ada.
     */
    static String tanggalOperasi(Connection koneksi,String... noRawat){
        StringBuilder q=new StringBuilder();
        for(int i=0;i<noRawat.length;i++) q.append(i==0?"?":",?");
        String in="("+q+")";
        String[] sub={
            "select date(tgl_operasi) as tgl from operasi where no_rawat in "+in,
            "select date(tanggal) from beri_obat_operasi where no_rawat in "+in,
            "select tgl_perawatan from detail_pemberian_obat where kd_bangsal='OK01' and no_rawat in "+in,
            "select r.tgl_perawatan from rawat_inap_dr r inner join jns_perawatan_inap j on r.kd_jenis_prw=j.kd_jenis_prw where r.no_rawat in "+in+" and j.nm_perawatan like '%operasi%'",
            "select r.tgl_perawatan from rawat_inap_drpr r inner join jns_perawatan_inap j on r.kd_jenis_prw=j.kd_jenis_prw where r.no_rawat in "+in+" and j.nm_perawatan like '%operasi%'",
            "select r.tgl_perawatan from rawat_inap_pr r inner join jns_perawatan_inap j on r.kd_jenis_prw=j.kd_jenis_prw where r.no_rawat in "+in+" and j.nm_perawatan like '%operasi%'"
        };
        try (PreparedStatement ps=koneksi.prepareStatement("select ifnull(date_format(min(tgl),'%Y-%m-%d'),'') from ("+String.join(" union all ",sub)+") x")) {
            int p=1;
            for(int s=0;s<sub.length;s++) for(String nr:noRawat) ps.setString(p++,nr);
            try (ResultSet rs=ps.executeQuery()) {
                return rs.next()&&rs.getString(1)!=null?rs.getString(1):"";
            }
        } catch (Exception e) {
            System.out.println("Notif Tanggal Operasi : "+e);
            return "";
        }
    }

    private String tglOperasiCache=null;

    /** tanggal operasi rawat ini (ibu & bayi gabung), TANPA_TGL bila tidak ada */
    private String tglOperasi(){
        if(tglOperasiCache==null){
            String t=tanggalOperasi(koneksi,rawat.toArray(new String[0]));
            tglOperasiCache=t.equals("")?TANPA_TGL:t;
        }
        return tglOperasiCache;
    }

    private Map<String,String> tglTambahanCache=null;

    /** RSPK 20261219: tanggal Biaya Tambahan yang diisi petugas (tambahan_biaya_tgl), bila kosong tanggal operasi */
    private String tglTambahan(String nama){
        if(tglTambahanCache==null){
            tglTambahanCache=TanggalTambahanBiaya.baca(koneksi,rawat.toArray(new String[0]));
        }
        String t=tglTambahanCache.get(TanggalTambahanBiaya.kunci(nama));
        return t!=null?t:tglOperasi();
    }

    private final Map<String,String> grupTambahanCache=new HashMap<>();

    /**
     * RSPK 20261228: grup Biaya Tambahan yang tanggalnya diisi petugas: "OBAT", "ALKES", atau "MEDIS" (Pelayanan Medis).
     * "" = tanggal tidak diisi atau biaya administrasi/PPN/ekses/materai. Aturan sama dengan grupTambahan di nota PHP.
     */
    private String grupTambahan(String nama) throws Exception {
        String grup=grupTambahanCache.get(nama);
        if(grup==null){
            tglTambahan(nama); // mengisi tglTambahanCache
            if(!tglTambahanCache.containsKey(TanggalTambahanBiaya.kunci(nama))||TAMBAHAN_TETAP.matcher(nama).find()){
                grup="";
            }else if(TAMBAHAN_JASA.matcher(nama).find()){
                grup="MEDIS";
            }else if(TAMBAHAN_ALKES.matcher(nama).find()){
                grup="ALKES";
            }else if(nama.trim().toLowerCase().startsWith("tambahan ")){
                grup="OBAT";
            }else{
                String[] jenis={null};
                String awalan=nama.trim().replace("\\","\\\\").replace("%","\\%").replace("_","\\_");
                if(awalan.length()>=4){
                    queryParam("select kode_kategori from databarang where nama_brng like ? order by nama_brng limit 1",new String[]{awalan+"%"},rs->jenis[0]=rs.getString(1));
                }
                grup=jenis[0]==null||jenis[0].equals("")?"MEDIS":(KATEGORI_ALKES.equals(jenis[0])?"ALKES":"OBAT");
            }
            grupTambahanCache.put(nama,grup);
        }
        return grup;
    }

    private interface Baca { void baca(ResultSet rs) throws Exception; }

    private void query(String sql,Baca baca) throws Exception {
        query(sql,baca,false);
    }

    /** parameter: semua no_rawat (in ...) atau hanya no_rawat utama (satu ?) */
    private void query(String sql,Baca baca,boolean hanyaUtama) throws Exception {
        queryParam(sql,hanyaUtama?new String[]{rawat.get(0)}:rawat.toArray(new String[0]),baca);
    }

    private void queryParam(String sql,String[] param,Baca baca) throws Exception {
        try (PreparedStatement ps=koneksi.prepareStatement(sql)) {
            for(int i=0;i<param.length;i++){
                ps.setString(i+1,param[i]);
            }
            try (ResultSet rs=ps.executeQuery()) {
                while(rs.next()){
                    baca.baca(rs);
                }
            }
        }
    }

    private double satuAngka(String sql) throws Exception {
        final double[] v={0};
        query(sql,rs->v[0]=rs.getDouble(1));
        return v[0];
    }

    private String satuTeks(String sql) throws Exception {
        try (PreparedStatement ps=koneksi.prepareStatement(sql);ResultSet rs=ps.executeQuery()) {
            return rs.next()?rs.getString(1):"";
        }
    }

    private static void sel(org.apache.poi.ss.usermodel.Row row,int k,String isi,org.apache.poi.ss.usermodel.CellStyle gaya){
        org.apache.poi.ss.usermodel.Cell c=row.createCell(k);
        c.setCellValue(isi==null?"":isi.replace("`","’")); // Khanza menyimpan petik sebagai `
        if(gaya!=null) c.setCellStyle(gaya);
    }

    private static String teks(Object o){
        return o==null?"":o.toString();
    }

    private static double angka(Object o){
        return o instanceof Number?((Number)o).doubleValue():0;
    }

    private static String tglNota(String tgl){
        if(tgl==null||tgl.equals("")||tgl.startsWith("0000")||tgl.equals(TANPA_TGL)) return "";
        String[] p=tgl.substring(0,Math.min(10,tgl.length())).split("-");
        return p.length==3?p[2]+"/"+p[1]+"/"+p[0]:tgl;
    }

    private static String rp(double v){
        java.text.DecimalFormatSymbols s=new java.text.DecimalFormatSymbols();
        s.setGroupingSeparator('.');
        s.setDecimalSeparator(',');
        return new java.text.DecimalFormat("#,##0.00",s).format(Math.round(v*100)/100.0);
    }
}
