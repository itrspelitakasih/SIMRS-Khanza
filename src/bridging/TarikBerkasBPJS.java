package bridging;

import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.sekuel;
import fungsi.validasi;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.sf.jasperreports.engine.JRResultSetDataSource;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;

/**
 * RSPK: Tarik Berkas Klaim BPJS. Daftar berkas klaim per kunjungan, cek ada/tidaknya (satu query),
 * dan membuat isinya: report Jasper yang sama dengan cetakan di form aslinya, PDF dari HTML (CPPT,
 * rincian biaya), atau gambar/file dari server web (radiologi, EKG, berkas digital).
 * Semua pembuatan dijalankan berurutan di satu thread karena lab & triase memakai tabel sementara
 * (temporary_lab, temporary) seperti form aslinya.
 */
public final class TarikBerkasBPJS {
    private TarikBerkasBPJS() {}

    /** Jenis berkas klaim. sqlAda = ekspresi SQL (alias kunjungan: r) yang bernilai benar bila berkas ada. */
    public static final class Berkas {
        public final String kode, judul, kolom, sqlAda;
        Berkas(String kode, String judul, String kolom, String sqlAda) {
            this.kode = kode; this.judul = judul; this.kolom = kolom; this.sqlAda = sqlAda;
        }
        @Override public String toString() { return judul; }
    }

    public static final Berkas SEP = new Berkas("SEP", "SEP", "SEP",
        "exists(select 1 from bridging_sep x where x.no_rawat=r.no_rawat)");
    public static final Berkas SPRI = new Berkas("SPRI", "Surat Perintah Rawat Inap (SPRI)", "SPRI",
        "(exists(select 1 from bridging_surat_pri_bpjs x where x.no_rawat=r.no_rawat) or "+
        "exists(select 1 from bridging_surat_pri_bpjs x inner join bridging_sep s on s.noskdp=x.no_surat where s.no_rawat=r.no_rawat))");
    public static final Berkas KONTROL = new Berkas("KONTROL", "Surat Kontrol", "Srt.Kontrol",
        "exists(select 1 from bridging_surat_kontrol_bpjs x inner join bridging_sep s on s.noskdp=x.no_surat where s.no_rawat=r.no_rawat)");
    public static final Berkas TRIASE = new Berkas("TRIASE", "Triase IGD", "Triase",
        "exists(select 1 from data_triase_igd x where x.no_rawat=r.no_rawat)");
    public static final Berkas ASESMEN = new Berkas("ASESMEN", "Asesmen Awal Medis IGD", "Asesmen IGD",
        "exists(select 1 from penilaian_medis_igd x where x.no_rawat=r.no_rawat)");
    public static final Berkas RESUME_RJ = new Berkas("RESUME_RJ", "Resume Medis", "Resume",
        "exists(select 1 from resume_pasien x where x.no_rawat=r.no_rawat)");
    public static final Berkas RESUME_RI = new Berkas("RESUME_RI", "Resume Medis", "Resume",
        "exists(select 1 from resume_pasien_ranap x where x.no_rawat=r.no_rawat)");
    public static final Berkas CPPT_RJ = new Berkas("CPPT_RJ", "CPPT", "CPPT",
        "exists(select 1 from pemeriksaan_ralan x where x.no_rawat=r.no_rawat)");
    public static final Berkas CPPT_RI = new Berkas("CPPT_RI", "CPPT", "CPPT",
        "(exists(select 1 from pemeriksaan_ranap x where x.no_rawat=r.no_rawat) or exists(select 1 from pemeriksaan_ralan x where x.no_rawat=r.no_rawat))");
    public static final Berkas BILLING = new Berkas("BILLING", "Rincian Biaya", "Rincian",
        "exists(select 1 from billing x where x.no_rawat=r.no_rawat)");
    public static final Berkas LAB = new Berkas("LAB", "Laboratorium", "Lab",
        "exists(select 1 from periksa_lab x where x.no_rawat=r.no_rawat and x.kategori='PK')");
    public static final Berkas RAD = new Berkas("RAD", "Radiologi", "Radiologi",
        "exists(select 1 from periksa_radiologi x where x.no_rawat=r.no_rawat)");
    public static final Berkas EKG = new Berkas("EKG", "EKG", "EKG",
        "exists(select 1 from hasil_pemeriksaan_ekg x where x.no_rawat=r.no_rawat)");
    public static final Berkas OPERASI = new Berkas("OPERASI", "Laporan Operasi", "Operasi",
        "exists(select 1 from laporan_operasi x where x.no_rawat=r.no_rawat)");
    public static final Berkas DIGITAL = new Berkas("DIGITAL", "Berkas Digital", "Berkas Digital",
        "exists(select 1 from berkas_digital_perawatan x where x.no_rawat=r.no_rawat)");

    // ---- Berkas tambahan sesuai ceklist bukti kelengkapan pengajuan klaim (Tarik Berkas per tab RJ / UGD / RI)

    /** Kode poli UGD (filter tab Rawat Jalan / UGD), bentuk "(...)" untuk "in". */
    public static final String POLI_UGD = "('UGD','UGD-K','IGDK')";

    /** Hasil scan di berkas digital perawatan yang nama master berkasnya memenuhi kondisi (alias master: m). */
    private static String adaScan(String kondisi) {
        return "exists(select 1 from berkas_digital_perawatan x inner join master_berkas_digital m on m.kode=x.kode where x.no_rawat=r.no_rawat and (" + kondisi + "))";
    }
    private static final String SCAN_RUJUKAN = "upper(m.nama) like '%RUJUK%' and upper(m.nama) not like '%KELUAR%'";
    private static final String SCAN_PENGANTAR = "upper(m.nama) like '%PENGANTAR%'";
    private static final String SCAN_RUJUK_KELUAR = "upper(m.nama) like '%RUJUK%KELUAR%'";
    private static final String SCAN_RAHARJA = "upper(m.nama) like '%RAHARJA%'";
    private static final String SCAN_KEMATIAN = "upper(m.nama) like '%KEMATIAN%' or upper(m.nama) like '%MENINGGAL%'";

    public static final Berkas BUKTI_RJ = new Berkas("BUKTI_RJ", "Bukti Pelayanan (RJTL)", "Bukti RJTL", "1=1");
    public static final Berkas BUKTI_UGD = new Berkas("BUKTI_UGD", "Bukti Pelayanan (UGD)", "Bukti UGD", "1=1");
    public static final Berkas BUKTI_RI = new Berkas("BUKTI_RI", "Bukti Pelayanan (RITL)", "Bukti RITL", "1=1");
    public static final Berkas RUJUKAN = new Berkas("RUJUKAN", "Lembar Rujukan / Surat Kontrol", "Rujukan/Kontrol",
        "(" + KONTROL.sqlAda + " or " + adaScan(SCAN_RUJUKAN) + ")");
    public static final Berkas PENGANTAR_UGD = new Berkas("PENGANTAR_UGD", "Surat Pengantar Pasien UGD", "Pengantar UGD", adaScan(SCAN_PENGANTAR));
    public static final Berkas PENGANTAR_RI = new Berkas("PENGANTAR_RI", "Surat Pengantar Dirawat", "Pengantar Rawat",
        "(" + SPRI.sqlAda + " or exists(select 1 from permintaan_ranap x where x.no_rawat=r.no_rawat) or " + adaScan(SCAN_PENGANTAR) + ")");
    public static final Berkas PA = new Berkas("PA", "Patologi Anatomi", "PA",
        "exists(select 1 from detail_periksa_labpa x where x.no_rawat=r.no_rawat)");
    public static final Berkas KEMATIAN = new Berkas("KEMATIAN", "Surat Kematian", "Srt.Kematian",
        "(exists(select 1 from pasien_mati x where x.no_rkm_medis=r.no_rkm_medis and x.tanggal>=r.tgl_registrasi) or " + adaScan(SCAN_KEMATIAN) + ")");
    public static final Berkas RUJUK_KELUAR = new Berkas("RUJUK_KELUAR", "Surat Rujukan Keluar", "Rujuk Keluar",
        "(exists(select 1 from bridging_rujukan_bpjs x inner join bridging_sep s on s.no_sep=x.no_sep where s.no_rawat=r.no_rawat) or " +
        "exists(select 1 from rujuk x where x.no_rawat=r.no_rawat) or " + adaScan(SCAN_RUJUK_KELUAR) + ")");
    public static final Berkas RAHARJA = new Berkas("RAHARJA", "Surat Jaminan Jasa Raharja", "Jasa Raharja", adaScan(SCAN_RAHARJA));

    /** Berkas digital per tab, tanpa scan yang sudah punya kolom sendiri di tab itu. */
    private static final String LAIN_RJ = SCAN_RUJUKAN, LAIN_UGD = SCAN_PENGANTAR,
        LAIN_RI = SCAN_PENGANTAR + " or " + SCAN_RUJUK_KELUAR + " or " + SCAN_RAHARJA + " or " + SCAN_KEMATIAN;
    private static Berkas digitalLain(String kode, String kecuali) {
        return new Berkas(kode, "Berkas Digital Lain", "Berkas Digital",
            "exists(select 1 from berkas_digital_perawatan x left join master_berkas_digital m on m.kode=x.kode where x.no_rawat=r.no_rawat and not ifnull(" + kecuali + ",false))");
    }
    public static final Berkas DIGITAL_RJ = digitalLain("DIGITAL_RJ", LAIN_RJ);
    public static final Berkas DIGITAL_UGD = digitalLain("DIGITAL_UGD", LAIN_UGD);
    public static final Berkas DIGITAL_RI = digitalLain("DIGITAL_RI", LAIN_RI);

    /** Jenis tab Tarik Berkas (= indeks tab). */
    public static final int RJ = 0, UGD = 1, RI = 2;

    /** Daftar untuk Kelengkapan Berkas RME (panel & laporan): tetap seperti semula. */
    private static final List<Berkas> RALAN = Collections.unmodifiableList(Arrays.asList(
        SEP, KONTROL, TRIASE, ASESMEN, RESUME_RJ, CPPT_RJ, BILLING, LAB, RAD, EKG, OPERASI, DIGITAL));
    private static final List<Berkas> RANAP = Collections.unmodifiableList(Arrays.asList(
        SEP, SPRI, TRIASE, ASESMEN, RESUME_RI, CPPT_RI, BILLING, LAB, RAD, EKG, OPERASI, DIGITAL));

    /** Daftar berkas Kelengkapan RME (ralan / ranap). */
    public static List<Berkas> daftar(boolean ranap) { return ranap ? RANAP : RALAN; }

    private static List<List<Berkas>> klaim;

    /**
     * Daftar berkas klaim Tarik Berkas per jenis (RJ / UGD / RI), urut ceklist kelengkapan pengajuan klaim
     * lalu berkas pendukung lain; urutan ini juga nomor file saat disimpan. Dibuat sekali (cek tabel USG).
     */
    public static synchronized List<Berkas> daftar(int jenis) {
        if (klaim == null) {
            Berkas usg = usg();
            klaim = Arrays.asList(
                Collections.unmodifiableList(Arrays.asList(
                    SEP, BUKTI_RJ, RUJUKAN, RESUME_RJ, BILLING, LAB, PA, RAD, usg, EKG, CPPT_RJ, OPERASI, DIGITAL_RJ)),
                Collections.unmodifiableList(Arrays.asList(
                    SEP, BUKTI_UGD, TRIASE, BILLING, LAB, PA, RAD, usg, EKG, PENGANTAR_UGD, ASESMEN, RESUME_RJ, CPPT_RJ, OPERASI, DIGITAL_UGD)),
                Collections.unmodifiableList(Arrays.asList(
                    SEP, PENGANTAR_RI, BUKTI_RI, LAB, PA, RAD, usg, EKG, RESUME_RI, BILLING, OPERASI,
                    KEMATIAN, RUJUK_KELUAR, RAHARJA, TRIASE, ASESMEN, CPPT_RI, DIGITAL_RI)));
        }
        return klaim.get(jenis == UGD || jenis == RI ? jenis : RJ);
    }

