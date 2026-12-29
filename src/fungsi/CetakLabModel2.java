package fungsi;

import java.awt.Desktop;
import java.awt.Dialog.ModalExclusionType;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.io.File;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JOptionPane;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.view.JasperViewer;

/**
 * RSPK: cetak hasil laboratorium PK Model 2, dan Model 3 (= Model 2 + Penanggung Jawab), dengan format cetakan LIS (grup pemeriksaan, tanda L/H, Note dari Saran,
 * Penanggung Jawab hanya di Model 3). Laporan: report/RSPKrptPeriksaLabModel2.jasper. Data langsung dikirim ke laporan, tidak
 * lewat temporary_lab, sehingga dua komputer yang mencetak bersamaan tidak saling menimpa.
 */
public final class CetakLabModel2 {

    private static final String LAPORAN = "RSPKrptPeriksaLabModel2";
    private static final String GRUP_LAIN = "PEMERIKSAAN LAIN";
    private static final DateTimeFormatter TGL = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter TGL_JAM = DateTimeFormatter.ofPattern("dd-MM-yyyy (HH:mm:ss)");

    /**
     * Grup pemeriksaan, disalin dari tabel kode LIS (lisypm). Format: grup|sub grup|nama template[=nama cetak];...
     * Urutan di sini = urutan cetak. Nama template dicocokkan tanpa membedakan huruf besar/kecil & spasi.
     */
    private static final String[] PETA = {
        "HEMATOLOGI|DARAH LENGKAP|Leukosit;Trombosit;Hemoglobin;Eritrosit;Eritosit=Eritrosit;Hematokrit;MCV;MCH;MCHC;RDW%",
        "HEMATOLOGI|DIFF COUNT|Basofil;Eosionfil=Eosinofil;Eosinofil;Neutrofil;Limfosit;Monosit",
        "HEMATOLOGI|HEMOSTASIS|Waktu Pendarahan / BT;Waktu Pembekuan / CT;APTT;APTT Automatic;Protombine Time;Prothrombin Time Automatic;INR Automatic/PT APTT=INR Automatic;INR Automatic",
        "HEMATOLOGI||LED;Golongan Darah;Malaria Mikroskopik;Hapusan Darah Tepi;Feritin;Retikulosit",
        "KIMIA DARAH|PROFIL LIPID|CHOLESTEROL=Cholesterol Total;TRIGLYCERIDES=Trigliserida;CHOL HDL DIRECT=Cholesterol HDL;HDL=Cholesterol HDL;Cholesterol LDL;LDL=Cholesterol LDL",
        "KIMIA DARAH|DIABETES|GLUCOSE=Glukosa Sewaktu;Glukosa Puasa;Gula Darah Puasa=Glukosa Puasa;Glukosa 2 Jam PP;Gula Darah 2 Jam pp=Glukosa 2 Jam PP;HbA1c",
        "KIMIA DARAH|FUNGSI GINJAL|CREATININE=Creatinin;UREA UV=Urea/Bun;URIC ACID=Uric Acid;EGFR;Elfg=Elfg (ckd-epi);Elfg (ckd-epi)",
        "KIMIA DARAH|FUNGSI LIVER|AST=SGOT;ALT=SGPT;Gamma GT;Bilirubin Total;Bilirubin Direct;Bilirubin Indirect;Cholinesterase;Alkaliphosphate;Alkali Phosphate",
        "KIMIA DARAH|PROTEIN|Protein Total;Albumin;Globulin",
        "KIMIA DARAH||HS Troponin;Serum Iron;TIBC;PSA;Kalsium Total;Calcium",
        "ELEKTROLIT||Kalium;Natrium;Chlorida;Clorida=Chlorida;iCa",
        "HORMON TIROID||FT3;T 3=T3;T4;T 4=T4;TSH;FT4",
        "IMUNO-SEROLOGI|HBV COMBO|Anti HBc;Anti Hbs;HbeAg;Anti Hbe",
        "IMUNO-SEROLOGI||HbsAg;Anti HBsAg / Rapid;Anti HBsAg/Elisa;Anti HBeAg ( Elisa);HBeAg / Elisa;Anti HIV;Anti HIV / Rapid;TPHA (Sipilis);VDRL;CD4;IGM anti HAV;"
            + "Malaria/ Rapid;Rheumatoid Factor;Anti ds-DNA;Anti-ds DNA;CEA (Carcinoembryonic Antigen);CEA;Test IGRA;Tes IGRA",
        "SEROLOGI|WIDAL|Salmonella Paratyphi O;S. Typi O;Salmonella Paratyphi H;S. Typi H;Salmonella Paratyphi AO;S. Paratyphi AO;Salmonella Paratyphi BO;S.Paratyphi BO;"
            + "Salmonella Paratyphi CO;S.Paratyphi CO;Salmonella Paratyphi AH;S. Paratyphi AH;Salmonella Paratyphi BH;S. Paratyphi BH;Salmonella Paratyphi CH;S. Paratyphi CH",
        "SEROLOGI||Tubex;Dengue NS1;IgG Dengue;IgM Dengue;IGG/IGM Anti Dengue;ANTI HCV;Anti HCV / Rapid;Anti HCV / Elisa;SYPHILIS;COMB TEST;HAV;Tes Kehamilan HCG;Anti HIV Stick 3 test;"
            + "TB IGG;TB IGM;Test TB / Rapid;Anti Hbs Titer;IgG campak// Measles IgG=IgG campak/ Measles IgG;Antibody Campak Biasa (Measles);Antibody Campak Jerman (Rubella);TORCH;"
            + "Swab Antigen SARS-COV-2;Test Swab Antigen (C);Test Swab Antigen (I);Rapid COVID-19 Antibodi;Test Covid-19 /Antibody",
        "MIKROBIOLOGI||BTA;Gen X-Perts;Kerokan KOH;Stool Culture",
        "STOOL ANALYSIS||Warna-Feses=Warna;Konsistensi-Feses=Konsistensi;Darah-Feses=Darah;Leukosit-Feses=Leukosit;Eritrosit-Feses=Eritrosit;Parasit-Feses=Parasit;Stool Analysis",
        "URINE LENGKAP|MAKROSKOPIK|Warna-Urine=Warna;Kekeruhan-Urine=Kekeruhan;Berat Jenis-Urine=Berat Jenis;Ph-Urine=Ph;Protein-Urine=Protein;Glukosa-Urine=Glukosa;Keton-Urine=Keton;"
            + "Bilirubin-Urine=Bilirubin;Urobilinogen-Urine=Urobilinogen;Albumin-Urine=Albumin;Nitrit-Urine=Nitrit;Blood-Urine=Blood;Leukosit-Urine=Leukosit",
        "URINE LENGKAP|MIKROSKOPIS|Epitel-Urine=Epitel;Silinder-Urine=Silinder;Leukosit-Mikroskopis-Urine=Leukosit;Eritrosit-Urine=Eritrosit;Bakteri-Urine=Bakteri;Kristal-Urine=Kristal;Lain-lain (Urine)",
        "URINALISA||PP Test;Pregnancy Test",
        "URINE DRUGS||Amphetamine Urine;Methampetamine Urine;Marijuana (THC) Urine;Cocaine Urine;Morphine Urine;Benzodiazepines urine;Narkoba 6P",
        "LOGAM||PB (Blood);Chromium;Chromium ( Cr )",
        "BANK DARAH||Crossmatch;Crossmacth=Crossmatch"
    };

