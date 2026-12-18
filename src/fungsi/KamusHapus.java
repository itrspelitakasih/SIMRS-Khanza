package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * RSPK: menerjemahkan perintah DELETE menjadi kalimat untuk laporan penghapusan Telegram ({@link TelegramHapus}).
 * Contoh: tabel detail_pemberian_obat, kondisi no_rawat='..' and kode_brng='B000001441' and tgl_perawatan='2026-12-18'
 * and jam='15:43:12' menjadi "Pemberian obat/BHP : No.Rawat 2026/12/18/000070, Obat B000001441 PARACETAMOL 500 MG,
 * Waktu 18-12-2026 15:43:12". Nama pasien sengaja tidak dicari (laporan tanpa nama pasien).
 */
final class KamusHapus {
    private KamusHapus() {}

    private static final Map<String,String> TABEL = new HashMap<>();
    private static final Map<String,String> KOLOM = new HashMap<>();
    /** kolom -> query nama (satu parameter); beberapa query dipisah "|" dicoba berurutan. */
    private static final Map<String,String> CARI = new HashMap<>();
    private static final Pattern POLA_SYARAT = Pattern.compile(
            "`?(?:[a-z0-9_]+`?\\.`?)?([a-z0-9_]+)`?\\s*(=|<>|!=|>=|<=|>|<|\\s+like\\s+)\\s*('(?:[^'\\\\]|''|\\\\.)*'|[-0-9.]+)",
            Pattern.CASE_INSENSITIVE);

    private static void t(String nama, String... tabel) {
        for (String x : tabel) {
            TABEL.put(x, nama);
        }
    }