    // ---- USG: hasil_pemeriksaan_usg + varian (abdomen, gynecologi, ...) yang tabel & report-nya tersedia
    private static final List<String[]> USG_VARIAN = new ArrayList<>(); // {tabel, report, folder gambar, judul}

    private static Berkas usg() {
        List<String> tabel = new ArrayList<>();
        try (PreparedStatement ps = kon().prepareStatement("select table_name from information_schema.tables where table_schema=database() " +
                "and table_name like 'hasil\\_pemeriksaan\\_usg%' and table_name not like '%\\_gambar' order by table_name");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) tabel.add(rs.getString(1).toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            System.out.println("Notif Tarik Berkas USG : " + e);
            tabel.add("hasil_pemeriksaan_usg");
        }
        StringBuilder ada = new StringBuilder();
        for (String t : tabel) {
            String varian = t.equals("hasil_pemeriksaan_usg") ? "" : t.substring("hasil_pemeriksaan_usg_".length());
            String nama = varian.isEmpty() ? "" : Character.toUpperCase(varian.charAt(0)) + varian.substring(1);
            String report = "rptCetakHasilPemeriksaanUSG" + nama + ".jasper";
            if (!t.matches("[a-z0-9_]+") || !new File("./report/" + report).isFile()) continue;
            USG_VARIAN.add(new String[]{t, report, "hasilpemeriksaanusg" + varian, nama.isEmpty() ? "USG" : "USG " + nama});
            ada.append(ada.length() == 0 ? "" : " or ").append("exists(select 1 from ").append(t).append(" x where x.no_rawat=r.no_rawat)");
        }
        return new Berkas("USG", "USG", "USG", ada.length() == 0 ? "false" : "(" + ada + ")");
    }

    /** Satu dokumen hasil: report Jasper, PDF jadi, atau file dari server web (url). */
    public static final class Dok {
        public final String nama;
        public final JasperPrint jp;
        public final byte[] pdf;
        public final String url, ext;
        private Dok(String nama, JasperPrint jp, byte[] pdf, String url, String ext) {
            this.nama = nama; this.jp = jp; this.pdf = pdf; this.url = url; this.ext = ext;
        }
        static Dok jasper(String nama, JasperPrint jp) { return new Dok(nama, jp, null, null, "pdf"); }
        static Dok pdf(String nama, byte[] isi) { return new Dok(nama, null, isi, null, "pdf"); }
        static Dok web(String nama, String url) {
            String e = url.substring(url.lastIndexOf('/') + 1);
            e = e.contains(".") ? e.substring(e.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "jpg";
            if (e.length() > 5 || e.isEmpty()) e = "jpg";
            return new Dok(nama, null, null, url, e);
        }
        public boolean gambar() { return url != null && !ext.equals("pdf"); }
    }

    // ===================================================================== pembuatan berkas

    private static final validasi VALID = new validasi();
    private static final sekuel SEQUEL = new sekuel();

    private static Connection kon() { return koneksiDB.condb(); }

    /** Buat semua dokumen satu jenis berkas untuk satu kunjungan (kosong = tidak ada). */
    public static List<Dok> buat(Berkas b, String noRawat) throws Exception {
        switch (b.kode) {
            case "SEP": return sep(noRawat);
            case "SPRI": return spri(noRawat);
            case "KONTROL": return suratKontrol(noRawat);
            case "TRIASE": return triase(noRawat);
            case "ASESMEN": return asesmenIGD(noRawat);
            case "RESUME_RJ": return resumeRalan(noRawat);
            case "RESUME_RI": return resumeRanap(noRawat);
            case "CPPT_RJ": return cppt(noRawat, false);
            case "CPPT_RI": return cppt(noRawat, true);
            case "BILLING": return rincianBiaya(noRawat);
            case "LAB": return lab(noRawat);
            case "RAD": return radiologi(noRawat);
            case "EKG": return ekg(noRawat);
            case "OPERASI": return operasi(noRawat);
            case "DIGITAL": return berkasDigital(noRawat);
            case "BUKTI_RJ": case "BUKTI_UGD": return buktiPelayananRalan(noRawat);
            case "BUKTI_RI": return buktiPelayananRanap(noRawat);
            case "RUJUKAN": return gabungDok(suratKontrol(noRawat), scan(noRawat, SCAN_RUJUKAN, "Rujukan"));
            case "PENGANTAR_UGD": return scan(noRawat, SCAN_PENGANTAR, "Surat Pengantar");
            case "PENGANTAR_RI": return gabungDok(spri(noRawat), permintaanRanap(noRawat), scan(noRawat, SCAN_PENGANTAR, "Surat Pengantar"));
            case "PA": return patologiAnatomi(noRawat);
            case "USG": return usg(noRawat);
            case "KEMATIAN": return gabungDok(suratKematian(noRawat), scan(noRawat, SCAN_KEMATIAN, "Surat Kematian"));
            case "RUJUK_KELUAR": return gabungDok(rujukanKeluar(noRawat), scan(noRawat, SCAN_RUJUK_KELUAR, "Rujukan Keluar"));
            case "RAHARJA": return scan(noRawat, SCAN_RAHARJA, "Jasa Raharja");
            case "DIGITAL_RJ": return scan(noRawat, "not ifnull(" + LAIN_RJ + ",false)", "Berkas Digital");
            case "DIGITAL_UGD": return scan(noRawat, "not ifnull(" + LAIN_UGD + ",false)", "Berkas Digital");
            case "DIGITAL_RI": return scan(noRawat, "not ifnull(" + LAIN_RI + ",false)", "Berkas Digital");
            default: return new ArrayList<>();
        }
    }

    private static Map<String, Object> paramRS(String sqlLogo) {
        Map<String, Object> p = new HashMap<>();
        p.put("namars", akses.getnamars());
        p.put("alamatrs", akses.getalamatrs());
        p.put("kotars", akses.getkabupatenrs());
        p.put("propinsirs", akses.getpropinsirs());
        p.put("kontakrs", akses.getkontakrs());
        p.put("emailrs", akses.getemailrs());
        p.put("logo", SEQUEL.cariGambar(sqlLogo));
        return p;
    }

    private static Map<String, Object> paramRS() { return paramRS("select setting.logo from setting"); }

    private static JasperPrint isi(String report, Map<String, Object> p) throws Exception {
        return JasperFillManager.fillReport("./report/" + report, p, kon());
    }

    private static JasperPrint isiQuery(String report, Map<String, Object> p, String sql, String... arg) throws Exception {
        try (PreparedStatement ps = kon().prepareStatement(sql)) {
            for (int i = 0; i < arg.length; i++) ps.setString(i + 1, arg[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return JasperFillManager.fillReport("./report/" + report, p, new JRResultSetDataSource(rs));
            }
        }
    }

    private static String cari(String sql, String... arg) {
        try (PreparedStatement ps = kon().prepareStatement(sql)) {
            for (int i = 0; i < arg.length; i++) ps.setString(i + 1, arg[i]);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getString(1) == null ? "" : rs.getString(1);
            }
        } catch (Exception e) {
            System.out.println("Notif Tarik Berkas : " + e);
        }
        return "";
    }

    /** Nama dokter dari cache/dokter.iyem, cadangan ke DB (dokter nonaktif tidak ada di cache). */
    private static String namaDokter(String kode) {
        String nama = sekuel.cariCacheIyem("dokter", "KodeDokter", "NamaDokter", kode);
        return nama.isEmpty() ? cari("select nm_dokter from dokter where kd_dokter=?", kode) : nama;
    }

    /** Nama petugas dari cache/petugas.iyem, cadangan ke DB. */
    private static String namaPetugas(String kode) {
        String nama = sekuel.cariCacheIyem("petugas", "NIP", "NamaPetugas", kode);
        return nama.isEmpty() ? cari("select nama from petugas where nip=?", kode) : nama;
    }

    private static List<String[]> baris(String sql, int kolom, String... arg) throws Exception {
        List<String[]> hasil = new ArrayList<>();
        try (PreparedStatement ps = kon().prepareStatement(sql)) {
            for (int i = 0; i < arg.length; i++) ps.setString(i + 1, arg[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String[] b = new String[kolom];
                    for (int i = 0; i < kolom; i++) b[i] = rs.getString(i + 1) == null ? "" : rs.getString(i + 1);
                    hasil.add(b);
                }
            }
        }
        return hasil;
    }

    /** Teks tanda tangan elektronik seperti di form aslinya. */
    private static String finger(String nama, String id, String tanggal) {
        String sidik = cari("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?", id);
        return "Dikeluarkan di " + akses.getnamars() + ", Kabupaten/Kota " + akses.getkabupatenrs() +
            "\nDitandatangani secara elektronik oleh " + nama + "\nID " + (sidik.equals("") ? id : sidik) + "\n" + tanggal;
    }

    private static String tgl3(String tanggal) {
        if (tanggal == null || tanggal.length() < 10) return tanggal == null ? "" : tanggal;
        return VALID.SetTgl3(tanggal.substring(0, 10));
    }

    private static String jamFile(String jam) {
        return jam == null || jam.length() < 5 ? "" : jam.substring(0, 5).replace(':', '.');
    }

    // ---- SEP
    private static List<Dok> sep(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select no_sep,jnspelayanan from bridging_sep where no_rawat=? order by tglsep,no_sep", 2, noRawat)) {
            Map<String, Object> p = paramRS("select gambar.bpjs from gambar");
            p.put("prb", cari("select bpjs_prb.prb from bpjs_prb where bpjs_prb.no_sep=?", s[0]));
            p.put("parameter", s[0]);
            hasil.add(Dok.jasper("SEP " + s[0], isi(s[1].equals("1") ? "rptBridgingSEP.jasper" : "rptBridgingSEP2.jasper", p)));
        }
        return hasil;
    }