    private static final Map<String, Item> ITEM = new HashMap<>();

    static {
        int urut = 0;
        for (int g = 0; g < PETA.length; g++) {
            String[] p = PETA[g].split("\\|", 3);
            for (String s : p[2].split(";")) {
                String[] n = s.split("=", 2);
                ITEM.put(kunci(n[0]), new Item(p[0], p[1], n[n.length - 1], urut++));
            }
        }
    }

    private static final class Item {
        final String grup, sub, nama;
        final int urut;

        Item(String grup, String sub, String nama, int urut) {
            this.grup = grup;
            this.sub = sub;
            this.nama = nama;
            this.urut = urut;
        }
    }

    /** Satu baris hasil: nama jenis pemeriksaan (tarif), nama item template, dan hasilnya. */
    public static final class Hasil {
        final String jenis, pemeriksaan, nilai, satuan, rujukan, keterangan;

        public Hasil(String jenis, String pemeriksaan, String nilai, String satuan, String rujukan, String keterangan) {
            this.jenis = teks(jenis);
            this.pemeriksaan = teks(pemeriksaan);
            this.nilai = teks(nilai).replace('`', '\'');
            this.satuan = teks(satuan);
            this.rujukan = teks(rujukan);
            this.keterangan = teks(keterangan);
        }
    }