    static {
        // registrasi & pasien
        t("Registrasi / kunjungan pasien", "reg_periksa");
        t("Data pasien", "pasien");
        t("Data TNI pasien", "pasien_tni");
        t("Data POLRI pasien", "pasien_polri");
        t("Booking registrasi", "booking_registrasi");
        t("Rujukan masuk", "rujuk_masuk");
        t("Rujukan keluar", "rujuk");
        t("Rujukan internal poli", "rujukan_internal_poli");
        t("Mutasi berkas rekam medis", "mutasi_berkas");
        t("SEP BPJS", "bridging_sep");
        t("Pendaftaran PCare", "pcare_pendaftaran");
        // tindakan
        t("Tindakan dokter rawat jalan", "rawat_jl_dr");
        t("Tindakan perawat rawat jalan", "rawat_jl_pr");
        t("Tindakan dokter & perawat rawat jalan", "rawat_jl_drpr");
        t("Tindakan dokter rawat inap", "rawat_inap_dr");
        t("Tindakan perawat rawat inap", "rawat_inap_pr");
        t("Tindakan dokter & perawat rawat inap", "rawat_inap_drpr");
        t("Pemeriksaan / SOAP rawat jalan", "pemeriksaan_ralan");
        t("Pemeriksaan / SOAP rawat inap", "pemeriksaan_ranap");
        t("Catatan perawatan", "catatan_perawatan");
        t("Diagnosa pasien", "diagnosa_pasien");
        t("Prosedur / tindakan ICD-9", "prosedur_pasien");
        t("Operasi", "operasi");
        t("Laporan operasi", "laporan_operasi");
        t("Booking operasi", "booking_operasi");
        t("Obat/BHP operasi", "beri_obat_operasi");
        t("Hemodialisa", "hemodialisa");
        t("DPJP rawat inap", "dpjp_ranap");
        t("Kamar inap", "kamar_inap");
        t("Rawat gabung ibu & bayi", "ranap_gabung");
        t("Pemberian diet", "detail_beri_diet");
        // lab & radiologi
        t("Pemeriksaan lab", "periksa_lab");
        t("Detail hasil lab", "detail_periksa_lab");
        t("Saran & kesan lab", "saran_kesan_lab");
        t("Permintaan lab", "permintaan_lab");
        t("Item permintaan lab", "permintaan_pemeriksaan_lab", "permintaan_detail_permintaan_lab");
        t("Pemeriksaan radiologi", "periksa_radiologi");
        t("Hasil / bacaan radiologi", "hasil_radiologi");
        t("Gambar radiologi", "gambar_radiologi");
        t("BHP radiologi", "beri_bhp_radiologi");
        t("Permintaan radiologi", "permintaan_radiologi");
        t("Item permintaan radiologi", "permintaan_pemeriksaan_radiologi");
        // obat
        t("Pemberian obat/BHP", "detail_pemberian_obat");
        t("Aturan pakai obat", "aturan_pakai");
        t("Resep obat", "resep_obat");
        t("Item resep dokter", "resep_dokter");
        t("Resep racikan dokter", "resep_dokter_racikan");
        t("Item resep racikan dokter", "resep_dokter_racikan_detail");
        t("Obat racikan", "obat_racikan");
        t("Detail obat racikan", "detail_obat_racikan");
        t("Resep pulang", "resep_pulang");
        t("Retur obat pasien", "returpasien");
        t("Stok obat pasien (ranap)", "stok_obat_pasien");
        t("Permintaan stok obat pasien", "permintaan_stok_obat_pasien");
        t("Bukti penyerahan resep", "bukti_penyerahan_resep_obat");
        t("Penjualan obat bebas", "penjualan", "detailjual");
        t("Tagihan obat langsung", "tagihan_obat_langsung");
        t("Mutasi barang antar depo", "mutasibarang");
        t("Mapping obat SatuSehat", "satu_sehat_mapping_obat");
        // billing & keuangan
        t("Billing / nota pasien", "billing");
        t("Nota rawat jalan", "nota_jalan");
        t("Detail nota rawat jalan", "detail_nota_jalan");
        t("Nota rawat inap", "nota_inap");
        t("Detail nota rawat inap", "detail_nota_inap");
        t("Piutang pasien", "piutang_pasien");
        t("Detail piutang pasien", "detail_piutang_pasien");
        t("Penagihan piutang", "detail_penagihan_piutang");
        t("Tambahan biaya", "tambahan_biaya");
        t("Potongan / pengurangan biaya", "pengurangan_biaya");
        t("Deposit pasien", "deposit");
        t("Klaim BPJS (RVP)", "rvp_klaim_bpjs");
        t("Tagihan pembayaran bank", "tagihan_sadewa", "tagihan_briva", "tagihan_mandiri", "tagihan_bpd_jateng", "tagihan_bpd_papua", "tagihan_bpd_jabar");
        t("Pembayaran jasa lab", "bayar_detail_periksa_lab", "bayar_detail_periksa_lab_perujuk");
        // master
        t("Master tarif tindakan rawat jalan", "jns_perawatan");
        t("Master tarif tindakan rawat inap", "jns_perawatan_inap");
        t("Master tarif lab", "jns_perawatan_lab");
        t("Master tarif radiologi", "jns_perawatan_radiologi");
        t("Master kamar", "kamar");
        t("Master obat/barang", "databarang");
        t("Jadwal dokter", "jadwal");
        t("Master triase", "master_triase_pemeriksaan");

        String[][] kolom = {
            {"no_rawat", "No.Rawat"}, {"no_rkm_medis", "No.RM"}, {"kode_brng", "Obat/barang"},
            {"kd_jenis_prw", "Tindakan"}, {"kd_dokter", "Dokter"}, {"nip", "Petugas"}, {"kd_poli", "Poli"},
            {"kd_pj", "Jenis bayar"}, {"kd_penyakit", "Diagnosa"}, {"kode", "Kode"}, {"kd_kamar", "Kamar"},
            {"kd_bangsal", "Lokasi"}, {"id_template", "Item"}, {"no_resep", "No.Resep"}, {"noorder", "No.Order"},
            {"no_permintaan", "No.Permintaan"}, {"no_sep", "No.SEP"}, {"no_nota", "No.Nota"}, {"nota_piutang", "No.Nota"},
            {"no_batch", "No.Batch"}, {"no_faktur", "No.Faktur"}, {"status", "Status"}, {"stts", "Status"},
            {"no_racik", "No.Racik"}, {"nama_biaya", "Biaya"}, {"nama_pengurangan", "Potongan"},
            {"no_rujuk", "No.Rujukan"}, {"no_rujukan", "No.Rujukan"}, {"nik", "NIK pegawai"}, {"hari_kerja", "Hari"},
            {"tgl_perawatan", "Tanggal"}, {"tgl_periksa", "Tanggal"}, {"tanggal", "Tanggal"}, {"tgl_registrasi", "Tanggal"},
            {"tgl_masuk", "Tanggal masuk"}, {"tgl_peresepan", "Tanggal resep"}, {"tgl_bayar", "Tanggal bayar"},
            {"tgl_piutang", "Tanggal"}, {"tgl_operasi", "Tanggal operasi"}, {"tgl_booking", "Tanggal booking"},
            {"jam", "Jam"}, {"jam_rawat", "Jam"}, {"jam_periksa", "Jam"}, {"jam_masuk", "Jam masuk"},
            {"jam_reg", "Jam"}, {"jam_peresepan", "Jam resep"}, {"jam_mulai", "Jam mulai"}
        };
        for (String[] k : kolom) {
            KOLOM.put(k[0], k[1]);
        }
        CARI.put("kode_brng", "select nama_brng from databarang where kode_brng=?");
        CARI.put("kd_jenis_prw", "select nm_perawatan from jns_perawatan where kd_jenis_prw=?"
                + "|select nm_perawatan from jns_perawatan_inap where kd_jenis_prw=?"
                + "|select nm_perawatan from jns_perawatan_lab where kd_jenis_prw=?"
                + "|select nm_perawatan from jns_perawatan_radiologi where kd_jenis_prw=?");
        CARI.put("kd_dokter", "select nm_dokter from dokter where kd_dokter=?");
        CARI.put("nip", "select nama from petugas where nip=?|select nm_dokter from dokter where kd_dokter=?|select nama from pegawai where nik=?");
        CARI.put("nik", "select nama from pegawai where nik=?");
        CARI.put("kd_poli", "select nm_poli from poliklinik where kd_poli=?");
        CARI.put("kd_pj", "select png_jawab from penjab where kd_pj=?");
        CARI.put("kd_penyakit", "select nm_penyakit from penyakit where kd_penyakit=?");
        CARI.put("kd_kamar", "select b.nm_bangsal from kamar k inner join bangsal b on b.kd_bangsal=k.kd_bangsal where k.kd_kamar=?");
        CARI.put("kd_bangsal", "select nm_bangsal from bangsal where kd_bangsal=?");
        CARI.put("id_template", "select Pemeriksaan from template_laboratorium where id_template=?");
    }