    // ---- SPRI (BPJSSPRI.MnSurat)
    private static List<Dok> spri(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris(
                "select no_surat,no_rawat,nm_dokter_bpjs,kd_dokter_bpjs,tgl_surat from bridging_surat_pri_bpjs where no_rawat=? " +
                "or no_surat in (select noskdp from bridging_sep where no_rawat=?) order by tgl_surat", 5, noRawat, noRawat)) {
            Map<String, Object> p = paramRS("select gambar.bpjs from gambar");
            p.put("parameter", s[1]);
            p.put("finger", "Dikeluarkan di " + akses.getnamars() + ", Kabupaten/Kota " + akses.getkabupatenrs() +
                "\nDitandatangani secara elektronik oleh " + s[2] + "\nID " + s[3] + "\n" + tgl3(s[4]));
            hasil.add(Dok.jasper("SPRI " + s[0], isiQuery("rptBridgingSuratPRI2.jasper", p,
                "select bridging_surat_pri_bpjs.no_rawat,bridging_surat_pri_bpjs.no_kartu,reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.tgl_lahir," +
                "pasien.jk,bridging_surat_pri_bpjs.diagnosa,bridging_surat_pri_bpjs.tgl_surat,bridging_surat_pri_bpjs.no_surat," +
                "bridging_surat_pri_bpjs.tgl_rencana,bridging_surat_pri_bpjs.kd_dokter_bpjs,bridging_surat_pri_bpjs.nm_dokter_bpjs," +
                "bridging_surat_pri_bpjs.kd_poli_bpjs,bridging_surat_pri_bpjs.nm_poli_bpjs from reg_periksa inner join bridging_surat_pri_bpjs " +
                "on bridging_surat_pri_bpjs.no_rawat=reg_periksa.no_rawat inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
                "where bridging_surat_pri_bpjs.no_surat=?", s[0])));
        }
        return hasil;
    }

    // ---- Surat kontrol VClaim yang dipakai untuk kunjungan ini (BPJSSuratKontrol.MnSurat)
    private static List<Dok> suratKontrol(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris(
                "select k.no_surat,s.no_rawat,k.nm_dokter_bpjs,k.kd_dokter_bpjs,k.tgl_rencana from bridging_surat_kontrol_bpjs k " +
                "inner join bridging_sep s on s.no_sep=k.no_sep where k.no_surat in (select noskdp from bridging_sep where no_rawat=?) order by k.tgl_surat", 5, noRawat)) {
            Map<String, Object> p = paramRS("select gambar.bpjs from gambar");
            p.put("parameter", s[1]);
            p.put("finger", "Dikeluarkan di " + akses.getnamars() + ", Kabupaten/Kota " + akses.getkabupatenrs() +
                "\nDitandatangani secara elektronik oleh " + s[2] + "\nID " + s[3] + "\n" + tgl3(s[4]));
            hasil.add(Dok.jasper("Surat Kontrol " + s[0], isiQuery("rptBridgingSuratKontrol2.jasper", p,
                "select bridging_sep.no_rawat,bridging_sep.no_sep,bridging_sep.no_kartu,bridging_sep.nomr,bridging_sep.nama_pasien,bridging_sep.tanggal_lahir," +
                "bridging_sep.jkel,bridging_sep.diagawal,bridging_sep.nmdiagnosaawal,bridging_surat_kontrol_bpjs.tgl_surat,bridging_surat_kontrol_bpjs.no_surat," +
                "bridging_surat_kontrol_bpjs.tgl_rencana,bridging_surat_kontrol_bpjs.kd_dokter_bpjs,bridging_surat_kontrol_bpjs.nm_dokter_bpjs," +
                "bridging_surat_kontrol_bpjs.kd_poli_bpjs,bridging_surat_kontrol_bpjs.nm_poli_bpjs from bridging_sep inner join bridging_surat_kontrol_bpjs " +
                "on bridging_surat_kontrol_bpjs.no_sep=bridging_sep.no_sep where bridging_surat_kontrol_bpjs.no_surat=?", s[0])));
        }
        return hasil;
    }

    // ---- Triase IGD (RMTriaseIGD, lembar triase skala 1-5)
    private static List<Dok> triase(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        int skala = 0;
        for (int n = 1; n <= 5 && skala == 0; n++) {
            if (!cari("select count(*) from data_triase_igddetail_skala" + n + " where no_rawat=?", noRawat).equals("0")) skala = n;
        }
        if (skala == 0) return hasil;
        boolean primer = skala <= 2;
        String tabel = primer ? "data_triase_igdprimer" : "data_triase_igdsekunder";
        Map<String, Object> p = paramRS();
        try (PreparedStatement ps = kon().prepareStatement(
                "select " + (primer ? "x.keluhan_utama,x.kebutuhan_khusus," : "x.anamnesa_singkat as keluhan_utama,'' as kebutuhan_khusus,") +
                "x.catatan,x.plan,x.tanggaltriase,x.nik,t.tekanan_darah,t.nadi,t.pernapasan,t.suhu,t.saturasi_o2,t.nyeri," +
                "t.no_rawat,pasien.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.tgl_lahir,pegawai.nama,t.tgl_kunjungan,t.cara_masuk," +
                "master_triase_macam_kasus.macam_kasus from " + tabel + " x inner join data_triase_igd t on t.no_rawat=x.no_rawat " +
                "inner join reg_periksa on reg_periksa.no_rawat=t.no_rawat inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
                "inner join pegawai on pegawai.nik=x.nik inner join master_triase_macam_kasus on master_triase_macam_kasus.kode_kasus=t.kode_kasus " +
                "where t.no_rawat=?")) {
            ps.setString(1, noRawat);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return hasil;
                p.put("norawat", rs.getString("no_rawat"));
                p.put("norm", rs.getString("no_rkm_medis"));
                p.put("namapasien", rs.getString("nm_pasien"));
                p.put("tanggallahir", rs.getDate("tgl_lahir"));
                p.put("jk", rs.getString("jk").replaceAll("L", "Laki-Laki").replaceAll("P", "Perempuan"));
                p.put("tanggalkunjungan", rs.getDate("tgl_kunjungan"));
                p.put("jamkunjungan", rs.getString("tgl_kunjungan").substring(11, 19));
                p.put("caradatang", rs.getString("cara_masuk"));
                p.put("macamkasus", rs.getString("macam_kasus"));
                p.put("keluhanutama", rs.getString("keluhan_utama"));
                if (primer) p.put("kebutuhankhusus", rs.getString("kebutuhan_khusus"));
                p.put("plan", rs.getString("plan"));
                p.put("tanggaltriase", rs.getDate("tanggaltriase"));
                p.put("jamtriase", rs.getString("tanggaltriase").substring(11, 19));
                p.put("pegawai", rs.getString("nama"));
                p.put("catatan", rs.getString("catatan"));
                p.put("tandavital", "Suhu (C) : " + rs.getString("suhu") + ", Nyeri : " + rs.getString("nyeri") + ", Tensi : " + rs.getString("tekanan_darah") +
                    ", Nadi(/menit) : " + rs.getString("nadi") + ", Saturasi O2(%) : " + rs.getString("saturasi_o2") + ", Respirasi(/menit) : " + rs.getString("pernapasan"));
                p.put("finger", finger(rs.getString("nama"), rs.getString("nik"), tgl3(rs.getString("tanggaltriase"))));
            }
        }
        String ip = akses.getalamatip();
        SEQUEL.queryu("delete from temporary where temp37='" + ip + "'");
        int i = 1;
        for (String[] pem : baris(
                "select master_triase_pemeriksaan.kode_pemeriksaan,master_triase_pemeriksaan.nama_pemeriksaan from master_triase_pemeriksaan " +
                "inner join master_triase_skala" + skala + " on master_triase_pemeriksaan.kode_pemeriksaan=master_triase_skala" + skala + ".kode_pemeriksaan " +
                "inner join data_triase_igddetail_skala" + skala + " on master_triase_skala" + skala + ".kode_skala" + skala + "=data_triase_igddetail_skala" + skala + ".kode_skala" + skala + " " +
                "where data_triase_igddetail_skala" + skala + ".no_rawat=? group by master_triase_pemeriksaan.kode_pemeriksaan order by master_triase_pemeriksaan.kode_pemeriksaan", 2, noRawat)) {
            String data = "";
            for (String[] d : baris(
                    "select master_triase_skala" + skala + ".pengkajian_skala" + skala + " from master_triase_skala" + skala + " inner join data_triase_igddetail_skala" + skala +
                    " on master_triase_skala" + skala + ".kode_skala" + skala + "=data_triase_igddetail_skala" + skala + ".kode_skala" + skala +
                    " where master_triase_skala" + skala + ".kode_pemeriksaan=? and data_triase_igddetail_skala" + skala + ".no_rawat=? order by data_triase_igddetail_skala" + skala + ".kode_skala" + skala, 1, pem[0], noRawat)) {
                data = d[0] + ", " + data;
            }
            if (data.endsWith(", ")) data = data.substring(0, data.length() - 2);
            simpanTemporary("temporary", i++, ip, pem[1], data);
        }
        hasil.add(Dok.jasper("Triase IGD Skala " + skala, isiQuery("rptLembarTriaseSkala" + skala + ".jasper", p,
            "select * from temporary where temporary.temp37=? order by temporary.no", ip)));
        return hasil;
    }

    /** Isi satu baris tabel sementara (no, temp1.., sisanya kosong; temp37 = penanda bila diisi). */
    private static void simpanTemporary(String tabel, int no, String temp37, String... isi) throws Exception {
        StringBuilder sql = new StringBuilder("insert into ").append(tabel).append(" values(?");
        for (int i = 1; i <= 37; i++) sql.append(",?");
        sql.append(")");
        try (PreparedStatement ps = kon().prepareStatement(sql.toString())) {
            ps.setInt(1, no);
            for (int i = 1; i <= 37; i++) {
                String v = i <= isi.length ? isi[i - 1] : "";
                if (i == 37 && temp37 != null) v = temp37;
                ps.setString(i + 1, v == null ? "" : v);
            }
            ps.executeUpdate();
        }
    }

    // ---- Asesmen awal medis IGD (RMPenilaianAwalMedisIGD)
    private static List<Dok> asesmenIGD(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select penilaian_medis_igd.kd_dokter,dokter.nm_dokter,penilaian_medis_igd.tanggal from penilaian_medis_igd " +
                "inner join dokter on penilaian_medis_igd.kd_dokter=dokter.kd_dokter where penilaian_medis_igd.no_rawat=?", 3, noRawat)) {
            Map<String, Object> p = paramRS();
            try {
                p.put("lokalis", widget.PanelLokalis.gambarCetak("/picture/semua.png",
                    cari("select penilaian_medis_igd_lokalis.data from penilaian_medis_igd_lokalis where penilaian_medis_igd_lokalis.no_rawat=?", noRawat), 1653, 369));
            } catch (Exception e) {
                System.out.println("Notif Tarik Berkas lokalis : " + e);
            }
            p.put("finger", finger(s[1], s[0], tgl3(s[2])));
            hasil.add(Dok.jasper("Asesmen Awal Medis IGD", isiQuery("rptCetakPenilaianAwalMedisIGD.jasper", p,
                "select reg_periksa.no_rawat,pasien.no_rkm_medis,pasien.nm_pasien,if(pasien.jk='L','Laki-Laki','Perempuan') as jk,pasien.tgl_lahir,penilaian_medis_igd.tanggal," +
                "penilaian_medis_igd.kd_dokter,penilaian_medis_igd.anamnesis,penilaian_medis_igd.hubungan,penilaian_medis_igd.keluhan_utama,penilaian_medis_igd.rps,penilaian_medis_igd.rpk,penilaian_medis_igd.rpd,penilaian_medis_igd.rpo,penilaian_medis_igd.alergi," +
                "penilaian_medis_igd.keadaan,penilaian_medis_igd.gcs,penilaian_medis_igd.kesadaran,penilaian_medis_igd.td,penilaian_medis_igd.nadi,penilaian_medis_igd.rr,penilaian_medis_igd.suhu,penilaian_medis_igd.spo,penilaian_medis_igd.bb,penilaian_medis_igd.tb," +
                "penilaian_medis_igd.kepala,penilaian_medis_igd.mata,penilaian_medis_igd.gigi,penilaian_medis_igd.leher,penilaian_medis_igd.thoraks,penilaian_medis_igd.abdomen,penilaian_medis_igd.ekstremitas,penilaian_medis_igd.genital,penilaian_medis_igd.ket_fisik," +
                "penilaian_medis_igd.ket_lokalis,penilaian_medis_igd.ekg,penilaian_medis_igd.rad,penilaian_medis_igd.lab,penilaian_medis_igd.diagnosis,penilaian_medis_igd.tata,dokter.nm_dokter " +
                "from reg_periksa inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
                "inner join penilaian_medis_igd on reg_periksa.no_rawat=penilaian_medis_igd.no_rawat " +
                "inner join dokter on penilaian_medis_igd.kd_dokter=dokter.kd_dokter where penilaian_medis_igd.no_rawat=?", noRawat)));
        }
        return hasil;
    }

    // ---- Resume rawat jalan (RMDataResumePasien.MnLaporanResume)
    private static List<Dok> resumeRalan(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select resume_pasien.kd_dokter,dokter.nm_dokter,poliklinik.nm_poli,DATE_FORMAT(reg_periksa.tgl_registrasi,'%d-%m-%Y') " +
                "from resume_pasien inner join dokter on dokter.kd_dokter=resume_pasien.kd_dokter inner join reg_periksa on reg_periksa.no_rawat=resume_pasien.no_rawat " +
                "inner join poliklinik on poliklinik.kd_poli=reg_periksa.kd_poli where resume_pasien.no_rawat=?", 4, noRawat)) {
            Map<String, Object> p = paramRS();
            p.put("norawat", noRawat);
            p.put("ruang", s[2]);
            p.put("tanggalkeluar", s[3]);
            p.put("finger", finger(s[1], s[0], s[3]));
            hasil.add(Dok.jasper("Resume Medis", isi("rptLaporanResume.jasper", p)));
        }
        return hasil;
    }

    // ---- Resume rawat inap (RMDataResumePasienRanap.MnLaporanResume)
    private static List<Dok> resumeRanap(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        List<String[]> res = baris("select resume_pasien_ranap.kd_dokter,dokter.nm_dokter,reg_periksa.kd_dokter from resume_pasien_ranap " +
            "inner join dokter on dokter.kd_dokter=resume_pasien_ranap.kd_dokter inner join reg_periksa on reg_periksa.no_rawat=resume_pasien_ranap.no_rawat " +
            "where resume_pasien_ranap.no_rawat=?", 3, noRawat);
        if (res.isEmpty()) return hasil;
        String[] s = res.get(0);
        String kdKamar = "", nmBangsal = "", tglKeluar = "", jamKeluar = "";
        for (String[] k : baris("select kamar_inap.kd_kamar,bangsal.nm_bangsal,kamar_inap.tgl_keluar,kamar_inap.jam_keluar from kamar_inap " +
                "inner join kamar on kamar_inap.kd_kamar=kamar.kd_kamar inner join bangsal on kamar.kd_bangsal=bangsal.kd_bangsal " +
                "where kamar_inap.no_rawat=? order by kamar_inap.tgl_keluar desc,kamar_inap.jam_keluar desc limit 1", 4, noRawat)) {
            kdKamar = k[0]; nmBangsal = k[1]; tglKeluar = k[2]; jamKeluar = k[3];
        }
        String keluar = tgl3(tglKeluar);
        Map<String, Object> p = paramRS();
        p.put("norawat", noRawat);
        p.put("finger", finger(s[1], s[0], keluar));
        int i = 2;
        for (String[] d : baris("select dpjp_ranap.kd_dokter,dokter.nm_dokter from dpjp_ranap inner join dokter on dpjp_ranap.kd_dokter=dokter.kd_dokter " +
                "where dpjp_ranap.no_rawat=? and dpjp_ranap.kd_dokter<>?", 2, noRawat, s[2])) {
            if (i <= 3) {
                p.put("finger" + i, finger(d[1], d[0], keluar));
                p.put("namadokter" + i, d[1]);
            }
            i++;
        }
        p.put("ruang", kdKamar + " " + nmBangsal);
        p.put("tanggalkeluar", keluar);
        p.put("jamkeluar", jamKeluar);
        hasil.add(Dok.jasper("Resume Medis", isi("rptLaporanResumeRanap.jasper", p)));
        return hasil;
    }

    // ---- Laboratorium PK per waktu periksa (DlgCariPeriksaLab, rptPeriksaLab2RSPK)
    private static List<Dok> lab(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] w : baris("select distinct tgl_periksa,jam from periksa_lab where no_rawat=? and kategori='PK' order by tgl_periksa,jam", 2, noRawat)) {
            Map<String, Object> p = paramRS();
            try (PreparedStatement ps = kon().prepareStatement(
                    "select periksa_lab.no_rawat,reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.umur,petugas.nama,DATE_FORMAT(periksa_lab.tgl_periksa,'%d-%m-%Y') as tgl_periksa,periksa_lab.jam,periksa_lab.nip," +
                    "periksa_lab.dokter_perujuk,periksa_lab.kd_dokter,concat(pasien.alamat,', ',ifnull(kelurahan.nm_kel,''),', ',ifnull(kecamatan.nm_kec,''),', ',ifnull(kabupaten.nm_kab,'')) as alamat,dokter.nm_dokter " +
                    "from periksa_lab inner join reg_periksa on periksa_lab.no_rawat=reg_periksa.no_rawat inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
                    "inner join petugas on periksa_lab.nip=petugas.nip inner join dokter on periksa_lab.kd_dokter=dokter.kd_dokter " +
                    "left join kelurahan on pasien.kd_kel=kelurahan.kd_kel left join kecamatan on pasien.kd_kec=kecamatan.kd_kec left join kabupaten on pasien.kd_kab=kabupaten.kd_kab " +
                    "where periksa_lab.kategori='PK' and periksa_lab.tgl_periksa=? and periksa_lab.jam=? and periksa_lab.no_rawat=? limit 1")) {
                ps.setString(1, w[0]);
                ps.setString(2, w[1]);
                ps.setString(3, noRawat);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) continue;
                    String[] kamar = kamarAtauPoli(noRawat);
                    p.put("noperiksa", rs.getString("no_rawat"));
                    p.put("norm", rs.getString("no_rkm_medis"));
                    p.put("namapasien", rs.getString("nm_pasien"));
                    p.put("jkel", rs.getString("jk"));
                    p.put("umur", rs.getString("umur"));
                    p.put("pengirim", namaDokter(rs.getString("dokter_perujuk")));
                    p.put("tanggal", rs.getString("tgl_periksa"));
                    p.put("penjab", rs.getString("nm_dokter"));
                    p.put("petugas", rs.getString("nama"));
                    p.put("jam", rs.getString("jam"));
                    p.put("alamat", rs.getString("alamat"));
                    p.put("kamar", kamar[0]);
                    p.put("namakamar", kamar[1]);
                    p.put("finger", finger(rs.getString("nm_dokter"), rs.getString("kd_dokter"), rs.getString("tgl_periksa")));
                    p.put("finger2", finger(rs.getString("nama"), rs.getString("nip"), rs.getString("tgl_periksa")));
                }
            }
            for (String[] pm : baris("select noorder,DATE_FORMAT(tgl_permintaan,'%d-%m-%Y'),jam_permintaan from permintaan_lab where no_rawat=? and tgl_hasil=? and jam_hasil=?", 3, noRawat, w[0], w[1])) {
                p.put("nopermintaan", pm[0]);
                p.put("tanggalpermintaan", pm[1]);
                p.put("jampermintaan", pm[2]);
            }
            SEQUEL.queryu("delete from temporary_lab");
            int i = 0;
            for (String[] jns : baris("select jns_perawatan_lab.kd_jenis_prw,jns_perawatan_lab.nm_perawatan from periksa_lab inner join jns_perawatan_lab " +
                    "on periksa_lab.kd_jenis_prw=jns_perawatan_lab.kd_jenis_prw where periksa_lab.kategori='PK' and periksa_lab.no_rawat=? and periksa_lab.tgl_periksa=? and periksa_lab.jam=?", 2, noRawat, w[0], w[1])) {
                simpanTemporary("temporary_lab", i++, null, jns[1]);
                for (String[] d : baris("select template_laboratorium.Pemeriksaan,detail_periksa_lab.nilai,template_laboratorium.satuan,detail_periksa_lab.nilai_rujukan,detail_periksa_lab.keterangan " +
                        "from detail_periksa_lab inner join template_laboratorium on detail_periksa_lab.id_template=template_laboratorium.id_template " +
                        "where detail_periksa_lab.no_rawat=? and detail_periksa_lab.kd_jenis_prw=? and detail_periksa_lab.tgl_periksa=? and detail_periksa_lab.jam=? order by template_laboratorium.urut", 5,
                        noRawat, jns[0], w[0], w[1])) {
                    simpanTemporary("temporary_lab", i++, null, "  " + d[0], d[1].replaceAll("'", "`"), d[2], d[3], d[4]);
                }
            }
            hasil.add(Dok.jasper("Laboratorium " + tgl3(w[0]) + " " + jamFile(w[1]), isi("rptPeriksaLab2RSPK.jasper", p)));
        }
        return hasil;
    }

    /** {"Kamar"/"Poli", nama kamar/poli} seperti di cetak lab & radiologi. */
    private static String[] kamarAtauPoli(String noRawat) {
        String kamar = cari("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat=? order by kamar_inap.tgl_masuk desc,kamar_inap.jam_masuk desc limit 1", noRawat);
        if (!kamar.equals("")) {
            return new String[]{"Kamar", kamar + ", " + cari("select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal where kamar.kd_kamar=?", kamar)};
        }
        return new String[]{"Poli", cari("select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli where reg_periksa.no_rawat=?", noRawat)};
    }

    private static String urlWeb(String folder, String lokasi) {
        return "http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB() + "/" + koneksiDB.HYBRIDWEB() + "/" + folder + "/" + lokasi;
    }

    // ---- Radiologi per waktu periksa + gambar (DlgCariPeriksaRadiologi, Model 1)
    private static List<Dok> radiologi(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] w : baris("select distinct tgl_periksa,jam from periksa_radiologi where no_rawat=? order by tgl_periksa,jam", 2, noRawat)) {
            String pemeriksaan = "", kdDokter = "", nip = "", perujuk = "";
            for (String[] r : baris("select jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.kd_dokter,periksa_radiologi.nip,periksa_radiologi.dokter_perujuk " +
                    "from periksa_radiologi inner join jns_perawatan_radiologi on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw " +
                    "where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? and periksa_radiologi.jam=?", 4, noRawat, w[0], w[1])) {
                pemeriksaan = r[0] + ", " + pemeriksaan;
                kdDokter = r[1]; nip = r[2]; perujuk = r[3];
            }
            String[] pasien = baris("select reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.umur,DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y'),concat(pasien.alamat,', ',ifnull(kelurahan.nm_kel,''),', ',ifnull(kecamatan.nm_kec,''),', ',ifnull(kabupaten.nm_kab,'')) " +
                "from reg_periksa inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis left join kelurahan on pasien.kd_kel=kelurahan.kd_kel " +
                "left join kecamatan on pasien.kd_kec=kecamatan.kd_kec left join kabupaten on pasien.kd_kab=kabupaten.kd_kab where reg_periksa.no_rawat=?", 6, noRawat).get(0);
            String nmDokter = namaDokter(kdDokter);
            String nmPetugas = namaPetugas(nip);
            String[] kamar = kamarAtauPoli(noRawat);
            String hasilBaca = "";
            for (String[] h : baris("select hasil from hasil_radiologi where no_rawat=? and tgl_periksa=? and jam=?", 1, noRawat, w[0], w[1])) {
                hasilBaca = hasilBaca.isEmpty() ? h[0] : hasilBaca + "\n" + h[0];
            }
            Map<String, Object> p = paramRS();
            p.put("noperiksa", noRawat);
            p.put("norm", pasien[0]);
            p.put("namapasien", pasien[1]);
            p.put("jkel", pasien[2]);
            p.put("umur", pasien[3]);
            p.put("lahir", pasien[4]);
            p.put("pengirim", namaDokter(perujuk));
            p.put("tanggal", tgl3(w[0]));
            p.put("penjab", nmDokter);
            p.put("petugas", nmPetugas);
            p.put("alamat", pasien[5]);
            p.put("kamar", kamar[0]);
            p.put("namakamar", kamar[1]);
            p.put("pemeriksaan", pemeriksaan);
            p.put("jam", w[1]);
            p.put("hasil", hasilBaca);
            p.put("finger", finger(nmDokter, kdDokter, tgl3(w[0])));
            p.put("finger2", finger(nmPetugas, nip, tgl3(w[0])));
            String nama = "Radiologi " + tgl3(w[0]) + " " + jamFile(w[1]);
            hasil.add(Dok.jasper(nama, isi("rptPeriksaRadiologi.jasper", p)));
            int g = 1;
            for (String[] gb : baris("select lokasi_gambar from gambar_radiologi where no_rawat=? and tgl_periksa=? and jam=?", 1, noRawat, w[0], w[1])) {
                if (!gb[0].trim().isEmpty()) hasil.add(Dok.web(nama + " Gambar " + (g++), urlWeb("radiologi", gb[0])));
            }
        }
        return hasil;
    }

    // ---- EKG + gambar (RMHasilPemeriksaanEKG)
    private static List<Dok> ekg(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select hasil_pemeriksaan_ekg.kd_dokter,dokter.nm_dokter,hasil_pemeriksaan_ekg.tanggal from hasil_pemeriksaan_ekg " +
                "inner join dokter on hasil_pemeriksaan_ekg.kd_dokter=dokter.kd_dokter where hasil_pemeriksaan_ekg.no_rawat=?", 3, noRawat)) {
            Map<String, Object> p = paramRS();
            p.put("finger", finger(s[1], s[0], tgl3(s[2])));
            hasil.add(Dok.jasper("EKG", isiQuery("rptCetakHasilPemeriksaanEKG.jasper", p,
                "select reg_periksa.no_rawat,pasien.no_rkm_medis,pasien.nm_pasien,pasien.tgl_lahir,hasil_pemeriksaan_ekg.tanggal," +
                "hasil_pemeriksaan_ekg.kd_dokter,dokter.nm_dokter,hasil_pemeriksaan_ekg.diagnosa_klinis,hasil_pemeriksaan_ekg.kiriman_dari," +
                "hasil_pemeriksaan_ekg.irama,hasil_pemeriksaan_ekg.laju_jantung,hasil_pemeriksaan_ekg.gelombangp," +
                "hasil_pemeriksaan_ekg.intervalpr,hasil_pemeriksaan_ekg.axis,hasil_pemeriksaan_ekg.kompleksqrs," +
                "hasil_pemeriksaan_ekg.segmenst,hasil_pemeriksaan_ekg.gelombangt," +
                "hasil_pemeriksaan_ekg.kesimpulan from reg_periksa inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
                "inner join hasil_pemeriksaan_ekg on reg_periksa.no_rawat=hasil_pemeriksaan_ekg.no_rawat " +
                "inner join dokter on hasil_pemeriksaan_ekg.kd_dokter=dokter.kd_dokter where hasil_pemeriksaan_ekg.no_rawat=?", noRawat)));
        }
        int g = 1;
        for (String[] gb : baris("select photo from hasil_pemeriksaan_ekg_gambar where no_rawat=?", 1, noRawat)) {
            if (!gb[0].trim().isEmpty() && !gb[0].trim().equals("-")) hasil.add(Dok.web("EKG Gambar " + (g++), urlWeb("hasilpemeriksaanekg", gb[0])));
        }
        return hasil;
    }

    // ---- Laporan operasi (DlgCariTagihanOperasi.MnLaporanOperasi)
    private static List<Dok> operasi(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        boolean ralan = cari("select status_lanjut from reg_periksa where no_rawat=?", noRawat).equals("Ralan");
        String tabel = ralan ? "pemeriksaan_ralan" : "pemeriksaan_ranap";
        for (String[] s : baris("select tanggal from laporan_operasi where no_rawat=? order by tanggal", 1, noRawat)) {
            String tanggal = s[0].length() > 19 ? s[0].substring(0, 19) : s[0];
            Map<String, Object> p = paramRS();
            p.put("norawat", noRawat);
            p.put("tanggaloperasi", tanggal);
            String operator = cari("select operasi.operator1 from operasi where operasi.no_rawat=? and operasi.tgl_operasi=?", noRawat, tanggal);
            p.put("finger", finger(namaDokter(operator), operator, tgl3(tanggal)));
            String tindakan = "";
            for (String[] t : baris("select paket_operasi.nm_perawatan from operasi inner join paket_operasi on paket_operasi.kode_paket=operasi.kode_paket " +
                    "where operasi.no_rawat=? and operasi.tgl_operasi=?", 1, noRawat, tanggal)) {
                tindakan = t[0] + ", " + tindakan;
            }
            if (tindakan.endsWith(", ")) tindakan = tindakan.substring(0, tindakan.length() - 2);
            p.put("tindakan", tindakan);
            try (PreparedStatement ps = kon().prepareStatement(
                    "select tgl_perawatan,jam_rawat,suhu_tubuh,tensi,nadi,respirasi,tinggi,berat,gcs,keluhan,pemeriksaan,alergi,rtl,penilaian from " + tabel +
                    " where no_rawat=? and concat(tgl_perawatan,' ',jam_rawat)<=? order by tgl_perawatan desc,jam_rawat desc limit 1")) {
                ps.setString(1, noRawat);
                ps.setString(2, tanggal);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        p.put("tgl_perawatan", rs.getDate("tgl_perawatan"));
                        p.put("jam_rawat", rs.getString("jam_rawat"));
                        p.put("alergi", rs.getString("alergi"));
                        p.put("keluhan", rs.getString("keluhan"));
                        p.put("pemeriksaan", rs.getString("pemeriksaan"));
                        p.put("penilaian", rs.getString("penilaian"));
                        p.put("rtl", rs.getString("rtl"));
                        p.put("suhu_tubuh", rs.getString("suhu_tubuh"));
                        p.put("tensi", rs.getString("tensi"));
                        p.put("tinggi", rs.getString("tinggi"));
                        p.put("berat", rs.getString("berat"));
                        p.put("nadi", rs.getString("nadi"));
                        p.put("respirasi", rs.getString("respirasi"));
                        p.put("gcs", rs.getString("gcs"));
                    }
                }
            }
            p.put("ruang", ralan ?
                cari("select poliklinik.nm_poli from poliklinik inner join reg_periksa on reg_periksa.kd_poli=poliklinik.kd_poli where reg_periksa.no_rawat=?", noRawat) :
                cari("select nm_bangsal from bangsal inner join kamar inner join kamar_inap on bangsal.kd_bangsal=kamar.kd_bangsal and kamar_inap.kd_kamar=kamar.kd_kamar where no_rawat=? order by tgl_masuk desc limit 1", noRawat));
            hasil.add(Dok.jasper("Laporan Operasi " + tgl3(tanggal) + " " + jamFile(tanggal.length() >= 16 ? tanggal.substring(11) : ""), isi("rptLaporanOperasi.jasper", p)));
        }
        return hasil;
    }

    // ---- Berkas digital perawatan (file di server web)
    private static List<Dok> berkasDigital(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        int i = 1;
        for (String[] s : baris("select b.lokasi_file,ifnull(m.nama,b.kode) from berkas_digital_perawatan b left join master_berkas_digital m on m.kode=b.kode " +
                "where b.no_rawat=? order by m.nama,b.lokasi_file", 2, noRawat)) {
            hasil.add(Dok.web("Berkas Digital " + (i++) + " " + s[1], urlWeb("berkasrawat", s[0])));
        }
        return hasil;
    }

    @SafeVarargs
    private static List<Dok> gabungDok(List<Dok>... daftar) {
        List<Dok> hasil = new ArrayList<>();
        for (List<Dok> d : daftar) hasil.addAll(d);
        return hasil;
    }

    // ---- Hasil scan berkas digital perawatan yang nama master berkasnya memenuhi kondisi (alias master: m)
    private static List<Dok> scan(String noRawat, String kondisi, String awalan) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        int i = 1;
        for (String[] s : baris("select b.lokasi_file,ifnull(m.nama,b.kode) from berkas_digital_perawatan b left join master_berkas_digital m on m.kode=b.kode " +
                "where b.no_rawat=? and (" + kondisi + ") order by m.nama,b.lokasi_file", 2, noRawat)) {
            hasil.add(Dok.web(awalan + " " + (i++) + " " + s[1], urlWeb("berkasrawat", s[0])));
        }
        return hasil;
    }

    // ---- Surat jaminan & bukti pelayanan rawat jalan / UGD (DlgReg, rptBuktiPelayananRalan)
    private static List<Dok> buktiPelayananRalan(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        hasil.add(Dok.jasper("Bukti Pelayanan", isiQuery("rptBuktiPelayananRalan.jasper", paramRS(),
            "select reg_periksa.no_reg,reg_periksa.no_rawat,reg_periksa.tgl_registrasi,reg_periksa.jam_reg,reg_periksa.kd_dokter,dokter.nm_dokter,reg_periksa.no_rkm_medis," +
            "pasien.nm_pasien,pasien.jk,concat(reg_periksa.umurdaftar,' ',reg_periksa.sttsumur)as umur,poliklinik.nm_poli,reg_periksa.p_jawab,reg_periksa.almt_pj," +
            "reg_periksa.hubunganpj,reg_periksa.biaya_reg,reg_periksa.stts_daftar,penjab.png_jawab,pasien.no_peserta,pasien.tgl_lahir " +
            "from reg_periksa inner join dokter on reg_periksa.kd_dokter=dokter.kd_dokter inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
            "inner join penjab on reg_periksa.kd_pj=penjab.kd_pj inner join poliklinik on reg_periksa.kd_poli=poliklinik.kd_poli where reg_periksa.no_rawat=?", noRawat)));
        return hasil;
    }

    // ---- Bukti pelayanan rawat inap (RITL): data kunjungan, kamar, DPJP, diagnosa & prosedur sebagai PDF
    private static List<Dok> buktiPelayananRanap(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        List<String[]> kunjungan = baris("select reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y'),pasien.no_peserta," +
            "concat(pasien.alamat,', ',ifnull(kelurahan.nm_kel,''),', ',ifnull(kecamatan.nm_kec,''),', ',ifnull(kabupaten.nm_kab,'')),penjab.png_jawab,dokter.nm_dokter," +
            "reg_periksa.p_jawab,reg_periksa.hubunganpj,ifnull((select no_sep from bridging_sep where bridging_sep.no_rawat=reg_periksa.no_rawat order by jnspelayanan,tglsep desc limit 1),'') " +
            "from reg_periksa inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis inner join penjab on reg_periksa.kd_pj=penjab.kd_pj " +
            "inner join dokter on reg_periksa.kd_dokter=dokter.kd_dokter left join kelurahan on pasien.kd_kel=kelurahan.kd_kel " +
            "left join kecamatan on pasien.kd_kec=kecamatan.kd_kec left join kabupaten on pasien.kd_kab=kabupaten.kd_kab where reg_periksa.no_rawat=?", 11, noRawat);
        if (kunjungan.isEmpty()) return hasil;
        String[] k = kunjungan.get(0);
        StringBuilder kamar = new StringBuilder();
        String masuk = "", keluar = "", caraPulang = "";
        for (String[] km : baris("select kamar_inap.tgl_masuk,kamar_inap.jam_masuk,kamar_inap.tgl_keluar,kamar_inap.jam_keluar,kamar_inap.stts_pulang," +
                "concat(kamar_inap.kd_kamar,' ',bangsal.nm_bangsal,' (',kamar.kelas,')') from kamar_inap inner join kamar on kamar_inap.kd_kamar=kamar.kd_kamar " +
                "inner join bangsal on kamar.kd_bangsal=bangsal.kd_bangsal where kamar_inap.no_rawat=? order by kamar_inap.tgl_masuk,kamar_inap.jam_masuk", 6, noRawat)) {
            if (masuk.isEmpty()) masuk = tgl3(km[0]) + " " + km[1];
            if (!km[2].isEmpty() && !km[2].startsWith("0000")) keluar = tgl3(km[2]) + " " + km[3];
            caraPulang = km[4];
            kamar.append(kamar.length() == 0 ? "" : "<br/>").append(h(km[5]));
        }
        StringBuilder dpjp = new StringBuilder(h(k[7]));
        for (String[] d : baris("select dokter.nm_dokter from dpjp_ranap inner join dokter on dpjp_ranap.kd_dokter=dokter.kd_dokter where dpjp_ranap.no_rawat=? and dokter.nm_dokter<>?", 1, noRawat, k[7])) {
            dpjp.append("<br/>").append(h(d[0]));
        }
        StringBuilder diagnosa = new StringBuilder();
        for (String[] d : baris("select diagnosa_pasien.kd_penyakit,penyakit.nm_penyakit from diagnosa_pasien inner join penyakit on diagnosa_pasien.kd_penyakit=penyakit.kd_penyakit " +
                "where diagnosa_pasien.no_rawat=? and diagnosa_pasien.status='Ranap' order by diagnosa_pasien.prioritas", 2, noRawat)) {
            diagnosa.append(diagnosa.length() == 0 ? "" : "<br/>").append(h(d[0])).append(" - ").append(h(d[1]));
        }
        StringBuilder prosedur = new StringBuilder();
        for (String[] d : baris("select prosedur_pasien.kode,icd9.deskripsi_panjang from prosedur_pasien inner join icd9 on prosedur_pasien.kode=icd9.kode " +
                "where prosedur_pasien.no_rawat=? and prosedur_pasien.status='Ranap' order by prosedur_pasien.prioritas", 2, noRawat)) {
            prosedur.append(prosedur.length() == 0 ? "" : "<br/>").append(h(d[0])).append(" - ").append(h(d[1]));
        }
        String id = "<table class='id'>" +
            baris2("No.Rawat", h(noRawat), "No.SEP", h(k[10])) +
            baris2("Nama Pasien", "<b>" + h(k[1]) + "</b> (" + h(k[2]) + ")", "No.RM", h(k[0])) +
            baris2("Tgl.Lahir", h(k[3]), "No.Kartu", h(k[4])) +
            baris2("Alamat", h(k[5]), "Cara Bayar", h(k[6])) + "</table>";
        String isi = "<table class='data'>" +
            "<tr><td style='width:25%'>Tanggal Masuk</td><td>" + h(masuk) + "</td></tr>" +
            "<tr><td>Tanggal Keluar</td><td>" + h(keluar) + "</td></tr>" +
            "<tr><td>Ruang / Kamar (Kelas)</td><td>" + kamar + "</td></tr>" +
            "<tr><td>Cara Pulang</td><td>" + h(caraPulang) + "</td></tr>" +
            "<tr><td>Dokter Penanggung Jawab</td><td>" + dpjp + "</td></tr>" +
            "<tr><td>Diagnosa (ICD-10)</td><td>" + diagnosa + "</td></tr>" +
            "<tr><td>Tindakan / Prosedur (ICD-9-CM)</td><td>" + prosedur + "</td></tr>" +
            "<tr><td>Penanggung Jawab Pasien</td><td>" + h(k[8]) + (k[9].isEmpty() ? "" : " (" + h(k[9]) + ")") + "</td></tr></table><br/><br/>" +
            "<table><tr><td style='width:50%;text-align:center'>Pasien / Keluarga</td><td style='text-align:center'>" + h(akses.getkabupatenrs()) + ", " + h(keluar.length() >= 10 ? keluar.substring(0, 10) : "") +
            "<br/>Petugas " + h(akses.getnamars()) + "</td></tr><tr><td style='height:60px'></td><td></td></tr>" +
            "<tr><td style='text-align:center'>( " + h(k[8].isEmpty() ? k[1] : k[8]) + " )</td><td style='text-align:center'>( ................................ )</td></tr></table>";
        hasil.add(Dok.pdf("Bukti Pelayanan", htmlKePdf("SURAT JAMINAN DAN BUKTI PELAYANAN RAWAT INAP", id, isi, false)));
        return hasil;
    }

    private static String baris2(String l1, String v1, String l2, String v2) {
        return "<tr><td style='width:15%'>" + l1 + "</td><td style='width:40%'>: " + v1 + "</td><td style='width:12%'>" + l2 + "</td><td>: " + v2 + "</td></tr>";
    }

    // ---- Surat permintaan rawat inap (DlgPermintaanRanap.BtnSuratPermintaan)
    private static List<Dok> permintaanRanap(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select reg_periksa.kd_dokter,dokter.nm_dokter,DATE_FORMAT(permintaan_ranap.tanggal,'%d-%m-%Y') from permintaan_ranap " +
                "inner join reg_periksa on permintaan_ranap.no_rawat=reg_periksa.no_rawat inner join dokter on reg_periksa.kd_dokter=dokter.kd_dokter " +
                "where permintaan_ranap.no_rawat=?", 3, noRawat)) {
            Map<String, Object> p = paramRS();
            p.put("finger", finger(s[1], s[0], s[2]));
            hasil.add(Dok.jasper("Surat Permintaan Rawat Inap", isiQuery("rptSuratPermintaanRawatInap.jasper", p,
                "select permintaan_ranap.no_rawat,reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,reg_periksa.umurdaftar,reg_periksa.sttsumur," +
                "pasien.no_tlp,penjab.png_jawab,poliklinik.nm_poli,dokter.nm_dokter,permintaan_ranap.tanggal,permintaan_ranap.kd_kamar,kamar.kd_bangsal," +
                "bangsal.nm_bangsal,kamar.trf_kamar,permintaan_ranap.diagnosa,permintaan_ranap.alasan,permintaan_ranap.catatan,reg_periksa.kd_dokter from permintaan_ranap " +
                "inner join reg_periksa on permintaan_ranap.no_rawat=reg_periksa.no_rawat inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis " +
                "inner join penjab on reg_periksa.kd_pj=penjab.kd_pj inner join dokter on reg_periksa.kd_dokter=dokter.kd_dokter " +
                "inner join poliklinik on reg_periksa.kd_poli=poliklinik.kd_poli inner join kamar on permintaan_ranap.kd_kamar=kamar.kd_kamar " +
                "inner join bangsal on kamar.kd_bangsal=bangsal.kd_bangsal where reg_periksa.no_rawat=?", noRawat)));
        }
        return hasil;
    }

    // ---- Laboratorium Patologi Anatomi per waktu periksa (DlgCariPeriksaLabPA, rptPeriksaLabPA)
    private static List<Dok> patologiAnatomi(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] w : baris("select distinct tgl_periksa,jam from detail_periksa_labpa where no_rawat=? order by tgl_periksa,jam", 2, noRawat)) {
            Map<String, Object> p = paramRS();
            List<String[]> kepala = baris("select reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.umur,ifnull(petugas.nama,''),DATE_FORMAT(periksa_lab.tgl_periksa,'%d-%m-%Y'),periksa_lab.nip," +
                "periksa_lab.dokter_perujuk,periksa_lab.kd_dokter,concat(pasien.alamat,', ',ifnull(kelurahan.nm_kel,''),', ',ifnull(kecamatan.nm_kec,''),', ',ifnull(kabupaten.nm_kab,''))," +
                "ifnull(dokter.nm_dokter,''),DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y') from periksa_lab inner join reg_periksa on periksa_lab.no_rawat=reg_periksa.no_rawat " +
                "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis left join petugas on periksa_lab.nip=petugas.nip left join dokter on periksa_lab.kd_dokter=dokter.kd_dokter " +
                "left join kelurahan on pasien.kd_kel=kelurahan.kd_kel left join kecamatan on pasien.kd_kec=kecamatan.kd_kec left join kabupaten on pasien.kd_kab=kabupaten.kd_kab " +
                "where periksa_lab.kategori='PA' and periksa_lab.no_rawat=? and periksa_lab.tgl_periksa=? and periksa_lab.jam=? limit 1", 12, noRawat, w[0], w[1]);
            if (kepala.isEmpty()) continue;
            String[] k = kepala.get(0);
            String[] kamar = kamarAtauPoli(noRawat);
            p.put("noperiksa", noRawat);
            p.put("norm", k[0]);
            p.put("namapasien", k[1]);
            p.put("jkel", k[2]);
            p.put("umur", k[3]);
            p.put("lahir", k[11]);
            p.put("pengirim", namaDokter(k[7]));
            p.put("tanggal", k[5]);
            p.put("penjab", k[10]);
            p.put("petugas", k[4]);
            p.put("jam", w[1]);
            p.put("alamat", k[9]);
            p.put("kamar", kamar[0]);
            p.put("namakamar", kamar[1]);
            p.put("finger", finger(k[10], k[8], k[5]));
            p.put("finger2", finger(k[4], k[6], k[5]));
            SEQUEL.queryu("delete from temporary_lab");
            int i = 0;
            for (String[] d : baris("select jns_perawatan_lab.nm_perawatan,detail_periksa_labpa.diagnosa_klinik,detail_periksa_labpa.makroskopik,detail_periksa_labpa.mikroskopik," +
                    "detail_periksa_labpa.kesimpulan,detail_periksa_labpa.kesan from detail_periksa_labpa inner join jns_perawatan_lab on detail_periksa_labpa.kd_jenis_prw=jns_perawatan_lab.kd_jenis_prw " +
                    "where detail_periksa_labpa.no_rawat=? and detail_periksa_labpa.tgl_periksa=? and detail_periksa_labpa.jam=?", 6, noRawat, w[0], w[1])) {
                simpanTemporary("temporary_lab", i++, null, d[0].replaceAll("'", ""), d[1].replaceAll("'", ""), d[2].replaceAll("'", ""),
                    d[3].replaceAll("'", ""), d[4].replaceAll("'", ""), d[5].replaceAll("'", ""));
            }
            String report = "rptPeriksaLabPA.jasper";
            for (String[] pm : baris("select noorder,DATE_FORMAT(tgl_permintaan,'%d-%m-%Y'),jam_permintaan from permintaan_labpa where no_rawat=? and tgl_hasil=? and jam_hasil=?", 3, noRawat, w[0], w[1])) {
                p.put("nopermintaan", pm[0]);
                p.put("tanggalpermintaan", pm[1]);
                p.put("jampermintaan", pm[2]);
                report = "rptPeriksaLabPermintaanPA.jasper";
            }
            hasil.add(Dok.jasper("Patologi Anatomi " + tgl3(w[0]) + " " + jamFile(w[1]), isi(report, p)));
        }
        return hasil;
    }

    // ---- Hasil pemeriksaan USG + varian, beserta gambar (RMHasilPemeriksaanUSG*)
    private static List<Dok> usg(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        daftar(RJ); // pastikan varian USG sudah dibaca
        Exception gagal = null;
        for (String[] v : USG_VARIAN) {
            // satu varian gagal (mis. kolom report tidak sama dengan tabel) tidak menggagalkan varian lain
            try {
                for (String[] s : baris("select x.kd_dokter,dokter.nm_dokter,x.tanggal from " + v[0] + " x inner join dokter on x.kd_dokter=dokter.kd_dokter where x.no_rawat=?", 3, noRawat)) {
                    Map<String, Object> p = paramRS();
                    p.put("finger", finger(s[1], s[0], tgl3(s[2])));
                    hasil.add(Dok.jasper("Hasil " + v[3], isiQuery(v[1], p,
                        "select reg_periksa.no_rawat,pasien.no_rkm_medis,pasien.nm_pasien,pasien.tgl_lahir,dokter.nm_dokter,x.* from reg_periksa " +
                        "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis inner join " + v[0] + " x on reg_periksa.no_rawat=x.no_rawat " +
                        "inner join dokter on x.kd_dokter=dokter.kd_dokter where x.no_rawat=?", noRawat)));
                }
            } catch (Exception e) {
                System.out.println("Notif Tarik Berkas " + v[3] + " : " + e);
                gagal = new Exception(v[3] + ": " + e.getMessage(), e);
            }
            try {
                int g = 1;
                for (String[] gb : baris("select photo from " + v[0] + "_gambar where no_rawat=?", 1, noRawat)) {
                    if (!gb[0].trim().isEmpty() && !gb[0].trim().equals("-")) hasil.add(Dok.web(v[3] + " Gambar " + (g++), urlWeb(v[2], gb[0])));
                }
            } catch (Exception e) {
                System.out.println("Notif Tarik Berkas gambar " + v[3] + " : " + e);
            }
        }
        if (hasil.isEmpty() && gagal != null) throw gagal;
        return hasil;
    }

    // ---- Surat kematian (DlgPasienMati.MnCetakSuratMati)
    private static List<Dok> suratKematian(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select pasien_mati.no_rkm_medis,pasien_mati.kd_dokter,dokter.nm_dokter,DATE_FORMAT(pasien_mati.tanggal,'%d-%m-%Y') from pasien_mati " +
                "inner join reg_periksa on reg_periksa.no_rkm_medis=pasien_mati.no_rkm_medis inner join dokter on pasien_mati.kd_dokter=dokter.kd_dokter " +
                "where reg_periksa.no_rawat=? and pasien_mati.tanggal>=reg_periksa.tgl_registrasi", 4, noRawat)) {
            Map<String, Object> p = paramRS();
            p.put("finger", finger(s[2], s[1], s[3]));
            hasil.add(Dok.jasper("Surat Kematian", isiQuery("rptSuratKematian.jasper", p,
                "select date_format(pasien_mati.tanggal,'%d-%m-%Y') as tanggal,pasien_mati.jam,pasien_mati.no_rkm_medis,pasien.nm_pasien," +
                "pasien.jk,pasien.tmp_lahir,pasien.tgl_lahir,pasien.gol_darah,pasien.stts_nikah,pasien.umur,pasien.alamat," +
                "pasien.agama,pasien_mati.keterangan,pasien_mati.temp_meninggal,pasien_mati.icd1,pasien_mati.icd2," +
                "pasien_mati.icd3,pasien_mati.icd4,pasien_mati.kd_dokter,dokter.nm_dokter " +
                "from pasien_mati inner join pasien on pasien_mati.no_rkm_medis=pasien.no_rkm_medis " +
                "inner join dokter on pasien_mati.kd_dokter=dokter.kd_dokter where pasien_mati.no_rkm_medis=?", s[0])));
        }
        return hasil;
    }

    // ---- Surat rujukan keluar: rujukan VClaim (BPJSRujukanKeluar.MnSuratRujukan) & rujukan RS (DlgRujuk.MnSuratRujukan)
    private static List<Dok> rujukanKeluar(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        for (String[] s : baris("select x.no_rujukan from bridging_rujukan_bpjs x inner join bridging_sep s on s.no_sep=x.no_sep where s.no_rawat=? order by x.tglRujukan", 1, noRawat)) {
            Map<String, Object> p = paramRS("select gambar.bpjs from gambar");
            p.put("norujuk", s[0]);
            hasil.add(Dok.jasper("Rujukan Keluar VClaim " + s[0], isi("rptBridgingRujukanBPJS.jasper", p)));
        }
        List<String[]> rujuk = baris("select rujuk.no_rujuk,rujuk.keterangan_diagnosa,rujuk.kd_dokter,dokter.nm_dokter,rujuk.tgl_rujuk from rujuk " +
            "inner join dokter on rujuk.kd_dokter=dokter.kd_dokter where rujuk.no_rawat=? order by rujuk.tgl_rujuk,rujuk.jam", 5, noRawat);
        if (rujuk.isEmpty()) return hasil;
        String terapi = "";
        for (String[] o : baris("select databarang.nama_brng from detail_pemberian_obat inner join databarang on detail_pemberian_obat.kode_brng=databarang.kode_brng " +
                "where detail_pemberian_obat.no_rawat=? group by databarang.nama_brng", 1, noRawat)) {
            terapi = terapi.isEmpty() ? o[0] : terapi + ", " + o[0];
        }
        String tindakan = "";
        String[][] cekTindakan = {{"rawat_inap_dr", "rawat inap"}, {"periksa_lab", "pemeriksaan laboratorium"},
            {"periksa_radiologi", "pemeriksaan radiologi"}, {"operasi", "operasi"}};
        for (String[] t : cekTindakan) {
            if (!cari("select count(no_rawat) from " + t[0] + " where no_rawat=?", noRawat).equals("0")) tindakan = tindakan.isEmpty() ? t[1] : tindakan + ", " + t[1];
        }
        for (String[] s : rujuk) {
            Map<String, Object> p = paramRS();
            p.put("html", "Demikianlah riwayat perawatan selama di " + akses.getnamars() + " dengan diagnosa akhir " + s[1] + ". Atas kerjasamanya kami ucapkan terima kasih");
            p.put("diagnosa", s[1]);
            p.put("tindakan", tindakan);
            p.put("terpi", terapi);
            p.put("no_rawat", noRawat);
            p.put("finger", finger(s[3], s[2], s[4]));
            hasil.add(Dok.jasper("Surat Rujukan " + s[0], isiQuery("rptSuratRujukan.jasper", p,
                "select rujuk.rujuk_ke,rujuk.no_rujuk,reg_periksa.no_rawat,pasien.alamat,dokter.nm_dokter," +
                "reg_periksa.no_rkm_medis,pasien.jk,pasien.keluarga,pasien.namakeluarga,pasien.tgl_lahir,pasien.nm_pasien," +
                "reg_periksa.almt_pj,pasien.umur,reg_periksa.tgl_registrasi,rujuk.tgl_rujuk from reg_periksa " +
                "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis inner join rujuk on reg_periksa.no_rawat=rujuk.no_rawat " +
                "inner join dokter on rujuk.kd_dokter=dokter.kd_dokter where reg_periksa.no_rawat=? and rujuk.no_rujuk=?", noRawat, s[0])));
        }
        return hasil;
    }

    // ---- CPPT dari pemeriksaan_ralan (+ pemeriksaan_ranap) sebagai PDF
    private static List<Dok> cppt(String noRawat, boolean ranap) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        String kolom = "tgl_perawatan,jam_rawat,ifnull((select nama from pegawai where nik=p.nip),p.nip),keluhan,pemeriksaan,suhu_tubuh,tensi,nadi,respirasi,spo2,gcs,kesadaran,tinggi,berat,alergi,penilaian,rtl,instruksi,evaluasi";
        String sql = "select 'Rawat Jalan/IGD'," + kolom + " from pemeriksaan_ralan p where p.no_rawat=?";
        if (ranap) sql = sql + " union all select 'Rawat Inap'," + kolom + " from pemeriksaan_ranap p where p.no_rawat=?";
        sql = "select * from (" + sql + ") c order by 2,3";
        List<String[]> data = ranap ? baris(sql, 20, noRawat, noRawat) : baris(sql, 20, noRawat);
        if (data.isEmpty()) return hasil;
        StringBuilder isi = new StringBuilder();
        isi.append("<table class='data'><tr><th style='width:11%'>Tanggal / PPA</th><th style='width:30%'>S / O</th><th style='width:20%'>Asesmen (A)</th>")
           .append("<th style='width:20%'>Plan (P) / Instruksi</th><th style='width:19%'>Evaluasi</th></tr>");
        for (String[] d : data) {
            StringBuilder ttv = new StringBuilder();
            tambahTtv(ttv, "Suhu", d[6], " C"); tambahTtv(ttv, "TD", d[7], " mmHg"); tambahTtv(ttv, "Nadi", d[8], "/mnt");
            tambahTtv(ttv, "RR", d[9], "/mnt"); tambahTtv(ttv, "SpO2", d[10], "%"); tambahTtv(ttv, "GCS", d[11], "");
            tambahTtv(ttv, "Kesadaran", d[12], ""); tambahTtv(ttv, "TB", d[13], " cm"); tambahTtv(ttv, "BB", d[14], " kg"); tambahTtv(ttv, "Alergi", d[15], "");
            isi.append("<tr><td>").append(h(tgl3(d[1]))).append("<br/>").append(h(d[2].length() >= 5 ? d[2].substring(0, 5) : d[2]))
               .append("<br/><b>").append(h(d[3])).append("</b><br/><i>").append(h(d[0])).append("</i></td>")
               .append("<td><b>S:</b> ").append(br(d[4])).append("<br/><b>O:</b> ").append(br(d[5]))
               .append(ttv.length() > 0 ? "<br/><span class='kecil'>" + ttv + "</span>" : "").append("</td>")
               .append("<td>").append(br(d[16])).append("</td>")
               .append("<td>").append(br(d[17])).append(d[18].trim().isEmpty() ? "" : "<br/><b>Instruksi:</b> " + br(d[18])).append("</td>")
               .append("<td>").append(br(d[19])).append("</td></tr>");
        }
        isi.append("</table>");
        hasil.add(Dok.pdf("CPPT", htmlKePdf("CATATAN PERKEMBANGAN PASIEN TERINTEGRASI (CPPT)", identitas(noRawat), isi.toString(), true)));
        return hasil;
    }

    private static void tambahTtv(StringBuilder b, String label, String nilai, String satuan) {
        if (nilai == null || nilai.trim().isEmpty() || nilai.trim().equals("-")) return;
        if (b.length() > 0) b.append(", ");
        b.append(h(label)).append(" ").append(h(nilai.trim())).append(h(satuan));
    }

    // ---- Rincian biaya dari nota billing yang sudah disimpan
    private static List<Dok> rincianBiaya(String noRawat) throws Exception {
        List<Dok> hasil = new ArrayList<>();
        List<String[]> data = baris("select no,nm_perawatan,pemisah,biaya,jumlah,tambahan,totalbiaya,status from billing where no_rawat=? order by noindex", 8, noRawat);
        if (data.isEmpty()) return hasil;
        DecimalFormat df = new DecimalFormat("#,##0.##", new DecimalFormatSymbols(new Locale("id", "ID")));
        // Baris identitas (status '-') di atas, lalu kelompok biaya. Baris subtotal tersimpan (Ttl..., Tagihan) tidak
        // selalu lengkap, jadi subtotal kelompok & total dihitung ulang dari baris item (potongan bernilai negatif).
        StringBuilder id = new StringBuilder("<table class='id'>");
        StringBuilder isi = new StringBuilder("<table class='nota'><tr class='kepala'><td style='width:20%'>Keterangan</td><td style='width:40%'>Item</td>")
            .append("<td class='angka' style='width:11%'>Biaya</td><td class='angka' style='width:6%'>Jml</td>")
            .append("<td class='angka' style='width:10%'>Tambahan</td><td class='angka' style='width:13%'>Total</td></tr>");
        double total = 0, sub = 0;
        String kelompok = "";
        boolean adaItem = false;
        for (String[] d : data) {
            String st = d[7], ket = d[0].trim(), item = d[1].trim();
            if (st.startsWith("Ttl") || st.equals("Tagihan")) continue;
            double tb = nilai(d[6]);
            boolean baris = tb != 0 || nilai(d[3]) != 0 || nilai(d[4]) != 0;
            if (st.equals("-") && !baris) {
                id.append("<tr><td style='width:20%'>").append(h(ket)).append("</td><td>").append(h(item.startsWith(":") ? item.substring(1).trim() : item)).append("</td></tr>");
                continue;
            }
            if (!ket.isEmpty() && !baris) {
                if (adaItem) isi.append(subtotal(df, kelompok, sub));
                kelompok = ket;
                sub = 0;
                adaItem = false;
                String sisa = item.startsWith(":") ? item.substring(1).trim() : item;
                isi.append("<tr class='kelompok'><td colspan='6'>").append(h(ket)).append(sisa.isEmpty() ? "" : " : " + h(sisa)).append("</td></tr>");
                continue;
            }
            if (!baris && kelompok.isEmpty()) {
                if (!item.isEmpty() && !item.equals(":")) id.append("<tr><td></td><td>").append(h(item.startsWith(":") ? item.substring(1).trim() : item)).append("</td></tr>");
                continue;
            }
            if (!baris) {
                if (!item.isEmpty() && !item.equals(":")) isi.append("<tr><td></td><td colspan='5'>").append(h(item)).append("</td></tr>");
                continue;
            }
            isi.append("<tr><td>").append(h(ket)).append("</td><td>").append(h(item.equals(":") ? "" : item)).append("</td>")
               .append("<td class='angka'>").append(angka(df, d[3])).append("</td>")
               .append("<td class='angka'>").append(angka(df, d[4])).append("</td>")
               .append("<td class='angka'>").append(angka(df, d[5])).append("</td>")
               .append("<td class='angka'>").append(angka(df, d[6])).append("</td></tr>");
            sub += tb;
            total += tb;
            adaItem = true;
        }
        if (adaItem) isi.append(subtotal(df, kelompok, sub));
        isi.append("<tr class='grand'><td colspan='5'>TOTAL BIAYA</td><td class='angka'>").append(df.format(total)).append("</td></tr></table>");
        id.append("</table>");
        hasil.add(Dok.pdf("Rincian Biaya", htmlKePdf("RINCIAN BIAYA PERAWATAN", id.toString(), isi.toString(), false)));
        return hasil;
    }

    private static String subtotal(DecimalFormat df, String kelompok, double sub) {
        return "<tr class='total'><td></td><td colspan='4'>Subtotal " + h(kelompok) + "</td><td class='angka'>" + df.format(sub) + "</td></tr>";
    }

    private static double nilai(String s) {
        try { return Double.parseDouble(s); } catch (Exception e) { return 0; }
    }

    private static String angka(DecimalFormat df, String nilai) {
        try {
            double v = Double.parseDouble(nilai);
            return v == 0 ? "" : df.format(v);
        } catch (Exception e) {
            return h(nilai);
        }
    }

    private static String identitas(String noRawat) throws Exception {
        List<String[]> d = baris("select reg_periksa.no_rawat,reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y'),penjab.png_jawab," +
            "ifnull((select no_sep from bridging_sep where bridging_sep.no_rawat=reg_periksa.no_rawat order by tglsep desc limit 1),'') " +
            "from reg_periksa inner join pasien on pasien.no_rkm_medis=reg_periksa.no_rkm_medis inner join penjab on penjab.kd_pj=reg_periksa.kd_pj where reg_periksa.no_rawat=?", 7, noRawat);
        if (d.isEmpty()) return "";
        String[] s = d.get(0);
        return "<table class='id'><tr><td style='width:15%'>No.Rawat</td><td style='width:35%'>: " + h(s[0]) + "</td><td style='width:15%'>No.RM</td><td>: " + h(s[1]) + "</td></tr>" +
            "<tr><td>Nama Pasien</td><td>: <b>" + h(s[2]) + "</b> (" + h(s[3]) + ")</td><td>Tgl.Lahir</td><td>: " + h(s[4]) + "</td></tr>" +
            "<tr><td>Cara Bayar</td><td>: " + h(s[5]) + "</td><td>No.SEP</td><td>: " + h(s[6]) + "</td></tr></table>";
    }

    private static String h(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String br(String s) { return h(s).replaceAll("\r\n|\r|\n", "<br/>"); }

    private static byte[] htmlKePdf(String judul, String identitas, String isi, boolean mendatar) throws Exception {
        String html = "<html><head><meta charset='UTF-8'/><style>" +
            "@page{size:A4" + (mendatar ? " landscape" : "") + ";margin:12mm 10mm 12mm 10mm;}" +
            "body{font-family:'Noto Sans',sans-serif;font-size:8pt;color:#222;}" +
            ".kop{text-align:center;border-bottom:2px solid #333;padding-bottom:4px;margin-bottom:6px;}" +
            ".kop .rs{font-size:12pt;font-weight:bold;} .judul{text-align:center;font-weight:bold;font-size:10.5pt;margin:6px 0;}" +
            "table{border-collapse:collapse;width:100%;} table.id td{padding:1px 3px;}" +
            "table.data th{background:#e8eef7;border:1px solid #888;padding:3px;} table.data td{border:1px solid #888;padding:3px;vertical-align:top;}" +
            "table.nota td{padding:1px 3px;} table.nota td.angka{text-align:right;} tr.kepala td{font-weight:bold;border-bottom:1px solid #555;background:#e8eef7;}" +
            "tr.kelompok td{font-weight:bold;padding-top:5px;} tr.total td{font-style:italic;border-top:1px dotted #999;}" +
            "tr.grand td{font-weight:bold;font-size:9.5pt;border-top:2px solid #333;padding-top:3px;}" +
            ".kecil{font-size:7.5pt;color:#444;}" +
            "</style></head><body><div class='kop'><div class='rs'>" + h(akses.getnamars()) + "</div><div>" + h(akses.getalamatrs()) + ", " +
            h(akses.getkabupatenrs()) + ", " + h(akses.getpropinsirs()) + "</div><div>" + h(akses.getkontakrs()) + " " + h(akses.getemailrs()) + "</div></div>" +
            "<div class='judul'>" + h(judul) + "</div>" + identitas + "<br/>" + isi + "</body></html>";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // font Noto Sans bawaan html2pdf di-embed: tampil sama di semua penampil PDF & huruf khusus terbaca
        com.itextpdf.html2pdf.ConverterProperties prop = new com.itextpdf.html2pdf.ConverterProperties();
        prop.setFontProvider(new com.itextpdf.html2pdf.resolver.font.DefaultFontProvider(false, true, false));
        com.itextpdf.html2pdf.HtmlConverter.convertToPdf(html, out, prop);
        return out.toByteArray();
    }

    // ===================================================================== keluaran

    /** Isi file dokumen: PDF (report/HTML) atau unduhan dari server web. */
    public static byte[] keBytes(Dok d) throws Exception {
        if (d.jp != null) return JasperExportManager.exportReportToPdf(d.jp);
        if (d.pdf != null) return d.pdf;
        return unduh(d.url);
    }

    public static byte[] unduh(String alamat) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(alamat.replace(" ", "%20")).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(30000);
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode() + " " + alamat);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    /** Gabungkan isi beberapa dokumen (PDF / gambar) menjadi satu PDF. Yang tidak bisa dibaca dilewati. */
    public static byte[] gabung(List<byte[]> isi, List<String> ext) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        com.itextpdf.kernel.pdf.PdfDocument tujuan = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfWriter(out));
        com.itextpdf.kernel.utils.PdfMerger merger = new com.itextpdf.kernel.utils.PdfMerger(tujuan);
        int halaman = 0;
        for (int i = 0; i < isi.size(); i++) {
            byte[] b = isi.get(i);
            try {
                if (!ext.get(i).equals("pdf")) b = gambarKePdf(b);
                com.itextpdf.kernel.pdf.PdfDocument sumber = new com.itextpdf.kernel.pdf.PdfDocument(
                    new com.itextpdf.kernel.pdf.PdfReader(new ByteArrayInputStream(b)));
                try {
                    merger.merge(sumber, 1, sumber.getNumberOfPages());
                    halaman += sumber.getNumberOfPages();
                } finally {
                    sumber.close();
                }
            } catch (Exception e) {
                System.out.println("Notif Tarik Berkas gabung : " + e);
            }
        }
        if (halaman == 0) {
            tujuan.addNewPage();
        }
        tujuan.close();
        return out.toByteArray();
    }

    private static byte[] gambarKePdf(byte[] gambar) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        com.itextpdf.kernel.pdf.PdfDocument pdf = new com.itextpdf.kernel.pdf.PdfDocument(new com.itextpdf.kernel.pdf.PdfWriter(out));
        com.itextpdf.layout.Document doc = new com.itextpdf.layout.Document(pdf, com.itextpdf.kernel.geom.PageSize.A4);
        doc.setMargins(20, 20, 20, 20);
        com.itextpdf.layout.element.Image img = new com.itextpdf.layout.element.Image(com.itextpdf.io.image.ImageDataFactory.create(gambar));
        img.setAutoScale(true);
        doc.add(img);
        doc.close();
        return out.toByteArray();
    }

    /** Nama file/folder aman untuk Windows & Linux. */
    public static String bersih(String s) {
        if (s == null) return "";
        String b = s.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", " ").replaceAll("\\s+", " ").trim();
        while (b.endsWith(".")) b = b.substring(0, b.length() - 1).trim();
        return b.length() > 120 ? b.substring(0, 120).trim() : b;
    }

    /** Nama folder bawaan: NAMA PASIEN - RM xxx - SEP xxx - RJ/RI tanggal. */
    public static String namaFolder(String nama, String noRm, String noSep, boolean ranap, String tanggal) {
        return namaFolder(nama, noRm, noSep, ranap ? RI : RJ, tanggal);
    }

    /** Nama folder bawaan: NAMA PASIEN - RM xxx - SEP xxx - RJ/UGD/RI tanggal. */
    public static String namaFolder(String nama, String noRm, String noSep, int jenis, String tanggal) {
        StringBuilder b = new StringBuilder(nama == null ? "" : nama.trim().toUpperCase(Locale.ROOT));
        b.append(" - RM ").append(noRm);
        if (noSep != null && !noSep.trim().isEmpty()) b.append(" - SEP ").append(noSep.trim());
        b.append(" - ").append(jenis == RI ? "RI " : (jenis == UGD ? "UGD " : "RJ ")).append(tgl3(tanggal));
        return bersih(b.toString());
    }

    /** Nama file dokumen: "NN Nama.ext". */
    public static String namaFile(int urut, Dok d) {
        return String.format("%02d %s.%s", urut, bersih(d.nama), d.ext);
    }

    public static File folderSementara() {
        File f = new File(System.getProperty("java.io.tmpdir"), "tarikberkasbpjs");
        f.mkdirs();
        return f;
    }
}