    private CetakLabModel2() {
    }

    /** Cetak hasil yang sudah tersimpan. tanggal = yyyy-MM-dd. pdf = simpan & buka sebagai PDF. denganPJ = Model 3. */
    public static void cetak(String noRawat, String tanggal, String jam, boolean pdf, boolean denganPJ) {
        try {
            Map<String, Object> param = paramTersimpan(noRawat, tanggal, jam);
            if (param == null) {
                JOptionPane.showMessageDialog(null, "Maaf, data pemeriksaan laboratorium tidak ditemukan...!!!!");
                return;
            }
            param.put("tampilpj", denganPJ);
            tampilkan(isi(param, hasilTersimpan(noRawat, tanggal, jam)), pdf);
        } catch (Exception e) {
            gagal(e);
        }
    }

    /** Laporan hasil tersimpan tanpa ditampilkan (Tarik Berkas BPJS, kirim WA); null bila datanya tidak ada. */
    public static JasperPrint buat(String noRawat, String tanggal, String jam) throws Exception {
        Map<String, Object> param = paramTersimpan(noRawat, tanggal, jam);
        return param == null ? null : print(isi(param, hasilTersimpan(noRawat, tanggal, jam)));
    }

    /**
     * Buat PDF hasil tersimpan di report/namaFile. File lama dihapus dulu, sehingga bila gagal tidak ada PDF pasien lain
     * yang tertinggal dan ikut terkirim; pemanggil wajib berhenti bila method ini melempar exception.
     */
    public static File buatPdf(String noRawat, String tanggal, String jam, String namaFile) throws Exception {
        File f = new File("./report/" + namaFile);
        java.nio.file.Files.deleteIfExists(f.toPath());
        JasperPrint print = buat(noRawat, tanggal, jam);
        if (print == null) {
            throw new Exception("data pemeriksaan laboratorium tidak ditemukan");
        }
        JasperExportManager.exportReportToPdfFile(print, f.getPath());
        return f;
    }

    /** Cetak dari form input (hasil bisa belum tersimpan). param memakai nama yang sama dengan rptPeriksaLab*. tanggal = yyyy-MM-dd. */
    public static void cetakForm(Map<String, Object> param, String noRawat, String tanggal, String jam, String noOrder, List<Hasil> hasil, boolean denganPJ) {
        try {
            Map<String, Object> p = new HashMap<>(param);
            lengkapi(p, noRawat, tanggal, jam, noOrder);
            p.put("tampilpj", denganPJ);
            tampilkan(isi(p, hasil), false);
        } catch (Exception e) {
            gagal(e);
        }
    }

    private static void gagal(Exception e) {
        System.out.println("Notif CetakLabModel2 : " + e);
        JOptionPane.showMessageDialog(null, "Report Can't view because : " + e);
    }

    // ---------------------------------------------------------------- data

