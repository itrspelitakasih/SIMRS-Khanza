package fungsi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RSPK: pengajuan hapus obat (termasuk resep pulang), tindakan, lab & radiologi (terutama yang lewat 2x24 jam) dan ubah jumlah obat. Petugas memilih item, mengisi kronologi dan
 * mencetak surat; saat disetujui (Admin Utama atau user dengan hak akses setuju_hapus_data) item langsung dihapus.
 * Cara hapus mengikuti tombol Hapus di DlgPemberianObat, DlgResepPulang, DlgRawatJalan, DlgRawatInap, DlgCariPeriksaLab (PK/PA/MB)
 * dan DlgCariPeriksaRadiologi, tetapi lab & radiologi dihapus per pemeriksaan: jurnal dibalik dan stok
 * obat dikembalikan, seluruhnya dalam satu transaksi. Struktur tabel: update_pengajuan_hapus.sql.
 */
public final class PengajuanHapus {
    public static final String MENUNGGU = "Menunggu", DISETUJUI = "Disetujui", DITOLAK = "Ditolak", DIBATALKAN = "Dibatalkan";
    private static final long BATAS_MS = 172800000L;
    public static final String OBAT = "detail_pemberian_obat", RESEP_PULANG = "resep_pulang", LAB = "periksa_lab", RADIOLOGI = "periksa_radiologi";
    /** {tabel, jenis, punya dokter, punya petugas} */
    private static final String[][] TINDAKAN = {
        {"rawat_jl_dr", "Tindakan Ralan Dokter", "1", "0"},
        {"rawat_jl_pr", "Tindakan Ralan Petugas", "0", "1"},
        {"rawat_jl_drpr", "Tindakan Ralan Dokter & Petugas", "1", "1"},
        {"rawat_inap_dr", "Tindakan Ranap Dokter", "1", "0"},
        {"rawat_inap_pr", "Tindakan Ranap Petugas", "0", "1"},
        {"rawat_inap_drpr", "Tindakan Ranap Dokter & Petugas", "1", "1"}
    };
    private static volatile boolean siap = false;

    private PengajuanHapus() {}

    /** Satu obat/tindakan pada satu kunjungan. */
    public static final class Item {
        public String tabel = "", jenis = "", kode = "", nama = "", tgl = "", jam = "", kdDokter = "", nip = "", pelaksana = "", noBatch = "", noFaktur = "";
        public double jml = 1, total = 0;
        /** harga satuan (khusus obat) */
        public double harga = 0;
        /** jumlah baru yang diajukan (khusus obat); null = dihapus */
        public Double jmlBaru = null;
        /** nomor pengajuan yang masih menunggu untuk item ini, "" bila belum diajukan */
        public String diajukan = "";

        /** pemberian obat & resep pulang: punya jumlah, stok, dan bisa diubah jumlahnya */
        public boolean obat() {
            return tabel.equals(OBAT) || tabel.equals(RESEP_PULANG);
        }

        public String kunci() {
            return String.join("|", tabel, kode, tgl, jam, kdDokter, nip, noBatch, noFaktur).toLowerCase();
        }

        /** Perubahan tagihan bila disetujui: negatif = berkurang. */
        public double selisih() {
            return jmlBaru == null ? -total : harga * (jmlBaru - jml);
        }

        public boolean lewat48Jam() {
            try {
                return System.currentTimeMillis() - new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse(tgl + " " + jam).getTime() > BATAS_MS;
            } catch (Exception e) {
                return true;
            }
        }
    }

    // ---------------- persiapan & hak akses ----------------

    /** Membuat tabel bila belum ada, lewat koneksi terpisah (DDL memicu commit pada koneksi bersama). */
    public static synchronized void siapkan() throws Exception {
        if (siap) return;
        try (Connection c = koneksiDB.newTransactionalConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS pengajuan_hapus (no_pengajuan varchar(15) NOT NULL,tgl_pengajuan datetime NOT NULL,no_rawat varchar(17) NOT NULL,"
                    + "no_rkm_medis varchar(15) NOT NULL,nm_pasien varchar(60) NOT NULL,kd_pemohon varchar(30) NOT NULL,nm_pemohon varchar(60) NOT NULL,"
                    + "alasan varchar(100) NOT NULL,kronologi varchar(1000) NOT NULL,status enum('Menunggu','Disetujui','Ditolak','Dibatalkan') NOT NULL DEFAULT 'Menunggu',"
                    + "tgl_keputusan datetime DEFAULT NULL,kd_penyetuju varchar(30) DEFAULT NULL,nm_penyetuju varchar(60) DEFAULT NULL,catatan varchar(200) DEFAULT NULL,"
                    + "PRIMARY KEY (no_pengajuan),KEY tgl_pengajuan (tgl_pengajuan),KEY no_rawat (no_rawat),KEY status (status)) ENGINE=InnoDB DEFAULT CHARSET=latin1");
            st.execute("CREATE TABLE IF NOT EXISTS pengajuan_hapus_detail (no_pengajuan varchar(15) NOT NULL,no_urut int(11) NOT NULL,tabel varchar(30) NOT NULL,"
                    + "jenis varchar(40) NOT NULL,kode varchar(15) NOT NULL,nama varchar(150) NOT NULL,tgl_perawatan date NOT NULL,jam time NOT NULL,"
                    + "kd_dokter varchar(20) NOT NULL DEFAULT '',nip varchar(20) NOT NULL DEFAULT '',pelaksana varchar(120) NOT NULL DEFAULT '',"
                    + "no_batch varchar(20) NOT NULL DEFAULT '',no_faktur varchar(20) NOT NULL DEFAULT '',jml double NOT NULL,total double NOT NULL,hasil varchar(100) DEFAULT NULL,"
                    + "jml_baru double DEFAULT NULL,selisih double NOT NULL DEFAULT 0,"
                    + "PRIMARY KEY (no_pengajuan,no_urut),CONSTRAINT pengajuan_hapus_detail_ibfk_1 FOREIGN KEY (no_pengajuan) REFERENCES pengajuan_hapus (no_pengajuan) "
                    + "ON DELETE CASCADE ON UPDATE CASCADE) ENGINE=InnoDB DEFAULT CHARSET=latin1");
            // tabel dari versi awal belum punya kolom ubah jumlah
            boolean lama;
            try (ResultSet rs = st.executeQuery("select count(*) from information_schema.columns where table_schema=database() and table_name='pengajuan_hapus_detail' and column_name in ('jml_baru','selisih')")) {
                lama = rs.next() && rs.getInt(1) < 2;
            }
            if (lama) {
                st.execute("ALTER TABLE pengajuan_hapus_detail ADD COLUMN IF NOT EXISTS jml_baru double DEFAULT NULL,ADD COLUMN IF NOT EXISTS selisih double NOT NULL DEFAULT 0");
                st.execute("UPDATE pengajuan_hapus_detail SET selisih=-total WHERE jml_baru IS NULL AND selisih=0");
            }
        } catch (Exception e) {
            // user DB tanpa hak CREATE: lanjut bila tabelnya sudah dibuat lewat skrip
            try {
                baris("select pengajuan_hapus_detail.jml_baru,pengajuan_hapus_detail.selisih from pengajuan_hapus,pengajuan_hapus_detail where 1=0");
            } catch (Exception ex) {
                throw new Exception("Tabel pengajuan hapus belum ada atau belum terbaru. Jalankan update_pengajuan_hapus.sql di database.\n" + e.getMessage());
            }
        }
        siap = true;
    }

    /** Boleh menyetujui/menolak. Dibaca langsung dari database, jadi pencabutan hak langsung berlaku. */
    public static boolean bolehSetuju() {
        if ("Admin Utama".equals(akses.getkode())) return true;
        try {
            List<String[]> r = baris("select setuju_hapus_data from user where id_user=AES_ENCRYPT(?,'nur')", akses.getkode());
            return !r.isEmpty() && "true".equals(r.get(0)[0]);
        } catch (Exception e) {
            System.out.println("Notif Pengajuan Hapus : " + e.getMessage()); // kolom belum ditambahkan: hanya Admin Utama
            return false;
        }
    }