    /** Nama tabel dalam bahasa biasa; tabel yang belum dikenal: garis bawah jadi spasi. */
    static String namaTabel(String tabel) {
        String n = TABEL.get(tabel);
        if (n != null) {
            return n;
        }
        String s = tabel.replace('_', ' ').trim();
        return s.isEmpty() ? tabel : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * Kalimat satu penghapusan. db boleh null (nama barang/tindakan/dokter tidak dicari);
     * cache menyimpan hasil pencarian nama selama satu putaran kirim.
     */
    static String kalimat(String tabel, String kondisi, Connection db, Map<String,String> cache) {
        String judul = namaTabel(tabel);
        if (kondisi == null || kondisi.startsWith("(semua baris)")) {
            return judul + " : SEMUA DATA";
        }
        List<String> bagian = new ArrayList<>();
        Matcher m = POLA_SYARAT.matcher(kondisi);
        int ketemu = 0;
        String tanggal = null;
        int posTanggal = -1;
        while (m.find()) {
            ketemu++;
            String kolom = m.group(1).toLowerCase();
            String op = m.group(2).trim().toLowerCase();
            String nilai = m.group(3);
            if (nilai.startsWith("'")) {
                nilai = nilai.substring(1, nilai.length() - 1).replace("''", "'");
            }
            if (nilai.trim().isEmpty()) {
                continue; // mis. no_batch='' : tidak memberi informasi
            }
            String label = KOLOM.get(kolom);
            if (label == null) {
                label = kolom.replace('_', ' ');
            }
            String tampil = tglIndonesia(nilai);
            if (label.startsWith("Jam") && tanggal != null && posTanggal == bagian.size() - 1 && op.equals("=")) {
                // gabungkan tanggal & jam menjadi satu: "Waktu 18-12-2026 15:43:12"
                bagian.set(posTanggal, "Waktu " + tanggal + " " + tampil);
                tanggal = null;
                continue;
            }
            if (label.startsWith("Tanggal") && op.equals("=")) {
                tanggal = tampil;
                posTanggal = bagian.size();
            }
            String nama = op.equals("=") ? cariNama(kolom, nilai, db, cache) : "";
            String opTeks = op.equals("=") ? "" : (op.equals("like") ? " mirip" : " " + op);
            bagian.add(label + opTeks + " " + tampil + (nama.isEmpty() ? "" : " " + nama));
        }
        if (ketemu == 0) {
            return judul + " : " + kondisi;
        }
        return judul + (bagian.isEmpty() ? "" : " : " + String.join(", ", bagian));
    }

    /** 2026-12-18 -> 18-12-2026; nilai lain apa adanya. */
    private static String tglIndonesia(String v) {
        if (v.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return v.substring(8, 10) + "-" + v.substring(5, 7) + "-" + v.substring(0, 4);
        }
        if (v.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")) {
            return v.substring(8, 10) + "-" + v.substring(5, 7) + "-" + v.substring(0, 4) + v.substring(10);
        }
        return v;
    }

    private static String cariNama(String kolom, String nilai, Connection db, Map<String,String> cache) {
        String q = CARI.get(kolom);
        if (q == null || db == null) {
            return "";
        }
        String kunci = kolom + "|" + nilai;
        String ada = cache.get(kunci);
        if (ada != null) {
            return ada;
        }
        String hasil = "";
        for (String sql : q.split("\\|")) {
            try (PreparedStatement ps = db.prepareStatement(sql)) {
                ps.setString(1, nilai);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getString(1) != null) {
                        hasil = "(" + rs.getString(1).trim() + ")";
                        break;
                    }
                }
            } catch (Exception e) {
                // tabel bisa tidak ada di sebagian database; coba query berikutnya
            }
        }
        cache.put(kunci, hasil);
        return hasil;
    }

    /**
     * Nama menu (form) yang memanggil penghapusan, dari stack: kelas pertama di luar paket fungsi/java/widget.
     * DlgPemberianObat -> "Pemberian Obat", RMDataResume -> "RM Data Resume".
     */
    static String menuPemanggil() {
        try {
            for (StackTraceElement e : Thread.currentThread().getStackTrace()) {
                String k = e.getClassName();
                if (k.startsWith("fungsi.") || k.startsWith("java.") || k.startsWith("javax.") || k.startsWith("sun.")
                        || k.startsWith("jdk.") || k.startsWith("com.sun.") || k.startsWith("widget.") || k.startsWith("org.")) {
                    continue;
                }
                String nama = k.substring(k.lastIndexOf('.') + 1);
                int dolar = nama.indexOf('$');
                if (dolar > 0) {
                    nama = nama.substring(0, dolar);
                }
                return manusiawi(nama);
            }
        } catch (Throwable e) {
            // abaikan
        }
        return "";
    }

    private static final Map<String,String> MENU = new HashMap<>();
    static {
        String[][] menu = {
            {"DlgReg", "Registrasi"}, {"DlgPasien", "Data Pasien"}, {"DlgIGD", "IGD/UGD"},
            {"DlgKasirRalan", "Kasir Rawat Jalan"}, {"DlgKamarInap", "Kamar Inap"}, {"DlgRawatJalan", "Tindakan Rawat Jalan"},
            {"DlgRawatInap", "Tindakan Rawat Inap"}, {"DlgBilingRalan", "Billing Rawat Jalan"}, {"DlgBilingRanap", "Billing Rawat Inap"},
            {"DlgPemberianObat", "Pemberian Obat"}, {"DlgPeriksaLaboratorium", "Periksa Lab"}, {"DlgPeriksaRadiologi", "Periksa Radiologi"},
            {"DlgResepObat", "Resep Obat"}, {"DlgDaftarPermintaanResep", "Daftar Resep"}, {"DlgCariObat", "Input Obat"},
            {"DlgCariObat2", "Input Obat Rawat Inap"}, {"DlgCariPeriksaLab", "Cari Periksa Lab"}, {"DlgCariPeriksaRadiologi", "Cari Periksa Radiologi"},
            {"DlgDiagnosaPenyakit", "Diagnosa"}, {"DlgPiutang", "Piutang"}, {"DlgOperasi", "Operasi"}
        };
        for (String[] m : menu) {
            MENU.put(m[0], m[1]);
        }
    }

    static String manusiawi(String kelas) {
        if (MENU.containsKey(kelas)) {
            return MENU.get(kelas);
        }
        String n = kelas;
        for (String awalan : new String[]{"Dlg", "frm", "Frm", "Inventory", "Form"}) {
            if (n.startsWith(awalan) && n.length() > awalan.length() && Character.isUpperCase(n.charAt(awalan.length()))) {
                n = n.substring(awalan.length());
                break;
            }
        }
        // pisah huruf besar: PemberianObat -> Pemberian Obat, RMDataResume -> RM Data Resume
        n = n.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").replaceAll("(?<=[A-Z])(?=[A-Z][a-z])", " ");
        return n.trim();
    }
}