    static Map<String, Object> paramTersimpan(String noRawat, String tanggal, String jam) throws Exception {
        Map<String, Object> p = new HashMap<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y') as lahir,pasien.alamat,periksa_lab.nip,periksa_lab.kd_dokter,ifnull(pj.nm_dokter,'') as penjab,"
                + "ifnull(petugas.nama,'') as petugas,ifnull(perujuk.nm_dokter,'') as perujuk,ifnull(poliklinik.nm_poli,'') as poli,"
                + "(select concat(kamar_inap.kd_kamar,', ',bangsal.nm_bangsal) from kamar_inap inner join kamar on kamar_inap.kd_kamar=kamar.kd_kamar "
                + "inner join bangsal on kamar.kd_bangsal=bangsal.kd_bangsal where kamar_inap.no_rawat=periksa_lab.no_rawat "
                + "order by kamar_inap.tgl_masuk desc,kamar_inap.jam_masuk desc limit 1) as kamar,"
                + "(select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=periksa_lab.nip limit 1) as finger,"
                + "(select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=periksa_lab.kd_dokter limit 1) as fingerpj "
                + "from periksa_lab inner join reg_periksa on periksa_lab.no_rawat=reg_periksa.no_rawat "
                + "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis "
                + "left join petugas on periksa_lab.nip=petugas.nip left join dokter perujuk on periksa_lab.dokter_perujuk=perujuk.kd_dokter "
                + "left join dokter pj on periksa_lab.kd_dokter=pj.kd_dokter "
                + "left join poliklinik on reg_periksa.kd_poli=poliklinik.kd_poli "
                + "where periksa_lab.kategori='PK' and periksa_lab.no_rawat=? and periksa_lab.tgl_periksa=? and periksa_lab.jam=? limit 1")) {
            isiKunci(ps, noRawat, tanggal, jam);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                p.put("norm", rs.getString("no_rkm_medis"));
                p.put("namapasien", rs.getString("nm_pasien"));
                p.put("jkel", rs.getString("jk"));
                p.put("lahir", rs.getString("lahir"));
                p.put("alamat", rs.getString("alamat"));
                p.put("pengirim", rs.getString("perujuk"));
                p.put("petugas", rs.getString("petugas"));
                p.put("namakamar", teks(rs.getString("kamar")).isEmpty() ? rs.getString("poli") : rs.getString("kamar"));
                p.put("finger2", qr("lab", noRawat, tanggal, jam, rs.getString("nip"), rs.getString("petugas"), rs.getString("finger")));
                p.put("penjab", rs.getString("penjab"));
                p.put("finger", qr("labpj", noRawat, tanggal, jam, rs.getString("kd_dokter"), rs.getString("penjab"), rs.getString("fingerpj")));
            }
        }
        lengkapi(p, noRawat, tanggal, jam, "");
        return p;
    }

    /**
     * Isi QR tanda tangan: alamat verifyPDF (jenis "lab" = petugas, "labpj" = dokter penanggung jawab; isi
     * no_rawat|tanggal|jam|kode). Tanpa QRVERIFYKEY token bisa dipalsukan dan ditolak server, jadi dipakai teks lama.
     */
    static String qr(String jenis, String noRawat, String tanggal, String jam, String kode, String nama, String finger) {
        kode = teks(kode);
        String teksLama = "Dikeluarkan di " + akses.getnamars() + ", Kabupaten/Kota " + akses.getkabupatenrs()
                + "\nDitandatangani secara elektronik oleh " + teks(nama) + "\nID " + (teks(finger).isEmpty() ? kode : teks(finger))
                + "\n" + LocalDate.parse(tanggal).format(TGL);
        if (!TokenVerifikasi.adaKunci() || kode.isEmpty()) {
            return teksLama;
        }
        String url = TokenVerifikasi.url(jenis, noRawat + "|" + tanggal + "|" + (jam.length() < 8 ? "0" + jam : jam) + "|" + kode);
        return url.contains("?id=2.") ? url : teksLama;
    }

    static List<Hasil> hasilTersimpan(String noRawat, String tanggal, String jam) throws Exception {
        List<Hasil> hasil = new ArrayList<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select jns_perawatan_lab.nm_perawatan,template_laboratorium.Pemeriksaan,detail_periksa_lab.nilai,template_laboratorium.satuan,"
                + "detail_periksa_lab.nilai_rujukan,detail_periksa_lab.keterangan from periksa_lab "
                + "inner join jns_perawatan_lab on periksa_lab.kd_jenis_prw=jns_perawatan_lab.kd_jenis_prw "
                + "left join (detail_periksa_lab inner join template_laboratorium on detail_periksa_lab.id_template=template_laboratorium.id_template) "
                + "on detail_periksa_lab.no_rawat=periksa_lab.no_rawat and detail_periksa_lab.kd_jenis_prw=periksa_lab.kd_jenis_prw "
                + "and detail_periksa_lab.tgl_periksa=periksa_lab.tgl_periksa and detail_periksa_lab.jam=periksa_lab.jam "
                + "where periksa_lab.kategori='PK' and periksa_lab.no_rawat=? and periksa_lab.tgl_periksa=? and periksa_lab.jam=? "
                + "order by jns_perawatan_lab.nm_perawatan,template_laboratorium.urut")) {
            isiKunci(ps, noRawat, tanggal, jam);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hasil.add(new Hasil(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6)));
                }
            }
        }
        return hasil;
    }

    /** Nomor lab, waktu permintaan, klinis, response time, umur dan Note (Saran dari menu Kesan & Saran). */
    private static void lengkapi(Map<String, Object> p, String noRawat, String tanggal, String jam, String noOrder) throws Exception {
        Connection c = koneksiDB.condb();
        LocalDateTime validasi = LocalDateTime.parse(tanggal + "T" + (jam.length() < 8 ? "0" + jam : jam));
        p.put("nolab", "-");
        p.put("permintaan", "-");
        p.put("respon", "-");
        p.put("klinis", "");
        p.put("validasi", validasi.format(TGL_JAM));
        try (PreparedStatement ps = c.prepareStatement("select noorder,concat(tgl_permintaan,'T',jam_permintaan),diagnosa_klinis from permintaan_lab where "
                + (noOrder.isEmpty() ? "no_rawat=? and tgl_hasil=? and jam_hasil=? order by noorder limit 1" : "noorder=?"))) {
            if (noOrder.isEmpty()) {
                isiKunci(ps, noRawat, tanggal, jam);
            } else {
                ps.setString(1, noOrder);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    p.put("nolab", nomorLab(rs.getString(1)));
                    p.put("klinis", teks(rs.getString(3)));
                    LocalDateTime minta = LocalDateTime.parse(rs.getString(2));
                    p.put("permintaan", minta.format(TGL_JAM));
                    p.put("respon", lama(minta, validasi));
                }
            }
        }
        String saran = "";
        try (PreparedStatement ps = c.prepareStatement("select saran from saran_kesan_lab where no_rawat=? and tgl_periksa=? and jam=?")) {
            isiKunci(ps, noRawat, tanggal, jam);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    saran = teks(rs.getString(1));
                }
            }
        }
        p.put("note", saran.equals("-") ? "" : saran);
        p.put("tgllahir", umur(teks(p.get("lahir")), validasi.toLocalDate()));
        p.put("jeniskelamin", teks(p.get("jkel")).toUpperCase().startsWith("P") ? "Perempuan" : "Laki-laki");
        p.put("tglcetak", new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()));
    }

    private static void isiKunci(PreparedStatement ps, String noRawat, String tanggal, String jam) throws Exception {
        ps.setString(1, noRawat);
        ps.setString(2, tanggal);
        ps.setString(3, jam);
    }

    /** PK202612280012 -> 2612280012, sama dengan nomor di cetakan LIS. */
    static String nomorLab(String noOrder) {
        return teks(noOrder).replaceFirst("^[A-Za-z]+20(\\d{10})$", "$1");
    }

    static String lama(LocalDateTime dari, LocalDateTime sampai) {
        long d = Duration.between(dari, sampai).getSeconds();
        return d < 0 ? "-" : String.format("%02d:%02d:%02d", d / 3600, d % 3600 / 60, d % 60);
    }

    static String umur(String lahir, LocalDate pada) {
        try {
            Period u = Period.between(LocalDate.parse(lahir, TGL), pada);
            return u.isNegative() ? lahir : lahir + " (" + (u.getYears() > 0 ? u.getYears() + " Th " : "")
                    + (u.toTotalMonths() > 0 ? u.getMonths() + " Bl " : "") + u.getDays() + " Hr)";
        } catch (Exception e) {
            return lahir;
        }
    }

    // ---------------------------------------------------------------- susun baris

    /** Pasangkan parameter dengan baris yang sudah dikelompokkan & diurutkan. */
    static Object[] isi(Map<String, Object> param, List<Hasil> hasil) {
        List<Object[]> urut = new ArrayList<>();
        int no = 0;
        for (Hasil h : hasil) {
            Item it = ITEM.get(kunci(h.pemeriksaan.isEmpty() ? h.jenis : h.pemeriksaan));
            Map<String, Object> b = new HashMap<>();
            String nama = h.pemeriksaan.isEmpty() ? h.jenis : h.pemeriksaan;
            b.put("grup", it == null ? GRUP_LAIN : it.grup);
            b.put("sub", it != null ? it.sub : kunci(nama).equals(kunci(h.jenis)) ? "" : h.jenis);
            b.put("nama", it == null ? nama : it.nama);
            b.put("nilai", h.nilai);
            b.put("tanda", tanda(h.nilai, h.rujukan, h.keterangan));
            b.put("rujukan", h.rujukan);
            b.put("satuan", h.satuan);
            urut.add(new Object[]{it == null ? 100000 + no : it.urut, no++, b});
        }
        urut.sort((x, y) -> !x[0].equals(y[0]) ? Integer.compare((Integer) x[0], (Integer) y[0]) : Integer.compare((Integer) x[1], (Integer) y[1]));
        List<Map<String, ?>> baris = new ArrayList<>();
        for (Object[] o : urut) {
            @SuppressWarnings("unchecked")
            Map<String, Object> b = (Map<String, Object>) o[2];
            baris.add(b);
        }
        return new Object[]{param, baris};
    }

    // ---------------------------------------------------------------- tanda L/H

    private static final String ANGKA = "(\\d+(?:[.,]\\d+)*)";
    private static final Pattern RENTANG = Pattern.compile("^" + ANGKA + "\\s*(?:-|\u2013|sampai|s/d|s\\.d\\.?)\\s*" + ANGKA + "$");
    private static final Pattern BATAS = Pattern.compile("^(<=|>=|<|>|\u2264|\u2265)\\s*" + ANGKA + "$");

    /**
     * L/H/# yang diisi petugas di keterangan dipakai apa adanya; selain itu dihitung dari nilai rujukan yang tersimpan
     * bersama hasil. Bila nilai atau rujukan bukan angka yang jelas, tanda dikosongkan (tidak menebak).
     */
    static String tanda(String nilai, String rujukan, String keterangan) {
        String k = teks(keterangan).toUpperCase(Locale.ROOT);
        if (k.equals("L") || k.equals("H") || k.equals("#")) {
            return k;
        }
        String n = teks(nilai);
        String r = teks(rujukan).toLowerCase(Locale.ROOT);
        if (!n.matches(ANGKA)) {
            return "";
        }
        Matcher m = RENTANG.matcher(r);
        if (m.matches()) {
            // 1.005-1.030 (berat jenis) = desimal; 5.000-10.000 (leukosit) = ribuan
            boolean desimal = m.group(1).matches("1[.,]0\\d\\d") && m.group(2).matches("1[.,]0\\d\\d");
            BigDecimal a = angka(m.group(1), desimal), b = angka(m.group(2), desimal), x = angka(n, desimal);
            if (a == null || b == null || x == null || a.compareTo(b) > 0 || skalaBeda(n, x, b, desimal)) {
                return "";
            }
            return x.compareTo(a) < 0 ? "L" : x.compareTo(b) > 0 ? "H" : "";
        }
        m = BATAS.matcher(r);
        if (m.matches()) {
            BigDecimal b = angka(m.group(2), false), x = angka(n, false);
            if (b == null || x == null || skalaBeda(n, x, b, false)) {
                return "";
            }
            int c = x.compareTo(b);
            switch (m.group(1)) {
                case "<":
                    return c >= 0 ? "H" : "";
                case "<=":
                case "\u2264":
                    return c > 0 ? "H" : "";
                case ">":
                    return c <= 0 ? "L" : "";
                default:
                    return c < 0 ? "L" : "";
            }
        }
        return "";
    }

    /** true bila satuan penulisan nilai dan rujukan tampak beda (7.5 vs 5.000-10.000, 250.000 vs 150-450). */
    private static boolean skalaBeda(String nilai, BigDecimal x, BigDecimal batas, boolean desimal) {
        if (desimal) {
            return false;
        }
        BigDecimal seribu = BigDecimal.valueOf(1000);
        boolean ribuan = ribuan(nilai);
        boolean pecahan = !ribuan && nilai.matches(".*[.,].*");
        return batas.compareTo(seribu) >= 0 ? pecahan && x.compareTo(seribu) < 0 : ribuan;
    }

    private static boolean ribuan(String s) {
        return s.matches("[1-9]\\d{0,2}(\\.\\d{3})+") || s.matches("[1-9]\\d{0,2}(,\\d{3})+");
    }

    private static BigDecimal angka(String s, boolean desimal) {
        if (!desimal && ribuan(s)) {
            return new BigDecimal(s.replaceAll("[.,]", ""));
        }
        String t = s.replace(',', '.');
        return t.indexOf('.') != t.lastIndexOf('.') ? null : new BigDecimal(t);
    }

    // ---------------------------------------------------------------- tampil

    @SuppressWarnings("unchecked")
    static JasperPrint print(Object[] data) throws Exception {
        Map<String, Object> param = new HashMap<>((Map<String, Object>) data[0]);
        // Kop surat resmi (logo + teks Cambria) berupa gambar: sama di Windows, Ubuntu dan PDF
        param.put("kop", CetakLabModel2.class.getResourceAsStream("/picture/RSPKkopSurat.png"));
        return JasperFillManager.fillReport("./report/" + LAPORAN + ".jasper", param,
                new JRMapCollectionDataSource((Collection<Map<String, ?>>) data[1]));
    }

    private static void tampilkan(Object[] data, boolean pdf) throws Exception {
        JasperPrint print = print(data);
        if (pdf) {
            File f = new File("./report/" + LAPORAN.replace("Model2", Boolean.TRUE.equals(((Map<?, ?>) data[0]).get("tampilpj")) ? "Model3" : "Model2") + ".pdf");
            JasperExportManager.exportReportToPdfFile(print, f.getPath());
            Desktop.getDesktop().open(f);
            return;
        }
        JasperViewer viewer = new JasperViewer(print, false);
        viewer.setTitle("::[ Pemeriksaan Laboratorium ]::");
        Dimension layar = Toolkit.getDefaultToolkit().getScreenSize();
        viewer.setSize(layar.width - 50, layar.height - 50);
        viewer.setModalExclusionType(ModalExclusionType.TOOLKIT_EXCLUDE);
        viewer.setLocationRelativeTo(null);
        viewer.setVisible(true);
    }

    private static String teks(Object o) {
        return o == null ? "" : o.toString().trim();
    }

    private static String kunci(String s) {
        return teks(s).toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }
}