    // ---------------- baca data ----------------

    private static List<String[]> baris(String sql, Object... v) throws Exception {
        List<String[]> hasil = new ArrayList<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            for (int i = 0; i < v.length; i++) ps.setObject(i + 1, v[i]);
            try (ResultSet rs = ps.executeQuery()) {
                int n = rs.getMetaData().getColumnCount();
                while (rs.next()) {
                    String[] b = new String[n];
                    for (int i = 0; i < n; i++) b[i] = rs.getString(i + 1) == null ? "" : rs.getString(i + 1);
                    hasil.add(b);
                }
            }
        }
        return hasil;
    }

    private static int jalankan(String sql, Object... v) throws Exception {
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(sql)) {
            for (int i = 0; i < v.length; i++) ps.setObject(i + 1, v[i]);
            return ps.executeUpdate();
        }
    }

    private static String potong(String s, int maks) {
        s = s == null ? "" : s.trim();
        return s.length() > maks ? s.substring(0, maks) : s;
    }

    /** {no.rm, nama pasien}; null bila no.rawat tidak ada. */
    public static String[] pasien(String noRawat) throws Exception {
        List<String[]> r = baris("select reg_periksa.no_rkm_medis,pasien.nm_pasien from reg_periksa inner join pasien on pasien.no_rkm_medis=reg_periksa.no_rkm_medis "
                + "where reg_periksa.no_rawat=?", noRawat);
        return r.isEmpty() ? null : r.get(0);
    }

    private static String namaUser() {
        String kode = akses.getkode();
        if ("Admin Utama".equals(kode)) return kode;
        try {
            List<String[]> r = baris("select nama from pegawai where nik=? union select nama from petugas where nip=? union select nm_dokter from dokter where kd_dokter=? limit 1", kode, kode, kode);
            if (!r.isEmpty()) return potong(r.get(0)[0], 60);
        } catch (Exception e) {
            System.out.println("Notif Pengajuan Hapus : " + e.getMessage());
        }
        return potong(kode, 60);
    }

    /** Semua obat, tindakan, lab & radiologi pada satu kunjungan, urut waktu. */
    public static List<Item> daftarItem(String noRawat) throws Exception {
        List<Item> hasil = new ArrayList<>();
        for (String[] b : baris("select o.kode_brng,d.nama_brng,o.tgl_perawatan,o.jam,o.no_batch,o.no_faktur,o.jml,o.total,o.status,ifnull(b.nm_bangsal,''),ifnull(o.biaya_obat,0) "
                + "from detail_pemberian_obat o inner join databarang d on d.kode_brng=o.kode_brng left join bangsal b on b.kd_bangsal=o.kd_bangsal where o.no_rawat=?", noRawat)) {
            Item i = new Item();
            i.tabel = OBAT; i.jenis = "Obat/BHP " + b[8]; i.kode = b[0]; i.nama = b[1]; i.tgl = b[2]; i.jam = b[3];
            i.noBatch = b[4]; i.noFaktur = b[5]; i.jml = Double.parseDouble(b[6]); i.total = Double.parseDouble(b[7]); i.pelaksana = b[9]; i.harga = Double.parseDouble(b[10]);
            hasil.add(i);
        }
        for (String[] b : baris("select o.kode_brng,d.nama_brng,o.tanggal,o.jam,o.no_batch,o.no_faktur,o.jml_barang,o.total,ifnull(b.nm_bangsal,''),o.harga "
                + "from resep_pulang o inner join databarang d on d.kode_brng=o.kode_brng left join bangsal b on b.kd_bangsal=o.kd_bangsal where o.no_rawat=?", noRawat)) {
            Item i = new Item();
            i.tabel = RESEP_PULANG; i.jenis = "Resep Pulang"; i.kode = b[0]; i.nama = b[1]; i.tgl = b[2]; i.jam = b[3];
            i.noBatch = b[4]; i.noFaktur = b[5]; i.jml = Double.parseDouble(b[6]); i.total = Double.parseDouble(b[7]); i.pelaksana = b[8]; i.harga = Double.parseDouble(b[9]);
            hasil.add(i);
        }
        for (String[] t : TINDAKAN) {
            boolean dr = t[2].equals("1"), pr = t[3].equals("1");
            for (String[] b : baris("select t.kd_jenis_prw," + NAMA + ",t.tgl_perawatan,t.jam_rawat," + (dr ? "t.kd_dokter,d.nm_dokter" : "'',''") + "," + (pr ? "t.nip,p.nama" : "'',''")
                    + ",ifnull(t.biaya_rawat,0) from " + t[0] + " t left join " + (t[0].startsWith("rawat_jl") ? "jns_perawatan" : "jns_perawatan_inap") + " j on j.kd_jenis_prw=t.kd_jenis_prw"
                    + (dr ? " left join dokter d on d.kd_dokter=t.kd_dokter" : "") + (pr ? " left join petugas p on p.nip=t.nip" : "") + " where t.no_rawat=?", noRawat)) {
                Item i = new Item();
                i.tabel = t[0]; i.jenis = t[1]; i.kode = b[0]; i.nama = b[1]; i.tgl = b[2]; i.jam = b[3];
                i.kdDokter = b[4]; i.nip = b[6]; i.pelaksana = b[5] + (dr && pr ? " / " : "") + b[7]; i.total = Double.parseDouble(b[8]);
                hasil.add(i);
            }
        }
        for (boolean lab : new boolean[]{true, false}) {
            for (String[] b : baris("select t.kd_jenis_prw," + NAMA + ",t.tgl_periksa,t.jam,p.nama,ifnull(t.status,'')," + (lab ? "t.kategori,t.biaya+" + TOTAL_ITEM_LAB : "'',t.biaya") + " from "
                    + (lab ? LAB : RADIOLOGI) + " t left join " + (lab ? "jns_perawatan_lab" : "jns_perawatan_radiologi") + " j on j.kd_jenis_prw=t.kd_jenis_prw "
                    + "left join petugas p on p.nip=t.nip where t.no_rawat=?", noRawat)) {
                Item i = new Item();
                i.tabel = lab ? LAB : RADIOLOGI; i.jenis = (lab ? "Laboratorium " + b[6] : "Radiologi") + " " + b[5];
                i.kode = b[0]; i.nama = b[1]; i.tgl = b[2]; i.jam = b[3]; i.pelaksana = b[4]; i.total = Double.parseDouble(b[7]);
                hasil.add(i);
            }
        }
        Map<String, String> menunggu = new HashMap<>();
        for (String[] b : baris("select d.no_pengajuan," + KOLOM_DETAIL + " from pengajuan_hapus_detail d inner join pengajuan_hapus h on h.no_pengajuan=d.no_pengajuan "
                + "where h.no_rawat=? and h.status='Menunggu'", noRawat)) menunggu.put(item(b, 1).kunci(), b[0]);
        for (Item i : hasil) i.diajukan = menunggu.getOrDefault(i.kunci(), "");
        hasil.sort((a, b) -> (a.tgl + a.jam).compareTo(b.tgl + b.jam));
        return hasil;
    }

    /** Siapa yang menginput obat & resep pulang kunjungan ini: "tabel|kode|tgl|jam" -> nama. Tabel obat tidak menyimpannya, jadi dibaca dari trackersql.
     *  Tabel itu besar dan tanpa indeks (beberapa detik): panggil dari thread latar. Memakai koneksi sendiri. */
    public static Map<String, String> petugasInput(String noRawat) throws Exception {
        Map<String, String> user = new HashMap<>(), nama = new HashMap<>();
        try (Connection c = koneksiDB.newTransactionalConnection()) {
            try (PreparedStatement ps = c.prepareStatement("select sqle,usere from trackersql where tanggal>=(select tgl_registrasi from reg_periksa where no_rawat=?) "
                    + "and (sqle like ? or sqle like ?) order by tanggal")) {
                ps.setQueryTimeout(60);
                ps.setString(1, noRawat);
                ps.setString(2, "%insert into " + OBAT + " values(|%|" + noRawat + "|%");
                ps.setString(3, "%insert into " + RESEP_PULANG + " values(|" + noRawat + "|%");
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String s = rs.getString(1);
                        String[] b = s.substring(s.indexOf("(|") + 2).split("\\|", -1);
                        // input ulang pada jam yang sama: yang terakhir yang berlaku
                        if (s.contains(OBAT)) { if (b.length > 3) user.put(OBAT + "|" + b[3] + "|" + b[0] + "|" + b[1], rs.getString(2)); }
                        else if (b.length > 7) user.put(RESEP_PULANG + "|" + b[1] + "|" + b[6] + "|" + b[7], rs.getString(2));
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("select nama from pegawai where nik=?")) {
                for (String u : new java.util.HashSet<>(user.values())) {
                    ps.setString(1, u);
                    try (ResultSet rs = ps.executeQuery()) {
                        nama.put(u, rs.next() && rs.getString(1) != null ? rs.getString(1).trim() : u);
                    }
                }
            }
            c.rollback();
        }
        user.replaceAll((k, u) -> nama.get(u));
        return user;
    }

    private static final String KOLOM_DETAIL = "d.tabel,d.jenis,d.kode,d.nama,d.tgl_perawatan,d.jam,d.kd_dokter,d.nip,d.pelaksana,d.no_batch,d.no_faktur,d.jml,d.total,d.jml_baru";
    /** data lama bisa memakai kode yang sudah dihapus dari master */
    private static final String NAMA = "ifnull(j.nm_perawatan,concat('(kode ',t.kd_jenis_prw,' tidak ada di master)'))";
    /** biaya item pemeriksaan lab (detail_periksa_lab) milik baris periksa_lab t */
    private static final String TOTAL_ITEM_LAB = "ifnull((select sum(x.biaya_item) from detail_periksa_lab x where x.no_rawat=t.no_rawat and x.kd_jenis_prw=t.kd_jenis_prw and x.tgl_periksa=t.tgl_periksa and x.jam=t.jam),0)";

    private static Item item(String[] b, int m) {
        Item i = new Item();
        i.tabel = b[m]; i.jenis = b[m + 1]; i.kode = b[m + 2]; i.nama = b[m + 3]; i.tgl = b[m + 4]; i.jam = b[m + 5]; i.kdDokter = b[m + 6]; i.nip = b[m + 7];
        i.pelaksana = b[m + 8]; i.noBatch = b[m + 9]; i.noFaktur = b[m + 10]; i.jml = Double.parseDouble(b[m + 11]); i.total = Double.parseDouble(b[m + 12]);
        if (!b[m + 13].equals("")) i.jmlBaru = Double.parseDouble(b[m + 13]);
        return i;
    }

    private static final String JENIS = "case d.tabel when '" + OBAT + "' then 'Obat/BHP' when '" + RESEP_PULANG + "' then 'Obat/BHP' when '" + LAB + "' then 'Laboratorium' when '" + RADIOLOGI + "' then 'Radiologi' else 'Tindakan' end";

    /** {no, tgl, no.rawat, no.rm, pasien, pemohon, alasan, kronologi, jml item, selisih tagihan, status, penyetuju, tgl keputusan, catatan, kd pemohon, jenis data, jenis bayar kunjungan, perusahaan pasien}.
     *  User tanpa hak setuju hanya melihat pengajuannya sendiri. Pengajuan yang masih menunggu selalu tampil, tanpa melihat tanggal.
     *  jenis: "Semua", "Campuran" (lebih dari satu jenis) atau satu nama jenis (yang memuat jenis itu). */
    public static List<String[]> daftarPengajuan(String tgl1, String tgl2, String status, String jenis, String cari, boolean semuaUser) throws Exception {
        String like = "%" + cari.trim() + "%";
        List<Object> v = new ArrayList<>(java.util.Arrays.asList(tgl1 + " 00:00:00", tgl2 + " 23:59:59"));
        String sql = "select h.no_pengajuan,h.tgl_pengajuan,h.no_rawat,h.no_rkm_medis,h.nm_pasien,h.nm_pemohon,h.alasan,h.kronologi,count(d.no_urut),ifnull(sum(d.selisih),0),h.status,"
                + "h.nm_penyetuju,h.tgl_keputusan,h.catatan,h.kd_pemohon,ifnull(group_concat(distinct " + JENIS + " order by field(" + JENIS + ",'Obat/BHP','Tindakan','Laboratorium','Radiologi') separator ', '),'') as jenis_data,penjab.png_jawab,perusahaan_pasien.nama_perusahaan from pengajuan_hapus h left join pengajuan_hapus_detail d on d.no_pengajuan=h.no_pengajuan "
                + "left join reg_periksa on reg_periksa.no_rawat=h.no_rawat left join penjab on penjab.kd_pj=reg_periksa.kd_pj "
                + "left join pasien on pasien.no_rkm_medis=h.no_rkm_medis left join perusahaan_pasien on perusahaan_pasien.kode_perusahaan=pasien.perusahaan_pasien "
                + "where (h.status='Menunggu' or h.tgl_pengajuan between ? and ?)";
        if (!status.equals("Semua")) { sql += " and h.status=?"; v.add(status); }
        if (!semuaUser) { sql += " and h.kd_pemohon=?"; v.add(akses.getkode()); }
        if (!cari.trim().equals("")) {
            sql += " and (h.no_pengajuan like ? or h.no_rawat like ? or h.no_rkm_medis like ? or h.nm_pasien like ? or h.nm_pemohon like ? or h.alasan like ? or penjab.png_jawab like ? or perusahaan_pasien.nama_perusahaan like ?)";
            for (int i = 0; i < 8; i++) v.add(like);
        }
        sql += " group by h.no_pengajuan";
        if (!jenis.equals("Semua")) { sql += " having jenis_data like ?"; v.add(jenis.equals("Campuran") ? "%,%" : "%" + jenis + "%"); }
        return baris(sql + " order by (h.status='Menunggu') desc,h.tgl_pengajuan desc", v.toArray());
    }

    /** {jenis, tgl, jam, nama, pelaksana, jml, jml baru ("" = hapus), selisih, hasil} */
    public static List<String[]> detail(String noPengajuan) throws Exception {
        return baris("select jenis,tgl_perawatan,jam,nama,pelaksana,jml,jml_baru,selisih,hasil from pengajuan_hapus_detail where no_pengajuan=? order by no_urut", noPengajuan);
    }

    // ---------------- syarat ----------------

    /** Aturan kunci billing sama dengan tombol Hapus di form asal (obat mengikuti billing parsial ralan). */
    private static void cekBilling(String noRawat, List<Item> items) throws Exception {
        sekuel Sequel = new sekuel();
        boolean adaObat = false, adaTindakan = false;
        for (Item i : items) if (i.tabel.equals(OBAT)) adaObat = true; else adaTindakan = true; // lab, radiologi & resep pulang ikut aturan tindakan
        if ((adaTindakan && Sequel.cariRegistrasi(noRawat) > 0) || (adaObat && Sequel.cariRegistrasiParsial(noRawat) > 0))
            throw new Exception("Billing kunjungan " + noRawat + " sudah disimpan atau registrasinya Batal, data tidak boleh dihapus.\nHubungi bagian kasir/keuangan untuk membuka billing lebih dulu.");
    }

    // ---------------- proses ----------------

    /** Simpan pengajuan baru, mengembalikan nomornya. */
    public static String ajukan(String noRawat, String alasan, String kronologi, List<Item> items) throws Exception {
        siapkan();
        if (items.isEmpty()) throw new Exception("Pilih dulu data yang mau dihapus atau diubah.");
        if (alasan.trim().equals("")) throw new Exception("Isi alasan pengajuan.");
        if (kronologi.trim().length() < 10) throw new Exception("Isi kronologi kesalahan dengan jelas (minimal 10 huruf).");
        String[] p = pasien(noRawat);
        if (p == null) throw new Exception("No.Rawat " + noRawat + " tidak ditemukan.");
        cekBilling(noRawat, items);
        String nama = namaUser(), no = "";
        Connection c = koneksiDB.condb();
        boolean autoAwal = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            baris("select no_rawat from reg_periksa where no_rawat=? for update", noRawat); // dua petugas mengajukan kunjungan yang sama
            Map<String, Item> kini = new HashMap<>();
            for (Item i : daftarItem(noRawat)) kini.put(i.kunci(), i);
            for (Item i : items) {
                Item k = kini.get(i.kunci());
                if (k == null) throw new Exception(i.nama + " sudah tidak ada pada kunjungan ini. Tampilkan ulang datanya.");
                if (!k.diajukan.equals("")) throw new Exception(i.nama + " sudah diajukan di " + k.diajukan + ".");
                if (i.jmlBaru != null) {
                    if (!i.obat()) throw new Exception("Hanya obat/BHP yang bisa diubah jumlahnya.");
                    if (!(i.jmlBaru > 0) || i.jmlBaru.isInfinite()) throw new Exception("Jumlah baru " + i.nama + " harus lebih dari 0. Untuk menghapus, kosongkan jumlah barunya.");
                    if (Math.abs(i.jmlBaru - k.jml) < 0.001) throw new Exception("Jumlah baru " + i.nama + " sama dengan jumlah sekarang.");
                }
            }
            for (int coba = 1; ; coba++) {
                no = baris("select concat('PH',date_format(now(),'%Y%m%d'),lpad(ifnull(max(convert(right(no_pengajuan,4),signed)),0)+1,4,'0')) from pengajuan_hapus "
                        + "where no_pengajuan like concat('PH',date_format(now(),'%Y%m%d'),'%') for update").get(0)[0];
                try {
                    jalankan("insert into pengajuan_hapus (no_pengajuan,tgl_pengajuan,no_rawat,no_rkm_medis,nm_pasien,kd_pemohon,nm_pemohon,alasan,kronologi) values (?,now(),?,?,?,?,?,?,?)",
                            no, noRawat, p[0], potong(p[1], 60), akses.getkode(), nama, potong(alasan, 100), potong(kronologi, 1000));
                    break;
                } catch (SQLIntegrityConstraintViolationException e) {
                    if (coba == 3) throw e;
                }
            }
            int urut = 0;
            for (Item x : items) {
                Item i = kini.get(x.kunci()); // jumlah & total terbaru, bukan yang tampil di layar
                i.jmlBaru = x.jmlBaru;
                if (i.obat()) i.pelaksana = x.pelaksana; // lokasi + petugas input yang sudah dimuat di layar
                jalankan("insert into pengajuan_hapus_detail (no_pengajuan,no_urut,tabel,jenis,kode,nama,tgl_perawatan,jam,kd_dokter,nip,pelaksana,no_batch,no_faktur,jml,total,jml_baru,selisih) "
                        + "values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", no, ++urut, i.tabel, i.jenis, i.kode, potong(i.nama, 150), i.tgl, i.jam, i.kdDokter, i.nip, potong(i.pelaksana, 120),
                        i.noBatch, i.noFaktur, i.jml, i.total, i.jmlBaru, i.selisih());
            }
            c.commit();
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(autoAwal);
        }
        catatTracker("PENGAJUAN " + no + " dibuat, no.rawat " + noRawat + ", " + items.size() + " item, alasan: " + polos(potong(alasan, 100)));
        kirimTelegram("\uD83D\uDCDD Pengajuan hapus/ubah data baru\nNo: " + no + "\nNo.Rawat: " + noRawat + "\nPemohon: " + nama + "\nJumlah: " + items.size() + " item\nAlasan: " + potong(alasan, 100)
                + "\nBuka Program > Pengajuan Hapus Data untuk memeriksa.");
        return no;
    }

    /** Setujui dan langsung hapus/ubah semua item. Gagal satu = semua dibatalkan. Mengembalikan ringkasan hasil. */
    public static String setujui(String no, String catatan) throws Exception {
        siapkan();
        if (!bolehSetuju()) throw new Exception("Anda tidak punya hak akses menyetujui pengajuan hapus data.");
        String nama = namaUser(), asal = "";
        List<String> jejak = new ArrayList<>(); // dicatat setelah commit, supaya yang batal tidak dilaporkan
        StringBuilder info = new StringBuilder();
        int terhapus = 0, diubah = 0, hilang = 0;
        Connection c = koneksiDB.condb();
        boolean autoAwal = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            List<String[]> h = baris("select no_rawat,status,kd_pemohon,concat(no_rkm_medis,' ',nm_pasien),nm_pemohon from pengajuan_hapus where no_pengajuan=? for update", no);
            if (h.isEmpty()) throw new Exception("Pengajuan " + no + " tidak ditemukan.");
            String noRawat = h.get(0)[0], pasien = h.get(0)[3];
            asal = no + ", pemohon " + pemohon(h.get(0)[2], h.get(0)[4]);
            if (!h.get(0)[1].equals(MENUNGGU)) throw new Exception("Pengajuan " + no + " sudah berstatus " + h.get(0)[1] + ".");
            if (h.get(0)[2].equalsIgnoreCase(akses.getkode()))
                throw new Exception("Pengajuan sendiri harus disetujui oleh orang lain.");
            baris("select no_rawat from reg_periksa where no_rawat=? for update", noRawat);
            List<String[]> d = baris("select d.no_urut," + KOLOM_DETAIL + " from pengajuan_hapus_detail d where d.no_pengajuan=? order by d.no_urut", no);
            List<Item> items = new ArrayList<>();
            for (String[] b : d) items.add(item(b, 1));
            cekBilling(noRawat, items);

            Map<String, double[]> perTabel = new LinkedHashMap<>();
            for (int n = 0; n < items.size(); n++) {
                Item i = items.get(n);
                String hasil = i.tabel.equals(OBAT) ? (i.jmlBaru == null ? hapusObat(noRawat, pasien, no, i, jejak) : ubahObat(noRawat, pasien, no, i, jejak))
                        : i.tabel.equals(RESEP_PULANG) ? resepPulang(noRawat, pasien, no, i, jejak)
                        : i.tabel.equals(LAB) || i.tabel.equals(RADIOLOGI) ? hapusPenunjang(noRawat, i, perTabel, jejak) : hapusTindakan(noRawat, i, perTabel, jejak);
                if (hasil.equals(TIDAK_ADA)) hilang++; else if (i.jmlBaru != null) diubah++; else terhapus++;
                jalankan("update pengajuan_hapus_detail set hasil=? where no_pengajuan=? and no_urut=?", hasil, no, d.get(n)[0]);
            }
            for (Map.Entry<String, double[]> e : perTabel.entrySet()) {
                if (e.getKey().startsWith("periksa_")) jurnalPenunjang(noRawat, pasien, no, e.getKey().startsWith(LAB), e.getKey().endsWith("Ranap"), e.getValue());
                else jurnalTindakan(noRawat, pasien, no, e.getKey().startsWith("rawat_inap"), e.getValue());
            }
            jalankan("update pengajuan_hapus set status='Disetujui',tgl_keputusan=now(),kd_penyetuju=?,nm_penyetuju=?,catatan=? where no_pengajuan=?", akses.getkode(), nama, potong(catatan, 200), no);
            c.commit();
            info.append(terhapus).append(" item terhapus");
            if (diubah > 0) info.append(", ").append(diubah).append(" obat diubah jumlahnya");
            if (hilang > 0) info.append(", ").append(hilang).append(" item sudah tidak ada sebelumnya");
            info.append(".");
        } catch (Exception e) {
            c.rollback();
            throw new Exception(e.getMessage() == null ? e.toString() : e.getMessage());
        } finally {
            c.setAutoCommit(autoAwal);
        }
        sekuel Sequel = new sekuel();
        // nomor & pemohon ditaruh di belakang: awal kalimat tetap "delete from ..." supaya terbaca laporan Telegram Hapus
        catatTracker("PENGAJUAN " + no + " disetujui, " + asal.substring(no.length() + 2));
        for (String s : jejak) Sequel.SimpanTrack(s + " [" + asal + "]");
        kirimTelegram("\u2705 Pengajuan hapus " + no + " disetujui " + nama + "\n" + info);
        return info.toString();
    }

    public static void tolak(String no, String alasan) throws Exception {
        siapkan();
        if (!bolehSetuju()) throw new Exception("Anda tidak punya hak akses menolak pengajuan hapus data.");
        if (alasan.trim().equals("")) throw new Exception("Isi alasan penolakan.");
        putuskan(no, DITOLAK, alasan);
        String[] h = baris("select kd_pemohon,nm_pemohon from pengajuan_hapus where no_pengajuan=?", no).get(0);
        catatTracker("PENGAJUAN " + no + " ditolak, pemohon " + pemohon(h[0], h[1]) + ", alasan: " + polos(potong(alasan, 200)));
        kirimTelegram("\u274C Pengajuan hapus " + no + " ditolak " + namaUser() + "\nAlasan: " + alasan.trim());
    }

    /** Pemohon menarik pengajuannya sendiri. */
    public static void batalkan(String no) throws Exception {
        siapkan();
        List<String[]> h = baris("select kd_pemohon from pengajuan_hapus where no_pengajuan=?", no);
        if (h.isEmpty() || !h.get(0)[0].equalsIgnoreCase(akses.getkode())) throw new Exception("Hanya pemohon yang bisa membatalkan pengajuan ini.");
        putuskan(no, DIBATALKAN, "Dibatalkan pemohon");
        catatTracker("PENGAJUAN " + no + " dibatalkan pemohon");
    }

    /** Baris riwayat pengajuan di Penelusuran Login (trackersql); cari dengan nomor pengajuan. */
    private static void catatTracker(String teks) {
        new sekuel().SimpanTrack(teks);
    }

    private static String pemohon(String kode, String nama) {
        return polos(kode.equalsIgnoreCase(nama) ? kode : kode + " " + nama);
    }

    /** Tanpa kutip, | dan baris baru: Penelusuran Login & laporan Telegram menafsirkan tanda itu. */
    private static String polos(String s) {
        return s.replaceAll("['|\\r\\n]+", " ").trim();
    }

    private static void putuskan(String no, String status, String catatan) throws Exception {
        if (jalankan("update pengajuan_hapus set status=?,tgl_keputusan=now(),kd_penyetuju=?,nm_penyetuju=?,catatan=? where no_pengajuan=? and status='Menunggu'",
                status, akses.getkode(), namaUser(), potong(catatan, 200), no) != 1) throw new Exception("Pengajuan " + no + " sudah diputuskan. Tampilkan ulang datanya.");
    }

    // ---------------- hapus per jenis ----------------

    private static int hapus(List<String> jejak, String sql, Object... v) throws Exception {
        int n = jalankan(sql, v);
        if (n > 0) {
            StringBuilder s = new StringBuilder();
            int k = 0;
            for (char ch : sql.toCharArray()) if (ch == '?') s.append("'").append(v[k++]).append("'"); else s.append(ch);
            jejak.add(s.toString());
        }
        return n;
    }

    private static final String TIDAK_ADA = "Sudah tidak ada saat disetujui";

    private static void cekBerubah(Item i, double jml, double total) throws Exception {
        if (Math.abs(jml - i.jml) > 0.001 || Math.abs(total - i.total) > 0.5)
            throw new Exception(i.nama + " (" + i.tgl + " " + i.jam + ") berubah sejak diajukan.\nTolak pengajuan ini lalu minta petugas mengajukan ulang.");
    }

    private static String hapusObat(String noRawat, String pasien, String no, Item i, List<String> jejak) throws Exception {
        String syarat = " where no_rawat=? and kode_brng=? and tgl_perawatan=? and jam=? and no_batch=? and no_faktur=?";
        Object[] kunci = {noRawat, i.kode, i.tgl, i.jam, i.noBatch, i.noFaktur};
        List<String[]> r = baris("select status,ifnull(h_beli,0)*jml,total,jml,ifnull(kd_bangsal,'') from detail_pemberian_obat" + syarat + " for update", kunci);
        if (r.isEmpty()) return TIDAK_ADA;
        String[] b = r.get(0);
        double hpp = Double.parseDouble(b[1]), jual = Double.parseDouble(b[2]), jml = Double.parseDouble(b[3]);
        cekBerubah(i, jml, jual);
        if (hapus(jejak, "delete from detail_pemberian_obat" + syarat, kunci) != 1) throw new Exception(i.nama + " gagal dihapus.");

        boolean ranap = b[0].equals("Ranap");
        jurnalObat(noRawat, "PEMBATALAN PEMBERIAN OBAT RAWAT " + (ranap ? "INAP" : "JALAN") + " PASIEN " + pasien + " (" + no + ") OLEH " + akses.getkode(), ranap, jual, hpp);

        hapus(jejak, "delete from aturan_pakai where no_rawat=? and kode_brng=? and tgl_perawatan=? and jam=?", noRawat, i.kode, i.tgl, i.jam);

        return "Terhapus, " + ubahStok(noRawat, pasien, no, i, ranap, b[4], jml);
    }

    /** Hapus atau ubah jumlah resep pulang. Sama dengan form Resep Pulang: tanpa jurnal (dijurnal saat billing disimpan), stok selalu ke lokasi asalnya. */
    private static String resepPulang(String noRawat, String pasien, String no, Item i, List<String> jejak) throws Exception {
        String syarat = " where no_rawat=? and kode_brng=? and tanggal=? and jam=? and no_batch=? and no_faktur=?";
        Object[] kunci = {noRawat, i.kode, i.tgl, i.jam, i.noBatch, i.noFaktur};
        List<String[]> r = baris("select jml_barang,total,harga,kd_bangsal from resep_pulang" + syarat + " for update", kunci);
        if (r.isEmpty()) return TIDAK_ADA;
        String[] b = r.get(0);
        double jml = Double.parseDouble(b[0]);
        cekBerubah(i, jml, Double.parseDouble(b[1]));
        if (i.jmlBaru == null) {
            if (hapus(jejak, "delete from resep_pulang" + syarat, kunci) != 1) throw new Exception(i.nama + " gagal dihapus.");
            return "Terhapus, " + ubahStok(noRawat, pasien, no, i, false, b[3], jml);
        }
        double beda = i.jmlBaru - jml;
        if (jalankan("update resep_pulang set jml_barang=?,total=total+?" + syarat, i.jmlBaru, Double.parseDouble(b[2]) * beda, noRawat, i.kode, i.tgl, i.jam, i.noBatch, i.noFaktur) != 1)
            throw new Exception(i.nama + " gagal diubah.");
        jejak.add("update resep_pulang set jml_barang='" + angka(i.jmlBaru) + "' where no_rawat='" + noRawat + "' and kode_brng='" + i.kode + "' and tanggal='" + i.tgl + "' and jam='" + i.jam + "', semula " + angka(jml));
        return "Diubah " + angka(jml) + " jadi " + angka(i.jmlBaru) + ", " + ubahStok(noRawat, pasien, no, i, false, b[3], -beda);
    }

    private static String angka(double n) {
        return new java.text.DecimalFormat("#.##").format(n);
    }

    /** kembali > 0: stok bertambah (obat dikurangi/dihapus), kembali < 0: stok berkurang (obat ditambah). */
    private static String ubahStok(String noRawat, String pasien, String no, Item i, boolean ranap, String bangsal, double kembali) throws Exception {
        // obat ranap yang diambil dari stok pasien tidak dikembalikan ke gudang (sama dengan form Pemberian Obat)
        if (ranap && !baris("select no_rawat from stok_obat_pasien where no_rawat=? limit 1", noRawat).isEmpty()) return "stok gudang tetap (stok pasien)";
        if (bangsal.equals("")) return "stok gudang tetap (tanpa lokasi)";
        boolean batch = "yes".equals(koneksiDB.AKTIFKANBATCHOBAT());
        String noBatch = batch ? i.noBatch : "", noFaktur = batch ? i.noFaktur : "";
        if (kembali < 0) {
            List<String[]> s = baris("select stok from gudangbarang where kode_brng=? and kd_bangsal=? and no_batch=? and no_faktur=? for update", i.kode, bangsal, noBatch, noFaktur);
            double stok = s.isEmpty() ? 0 : Double.parseDouble(s.get(0)[0]);
            if (stok < -kembali) throw new Exception("Stok " + i.nama + " di lokasi " + bangsal + " tidak mencukupi: sisa " + angka(stok) + ", perlu tambahan " + angka(-kembali) + ".");
        }
        if (batch) jalankan("update data_batch set sisa=sisa+? where no_batch=? and kode_brng=? and no_faktur=?", kembali, noBatch, i.kode, noFaktur);
        new inventory.riwayatobat().catatRiwayat(i.kode, Math.max(kembali, 0), Math.max(-kembali, 0), i.tabel.equals(RESEP_PULANG) ? "Resep Pulang" : "Pemberian Obat", akses.getkode(), bangsal, kembali < 0 ? "Simpan" : "Hapus",
                noBatch, noFaktur, potong(noRawat + " " + pasien + " " + no, 150));
        jalankan("insert into gudangbarang (kode_brng,kd_bangsal,stok,no_batch,no_faktur) values (?,?,?,?,?) on duplicate key update stok=stok+values(stok)", i.kode, bangsal, kembali, noBatch, noFaktur);
        return kembali < 0 ? "stok keluar " + angka(-kembali) : "stok kembali " + angka(kembali);
    }

    /** Ubah jumlah obat: total, jurnal dan stok disesuaikan sebesar selisihnya; embalase & tuslah tetap. */
    private static String ubahObat(String noRawat, String pasien, String no, Item i, List<String> jejak) throws Exception {
        String syarat = " where no_rawat=? and kode_brng=? and tgl_perawatan=? and jam=? and no_batch=? and no_faktur=?";
        List<String[]> r = baris("select status,ifnull(h_beli,0),total,jml,ifnull(kd_bangsal,''),ifnull(biaya_obat,0) from detail_pemberian_obat" + syarat + " for update",
                noRawat, i.kode, i.tgl, i.jam, i.noBatch, i.noFaktur);
        if (r.isEmpty()) return TIDAK_ADA;
        String[] b = r.get(0);
        double jml = Double.parseDouble(b[3]), beda = i.jmlBaru - jml, jual = Double.parseDouble(b[5]) * beda, hpp = Double.parseDouble(b[1]) * beda;
        cekBerubah(i, jml, Double.parseDouble(b[2]));
        if (jalankan("update detail_pemberian_obat set jml=?,total=total+?" + syarat, i.jmlBaru, jual, noRawat, i.kode, i.tgl, i.jam, i.noBatch, i.noFaktur) != 1) throw new Exception(i.nama + " gagal diubah.");
        jejak.add("update detail_pemberian_obat set jml='" + angka(i.jmlBaru) + "' where no_rawat='" + noRawat + "' and kode_brng='" + i.kode + "' and tgl_perawatan='" + i.tgl + "' and jam='" + i.jam + "', semula " + angka(jml));

        boolean ranap = b[0].equals("Ranap");
        jurnalObat(noRawat, (beda < 0 ? "PENGURANGAN" : "PENAMBAHAN") + " JUMLAH OBAT RAWAT " + (ranap ? "INAP" : "JALAN") + " PASIEN " + pasien + " (" + no + ") OLEH " + akses.getkode(), ranap, -jual, -hpp);
        return "Diubah " + angka(jml) + " jadi " + angka(i.jmlBaru) + ", " + ubahStok(noRawat, pasien, no, i, ranap, b[4], -beda);
    }

    /** Lab/radiologi per pemeriksaan. Hasil, gambar & BHP radiologi milik satu sesi (tgl+jam), ikut dihapus bila sesi itu habis. */
    private static String hapusPenunjang(String noRawat, Item i, Map<String, double[]> perTabel, List<String> jejak) throws Exception {
        boolean lab = i.tabel.equals(LAB);
        String syarat = " where no_rawat=? and kd_jenis_prw=? and tgl_periksa=? and jam=?", sesi = " where no_rawat=? and tgl_periksa=? and jam=?";
        Object[] kunci = {noRawat, i.kode, i.tgl, i.jam}, kunciSesi = {noRawat, i.tgl, i.jam};
        List<String[]> r = baris("select biaya,tarif_tindakan_dokter,tarif_tindakan_petugas,ifnull(kso,0),bagian_rs,bhp,ifnull(menejemen,0),tarif_perujuk,ifnull(status,'')," + (lab ? "kategori" : "''")
                + " from " + i.tabel + syarat + " for update", kunci);
        if (r.isEmpty()) return TIDAK_ADA;
        double[] n = new double[8];
        for (int k = 0; k < 8; k++) n[k] = Double.parseDouble(r.get(0)[k]);
        if (lab) {
            String[] d = baris("select ifnull(sum(biaya_item),0),ifnull(sum(bagian_dokter),0),ifnull(sum(bagian_laborat),0),ifnull(sum(kso),0),ifnull(sum(bagian_rs),0),ifnull(sum(bhp),0),"
                    + "ifnull(sum(menejemen),0),ifnull(sum(bagian_perujuk),0) from detail_periksa_lab" + syarat, kunci).get(0);
            for (int k = 0; k < 8; k++) n[k] += Double.parseDouble(d[k]);
        }
        cekBerubah(i, i.jml, n[0]);
        if (hapus(jejak, "delete from " + i.tabel + syarat, kunci) != 1) throw new Exception(i.nama + " gagal dihapus.");
        if (lab) {
            hapus(jejak, "delete from detail_periksa_lab" + syarat, kunci);
            if (r.get(0)[9].equals("PA")) {
                hapus(jejak, "delete from detail_periksa_labpa" + syarat, kunci);
                hapus(jejak, "delete from detail_periksa_labpa_gambar" + syarat, kunci);
            }
        } else if (baris("select kd_jenis_prw from periksa_radiologi" + sesi + " limit 1", kunciSesi).isEmpty()) {
            hapus(jejak, "delete from hasil_radiologi" + sesi, kunciSesi);
            hapus(jejak, "delete from gambar_radiologi" + sesi, kunciSesi);
            n[5] += Double.parseDouble(baris("select ifnull(sum(total),0) from beri_bhp_radiologi" + sesi, kunciSesi).get(0)[0]);
            hapus(jejak, "delete from beri_bhp_radiologi" + sesi, kunciSesi);
        }
        double[] ttl = perTabel.computeIfAbsent(i.tabel + "|" + r.get(0)[8], k -> new double[8]);
        for (int k = 0; k < 8; k++) ttl[k] += n[k];
        return "Terhapus";
    }

    private static String hapusTindakan(String noRawat, Item i, Map<String, double[]> perTabel, List<String> jejak) throws Exception {
        String[] t = null;
        for (String[] x : TINDAKAN) if (x[0].equals(i.tabel)) t = x;
        if (t == null) throw new Exception("Jenis data " + i.tabel + " tidak dikenal.");
        boolean dr = t[2].equals("1"), pr = t[3].equals("1"), ralan = t[0].startsWith("rawat_jl");
        List<Object> kunci = new ArrayList<>(java.util.Arrays.asList(noRawat, i.kode, i.tgl, i.jam));
        if (dr) kunci.add(i.kdDokter);
        if (pr) kunci.add(i.nip);
        String syarat = " where no_rawat=? and kd_jenis_prw=? and tgl_perawatan=? and jam_rawat=?" + (dr ? " and kd_dokter=?" : "") + (pr ? " and nip=?" : "");
        List<String[]> r = baris("select ifnull(biaya_rawat,0)," + (dr ? "ifnull(tarif_tindakandr,0)" : "0") + "," + (pr ? "ifnull(tarif_tindakanpr,0)" : "0")
                + ",ifnull(kso,0),ifnull(material,0),ifnull(bhp,0),ifnull(menejemen,0)," + (ralan ? "ifnull(stts_bayar,'')" : "''") + " from " + t[0] + syarat + " for update", kunci.toArray());
        if (r.isEmpty()) return TIDAK_ADA;
        String[] b = r.get(0);
        if (b[7].equals("Sudah")) throw new Exception("Tindakan " + i.nama + " sudah dibayar. Hubungi kasir.");
        cekBerubah(i, i.jml, Double.parseDouble(b[0]));
        if (hapus(jejak, "delete from " + t[0] + syarat, kunci.toArray()) != 1) throw new Exception(i.nama + " gagal dihapus.");
        double[] ttl = perTabel.computeIfAbsent(t[0], k -> new double[7]);
        for (int k = 0; k < 7; k++) ttl[k] += Double.parseDouble(b[k]);
        return "Terhapus";
    }

    // ---------------- jurnal pembalik ----------------

    /** jual & hpp positif = pembatalan/pengurangan, negatif = penambahan (jurnal searah pemberian obat). */
    private static void jurnalObat(String noRawat, String keterangan, boolean ranap, double jual, double hpp) throws Exception {
        if (ranap) akunobatranap.SetAkunObatRanap(); else akunobatralan.SetAkunObatRalan();
        Map<String, double[]> j = new LinkedHashMap<>();
        balik(j, ranap ? akunobatranap.getSuspen_Piutang_Obat_Ranap() : akunobatralan.getSuspen_Piutang_Obat_Ralan(), ranap ? akunobatranap.getObat_Ranap() : akunobatralan.getObat_Ralan(), jual);
        balik(j, ranap ? akunobatranap.getHPP_Obat_Rawat_Inap() : akunobatralan.getHPP_Obat_Rawat_Jalan(),
                ranap ? akunobatranap.getPersediaan_Obat_Rawat_Inap() : akunobatralan.getPersediaan_Obat_Rawat_Jalan(), hpp);
        simpanJurnal(noRawat, keterangan, j);
    }

    /** Pembatalan: akun debet saat input dikredit, akun kredit saat input didebet. Nilai negatif = searah input. */
    private static void balik(Map<String, double[]> j, String akunDebet, String akunKredit, double nilai) {
        if (nilai < 0) {
            balik(j, akunKredit, akunDebet, -nilai);
            return;
        }
        if (nilai == 0) return;
        j.computeIfAbsent(akunDebet, k -> new double[2])[1] += nilai;
        j.computeIfAbsent(akunKredit, k -> new double[2])[0] += nilai;
    }

    /** t = {pendapatan, JM dokter, JM paramedis, KSO, jasa sarana, BHP, menejemen} */
    private static void jurnalTindakan(String noRawat, String pasien, String no, boolean ranap, double[] t) throws Exception {
        Map<String, double[]> j = new LinkedHashMap<>();
        if (ranap) {
            akuntindakanranap.SetAkunTindakanRanap();
            balik(j, akuntindakanranap.getSuspen_Piutang_Tindakan_Ranap(), akuntindakanranap.getTindakan_Ranap(), t[0]);
            balik(j, akuntindakanranap.getBeban_Jasa_Medik_Dokter_Tindakan_Ranap(), akuntindakanranap.getUtang_Jasa_Medik_Dokter_Tindakan_Ranap(), t[1]);
            balik(j, akuntindakanranap.getBeban_Jasa_Medik_Paramedis_Tindakan_Ranap(), akuntindakanranap.getUtang_Jasa_Medik_Paramedis_Tindakan_Ranap(), t[2]);
            balik(j, akuntindakanranap.getBeban_KSO_Tindakan_Ranap(), akuntindakanranap.getUtang_KSO_Tindakan_Ranap(), t[3]);
            balik(j, akuntindakanranap.getBeban_Jasa_Sarana_Tindakan_Ranap(), akuntindakanranap.getUtang_Jasa_Sarana_Tindakan_Ranap(), t[4]);
            balik(j, akuntindakanranap.getHPP_BHP_Tindakan_Ranap(), akuntindakanranap.getPersediaan_BHP_Tindakan_Ranap(), t[5]);
            balik(j, akuntindakanranap.getBeban_Jasa_Menejemen_Tindakan_Ranap(), akuntindakanranap.getUtang_Jasa_Menejemen_Tindakan_Ranap(), t[6]);
        } else {
            akuntindakanralan.SetAkunTindakanRalan();
            balik(j, akuntindakanralan.getSuspen_Piutang_Tindakan_Ralan(), akuntindakanralan.getTindakan_Ralan(), t[0]);
            balik(j, akuntindakanralan.getBeban_Jasa_Medik_Dokter_Tindakan_Ralan(), akuntindakanralan.getUtang_Jasa_Medik_Dokter_Tindakan_Ralan(), t[1]);
            balik(j, akuntindakanralan.getBeban_Jasa_Medik_Paramedis_Tindakan_Ralan(), akuntindakanralan.getUtang_Jasa_Medik_Paramedis_Tindakan_Ralan(), t[2]);
            balik(j, akuntindakanralan.getBeban_KSO_Tindakan_Ralan(), akuntindakanralan.getUtang_KSO_Tindakan_Ralan(), t[3]);
            balik(j, akuntindakanralan.getBeban_Jasa_Sarana_Tindakan_Ralan(), akuntindakanralan.getUtang_Jasa_Sarana_Tindakan_Ralan(), t[4]);
            balik(j, akuntindakanralan.getHPP_BHP_Tindakan_Ralan(), akuntindakanralan.getPersediaan_BHP_Tindakan_Ralan(), t[5]);
            balik(j, akuntindakanralan.getBeban_Jasa_Menejemen_Tindakan_Ralan(), akuntindakanralan.getUtang_Jasa_Menejemen_Tindakan_Ralan(), t[6]);
        }
        simpanJurnal(noRawat, "PEMBATALAN TINDAKAN RAWAT " + (ranap ? "INAP" : "JALAN") + " PASIEN " + pasien + " (" + no + ") OLEH " + akses.getkode(), j);
    }

    /** t = {pendapatan, JM dokter, JM petugas, KSO, jasa sarana, BHP, menejemen, JM perujuk} */
    private static void jurnalPenunjang(String noRawat, String pasien, String no, boolean lab, boolean ranap, double[] t) throws Exception {
        Map<String, double[]> j = new LinkedHashMap<>();
        String[][] akun; // {debet saat input, kredit saat input}
        if (lab) {
            akuntindakanlaborat.SetAkunTindakanLaborat();
            akun = ranap ? new String[][]{
                {akuntindakanlaborat.getSuspen_Piutang_Laborat_Ranap(), akuntindakanlaborat.getLaborat_Ranap()},
                {akuntindakanlaborat.getBeban_Jasa_Medik_Dokter_Laborat_Ranap(), akuntindakanlaborat.getUtang_Jasa_Medik_Dokter_Laborat_Ranap()},
                {akuntindakanlaborat.getBeban_Jasa_Medik_Petugas_Laborat_Ranap(), akuntindakanlaborat.getUtang_Jasa_Medik_Petugas_Laborat_Ranap()},
                {akuntindakanlaborat.getBeban_Kso_Laborat_Ranap(), akuntindakanlaborat.getUtang_Kso_Laborat_Ranap()},
                {akuntindakanlaborat.getBeban_Jasa_Sarana_Laborat_Ranap(), akuntindakanlaborat.getUtang_Jasa_Sarana_Laborat_Ranap()},
                {akuntindakanlaborat.getHPP_Persediaan_Laborat_Rawat_inap(), akuntindakanlaborat.getPersediaan_BHP_Laborat_Rawat_Inap()},
                {akuntindakanlaborat.getBeban_Jasa_Menejemen_Laborat_Ranap(), akuntindakanlaborat.getUtang_Jasa_Menejemen_Laborat_Ranap()},
                {akuntindakanlaborat.getBeban_Jasa_Perujuk_Laborat_Ranap(), akuntindakanlaborat.getUtang_Jasa_Perujuk_Laborat_Ranap()}
            } : new String[][]{
                {akuntindakanlaborat.getSuspen_Piutang_Laborat_Ralan(), akuntindakanlaborat.getLaborat_Ralan()},
                {akuntindakanlaborat.getBeban_Jasa_Medik_Dokter_Laborat_Ralan(), akuntindakanlaborat.getUtang_Jasa_Medik_Dokter_Laborat_Ralan()},
                {akuntindakanlaborat.getBeban_Jasa_Medik_Petugas_Laborat_Ralan(), akuntindakanlaborat.getUtang_Jasa_Medik_Petugas_Laborat_Ralan()},
                {akuntindakanlaborat.getBeban_Kso_Laborat_Ralan(), akuntindakanlaborat.getUtang_Kso_Laborat_Ralan()},
                {akuntindakanlaborat.getBeban_Jasa_Sarana_Laborat_Ralan(), akuntindakanlaborat.getUtang_Jasa_Sarana_Laborat_Ralan()},
                {akuntindakanlaborat.getHPP_Persediaan_Laborat_Rawat_Jalan(), akuntindakanlaborat.getPersediaan_BHP_Laborat_Rawat_Jalan()},
                {akuntindakanlaborat.getBeban_Jasa_Menejemen_Laborat_Ralan(), akuntindakanlaborat.getUtang_Jasa_Menejemen_Laborat_Ralan()},
                {akuntindakanlaborat.getBeban_Jasa_Perujuk_Laborat_Ralan(), akuntindakanlaborat.getUtang_Jasa_Perujuk_Laborat_Ralan()}
            };
        } else {
            akuntindakanradiologi.SetAkunTindakanRadiologi();
            akun = ranap ? new String[][]{
                {akuntindakanradiologi.getSuspen_Piutang_Radiologi_Ranap(), akuntindakanradiologi.getRadiologi_Ranap()},
                {akuntindakanradiologi.getBeban_Jasa_Medik_Dokter_Radiologi_Ranap(), akuntindakanradiologi.getUtang_Jasa_Medik_Dokter_Radiologi_Ranap()},
                {akuntindakanradiologi.getBeban_Jasa_Medik_Petugas_Radiologi_Ranap(), akuntindakanradiologi.getUtang_Jasa_Medik_Petugas_Radiologi_Ranap()},
                {akuntindakanradiologi.getBeban_Kso_Radiologi_Ranap(), akuntindakanradiologi.getUtang_Kso_Radiologi_Ranap()},
                {akuntindakanradiologi.getBeban_Jasa_Sarana_Radiologi_Ranap(), akuntindakanradiologi.getUtang_Jasa_Sarana_Radiologi_Ranap()},
                {akuntindakanradiologi.getHPP_Persediaan_Radiologi_Rawat_Inap(), akuntindakanradiologi.getPersediaan_BHP_Radiologi_Rawat_Inap()},
                {akuntindakanradiologi.getBeban_Jasa_Menejemen_Radiologi_Ranap(), akuntindakanradiologi.getUtang_Jasa_Menejemen_Radiologi_Ranap()},
                {akuntindakanradiologi.getBeban_Jasa_Perujuk_Radiologi_Ranap(), akuntindakanradiologi.getUtang_Jasa_Perujuk_Radiologi_Ranap()}
            } : new String[][]{
                {akuntindakanradiologi.getSuspen_Piutang_Radiologi_Ralan(), akuntindakanradiologi.getRadiologi_Ralan()},
                {akuntindakanradiologi.getBeban_Jasa_Medik_Dokter_Radiologi_Ralan(), akuntindakanradiologi.getUtang_Jasa_Medik_Dokter_Radiologi_Ralan()},
                {akuntindakanradiologi.getBeban_Jasa_Medik_Petugas_Radiologi_Ralan(), akuntindakanradiologi.getUtang_Jasa_Medik_Petugas_Radiologi_Ralan()},
                {akuntindakanradiologi.getBeban_Kso_Radiologi_Ralan(), akuntindakanradiologi.getUtang_Kso_Radiologi_Ralan()},
                {akuntindakanradiologi.getBeban_Jasa_Sarana_Radiologi_Ralan(), akuntindakanradiologi.getUtang_Jasa_Sarana_Radiologi_Ralan()},
                {akuntindakanradiologi.getHPP_Persediaan_Radiologi_Rawat_Jalan(), akuntindakanradiologi.getPersediaan_BHP_Radiologi_Rawat_Jalan()},
                {akuntindakanradiologi.getBeban_Jasa_Menejemen_Radiologi_Ralan(), akuntindakanradiologi.getUtang_Jasa_Menejemen_Radiologi_Ralan()},
                {akuntindakanradiologi.getBeban_Jasa_Perujuk_Radiologi_Ralan(), akuntindakanradiologi.getUtang_Jasa_Perujuk_Radiologi_Ralan()}
            };
        }
        for (int k = 0; k < t.length; k++) balik(j, akun[k][0], akun[k][1], t[k]);
        simpanJurnal(noRawat, "PEMBATALAN PEMERIKSAAN " + (lab ? "LABORAT" : "RADIOLOGI") + " RAWAT " + (ranap ? "INAP" : "JALAN") + " PASIEN " + pasien + " (" + no + ") OLEH " + akses.getkode(), j);
    }

    private static void simpanJurnal(String noRawat, String keterangan, Map<String, double[]> j) throws Exception {
        jalankan("delete from tampjurnal");
        if (j.isEmpty()) return;
        for (Map.Entry<String, double[]> e : j.entrySet())
            jalankan("insert into tampjurnal values (?,ifnull((select nm_rek from rekening where kd_rek=?),''),?,?)", e.getKey(), e.getKey(), e.getValue()[0], e.getValue()[1]);
        if (!new keuangan.Jurnal().simpanJurnal(noRawat, "U", potong(keterangan, 350))) throw new Exception("Gagal menyimpan jurnal pembatalan. Penghapusan dibatalkan, tidak ada data yang berubah.");
    }

    // ---------------- pemberitahuan ----------------

    /** Memakai grup Telegram laporan hapus (Pengaturan WA & Telegram). Tanpa nama pasien; gagal kirim tidak mengganggu proses. */
    private static void kirimTelegram(String teks) {
        try {
            if (!TelegramHapus.aktif()) return;
            String token = PengaturanRSPK.ambilRahasia(PengaturanRSPK.TELEGRAM_BOT_TOKEN), chat = PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_CHAT_ID);
            Thread t = new Thread(() -> {
                try {
                    TelegramHapus.kirim(token, chat, teks);
                } catch (Exception e) {
                    System.out.println("Notif Telegram Pengajuan Hapus : " + e.getMessage());
                }
            }, "telegram-pengajuan-hapus");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            System.out.println("Notif Telegram Pengajuan Hapus : " + e.getMessage());
        }
    }
}
