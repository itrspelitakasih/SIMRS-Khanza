package bridging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDB;
import java.awt.Component;
import java.io.FileReader;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.swing.JOptionPane;

/**
 * Kamus alergi SATUSEHAT bersama (tabel satu_sehat_kamus_alergi di database SIMRS).
 * Tabel ini dibuat & dikelola dari web admin antrian (halaman SATUSEHAT &gt; Kamus Alergi).
 * Bila tabel belum ada, dipakai cadangan ./cache/alergisatusehat.iyem seperti sebelumnya.
 *
 * Dipakai oleh:
 *  - DlgRawatJalan / DlgRawatInap: tombol pilih alergi (SatuSehatPilihAlergi) + peringatan bila isian tidak ada di kamus
 *  - SatuSehatKirimAllergyIntolerance: pencocokan isian alergi ke kode SATUSEHAT
 */
public final class SatuSehatKamusAlergi {

    public static final class Entri {
        public final String keyword, category, codingSystem, codingCode, codingDisplay, text;

        Entri(String keyword, String category, String codingSystem, String codingCode, String codingDisplay, String text) {
            this.keyword = keyword == null ? "" : keyword.trim();
            this.category = category == null ? "" : category;
            this.codingSystem = codingSystem == null ? "" : codingSystem;
            this.codingCode = codingCode == null ? "" : codingCode;
            this.codingDisplay = codingDisplay == null ? "" : codingDisplay;
            this.text = text == null || text.trim().isEmpty() ? "Alergi " + this.codingDisplay : text;
        }
    }

    private static final long CACHE_MS = 5 * 60 * 1000L;
    private static List<Entri> cache = null;
    private static long dimuat = 0;

    private SatuSehatKamusAlergi() {
    }

    /** Semua entri kamus (disimpan sementara 5 menit). */
    public static synchronized List<Entri> semua() {
        long now = System.currentTimeMillis();
        if (cache != null && now - dimuat < CACHE_MS) {
            return cache;
        }
        List<Entri> hasil = new ArrayList<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select keyword,category,coding_system,coding_code,coding_display,text from satu_sehat_kamus_alergi order by keyword");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                hasil.add(new Entri(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6)));
            }
        } catch (Exception e) {
            System.out.println("Notif Kamus Alergi : tabel satu_sehat_kamus_alergi tidak terbaca (" + e.getMessage() + "), pakai cache/alergisatusehat.iyem");
            hasil = dariFileCache();
        }
        cache = Collections.unmodifiableList(hasil);
        dimuat = now;
        return cache;
    }

    private static List<Entri> dariFileCache() {
        List<Entri> hasil = new ArrayList<>();
        try (FileReader fr = new FileReader("./cache/alergisatusehat.iyem")) {
            JsonNode arr = new ObjectMapper().readTree(fr).path("alergi");
            if (arr.isArray()) {
                for (JsonNode n : arr) {
                    hasil.add(new Entri(n.path("keyword").asText(), n.path("category").asText(), n.path("coding_system").asText(),
                            n.path("coding_code").asText(), n.path("coding_display").asText(), n.path("text").asText()));
                }
            }
        } catch (Exception e) {
            System.out.println("Notif Kamus Alergi : cache/alergisatusehat.iyem tidak ditemukan : " + e.getMessage());
        }
        return hasil;
    }

    /** Entri kamus yang cocok: kata kunci yang paling awal muncul (tidak peka huruf besar/kecil); bila sama, yang terpanjang. */
    public static Entri cocok(String alergi) {
        if (alergi == null) {
            return null;
        }
        String t = alergi.replaceAll("[\\r\\n\\t]", " ").toLowerCase(Locale.ROOT);
        Entri best = null;
        int bestAt = Integer.MAX_VALUE, bestLen = 0;
        for (Entri e : semua()) {
            String kw = e.keyword.toLowerCase(Locale.ROOT);
            if (kw.isEmpty()) {
                continue;
            }
            int at = t.indexOf(kw);
            if (at >= 0 && (at < bestAt || (at == bestAt && kw.length() > bestLen))) {
                best = e;
                bestAt = at;
                bestLen = kw.length();
            }
        }
        return best;
    }

    /** Isian yang berarti "tidak ada alergi" (sama dengan penyaring di web). */
    public static boolean isianNegatif(String alergi) {
        if (alergi == null) {
            return true;
        }
        String t = alergi.trim().toLowerCase(Locale.ROOT);
        return t.matches("[\\s\\p{Punct}0]*")
                || t.matches("^(tidak|tdk|tidsk|tak|disangkal|negatif|nihil|belum|no |none|nothing).*");
    }

    /**
     * Dipanggil sebelum simpan pemeriksaan. Bila isian alergi tidak ada di kamus, tampilkan peringatan.
     * @return true bila boleh lanjut simpan
     */
    public static boolean konfirmasiSimpan(Component parent, String alergi) {
        if (semua().isEmpty()) {
            return true;
        }
        List<String> tidak = bagianTidakCocok(alergi);
        if (tidak.isEmpty()) {
            return true;
        }
        return JOptionPane.showConfirmDialog(parent,
                "Alergi berikut tidak ada di kamus alergi SATUSEHAT sehingga tidak akan terkirim:\n- "
                + String.join("\n- ", tidak) + "\n\n"
                + "Gunakan tombol pilih (F2) di sebelah kolom Alergi untuk memilih dari kamus,\n"
                + "atau minta IT menambahkannya di Kamus Alergi.\n\n"
                + "Tetap simpan dengan isian ini?",
                "Alergi tidak ada di kamus", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Escape untuk disisipkan ke dalam string JSON. */
    public static String json(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
            }
        }
        return b.toString();
    }

    /**
     * Semua alergi yang dikenali di isian, urut sesuai posisi di teks. Kata kunci yang tumpang tindih
     * (mis. "roti gandum" vs "gandum") diambil yang paling awal/terpanjang, dan kode yang sama hanya sekali.
     * Elemen pertama selalu sama dengan cocok().
     */
    public static List<Entri> cocokSemua(String alergi) {
        List<Entri> hasil = new ArrayList<>();
        if (alergi == null) {
            return hasil;
        }
        String t = alergi.replaceAll("[\r\n\t]", " ").toLowerCase(Locale.ROOT);
        List<int[]> posisi = new ArrayList<>();
        List<Entri> calon = new ArrayList<>();
        for (Entri e : semua()) {
            String kw = e.keyword.toLowerCase(Locale.ROOT);
            if (kw.isEmpty()) {
                continue;
            }
            int at = t.indexOf(kw);
            if (at >= 0) {
                posisi.add(new int[]{at, kw.length(), calon.size()});
                calon.add(e);
            }
        }
        posisi.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(b[1], a[1]));
        int sampai = -1;
        java.util.Set<String> kode = new java.util.HashSet<>();
        for (int[] p : posisi) {
            if (p[0] < sampai) {
                continue;
            }
            Entri e = calon.get(p[2]);
            sampai = p[0] + p[1];
            if (kode.add(e.codingSystem + "|" + e.codingCode)) {
                hasil.add(e);
            }
        }
        return hasil;
    }

    /** Bagian isian (dipisah koma / ; / "dan" / &) yang tidak mengandung kata kunci kamus. */
    public static List<String> bagianTidakCocok(String alergi) {
        List<String> hasil = new ArrayList<>();
        if (isianNegatif(alergi)) {
            return hasil;
        }
        for (String b : alergi.split("(?i)[,;/&+\n]|\s+dan\s+")) {
            String x = b.trim();
            if (!x.isEmpty() && !isianNegatif(x) && cocok(x) == null) {
                hasil.add(x);
            }
        }
        return hasil;
    }

    /**
     * Kirim alergi ke-2 dst. dari satu pemeriksaan (alergi pertama dikirim oleh SatuSehatKirimAllergyIntolerance
     * ke tabel satu_sehat_allergy_intolerance seperti biasa). Disimpan di satu_sehat_allergy_intolerance_tambahan,
     * tabel yang sama dengan web admin antrian. Mengembalikan pesan gagal ("" bila semua berhasil).
     */
    public static String kirimTambahan(ApiSatuSehat api, String link, String alergi, String noRawat, String tglJam, String status,
            String idPasien, String nmPasien, String idEncounter, String idPraktisi, String nmPraktisi) {
        List<Entri> semua = cocokSemua(alergi);
        if (semua.size() < 2) {
            return "";
        }
        StringBuilder gagal = new StringBuilder();
        String tgl = tglJam.substring(0, 10), jam = tglJam.substring(11, 19);
        try (java.sql.Statement st = koneksiDB.condb().createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS satu_sehat_allergy_intolerance_tambahan (no_rawat VARCHAR(17) NOT NULL, tgl_perawatan DATE NOT NULL, "
                    + "jam_rawat TIME NOT NULL, status ENUM('Ralan','Ranap') NOT NULL, coding_system VARCHAR(60) NOT NULL, coding_code VARCHAR(40) NOT NULL, "
                    + "keyword VARCHAR(60) NOT NULL, id_allergy_intolerance VARCHAR(40) NOT NULL, "
                    + "PRIMARY KEY (no_rawat, tgl_perawatan, jam_rawat, status, coding_system, coding_code)) ENGINE=InnoDB DEFAULT CHARSET=latin1");
        } catch (Exception e) {
            return "Tabel alergi tambahan tidak bisa dibuat: " + e.getMessage();
        }
        ObjectMapper mapper = new ObjectMapper();
        for (int n = 1; n < semua.size(); n++) {
            Entri e = semua.get(n);
            try {
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                        "select id_allergy_intolerance from satu_sehat_allergy_intolerance_tambahan where no_rawat=? and tgl_perawatan=? and jam_rawat=? and status=? and coding_system=? and coding_code=?")) {
                    ps.setString(1, noRawat); ps.setString(2, tgl); ps.setString(3, jam); ps.setString(4, status);
                    ps.setString(5, e.codingSystem); ps.setString(6, e.codingCode);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            continue;
                        }
                    }
                }
                String json = "{"
                        + "\"resourceType\":\"AllergyIntolerance\","
                        + "\"identifier\":[{\"system\":\"http://sys-ids.kemkes.go.id/allergy/" + json(koneksiDB.IDSATUSEHAT()) + "\",\"value\":\"" + json(noRawat + "-" + e.codingCode) + "\"}],"
                        + "\"clinicalStatus\":{\"coding\":[{\"system\":\"http://terminology.hl7.org/CodeSystem/allergyintolerance-clinical\",\"code\":\"active\",\"display\":\"Active\"}]},"
                        + "\"verificationStatus\":{\"coding\":[{\"system\":\"http://terminology.hl7.org/CodeSystem/allergyintolerance-verification\",\"code\":\"confirmed\",\"display\":\"Confirmed\"}]},"
                        + "\"category\":[\"" + json(e.category) + "\"],"
                        + "\"code\":{\"coding\":[{\"system\":\"" + json(e.codingSystem) + "\",\"code\":\"" + json(e.codingCode) + "\",\"display\":\"" + json(e.codingDisplay) + "\"}],\"text\":\"" + json(e.text) + "\"},"
                        + "\"patient\":{\"reference\":\"Patient/" + json(idPasien) + "\",\"display\":\"" + json(nmPasien) + "\"},"
                        + "\"encounter\":{\"reference\":\"Encounter/" + json(idEncounter) + "\",\"display\":\"Kunjungan " + json(nmPasien) + " pada tanggal " + tgl + " dengan nomor kunjungan " + json(noRawat) + "\"},"
                        + "\"recordedDate\":\"" + tgl + "T" + jam + "+07:00\","
                        + "\"recorder\":{\"reference\":\"Practitioner/" + json(idPraktisi) + "\",\"display\":\"" + json(nmPraktisi) + "\"}"
                        + "}";
                org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
                headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
                headers.add("Authorization", "Bearer " + api.TokenSatuSehat());
                System.out.println("URL : " + link + "/AllergyIntolerance (alergi tambahan " + e.keyword + ")");
                System.out.println("Request JSON : " + json);
                String hasil = api.getRest().exchange(link + "/AllergyIntolerance", org.springframework.http.HttpMethod.POST,
                        new org.springframework.http.HttpEntity<>(json, headers), String.class).getBody();
                System.out.println("Result JSON : " + hasil);
                String id = mapper.readTree(hasil).path("id").asText();
                if (id.isEmpty()) {
                    gagal.append("- ").append(noRawat).append(" ").append(e.keyword).append(" : respons tanpa ID\n");
                    continue;
                }
                try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                        "insert into satu_sehat_allergy_intolerance_tambahan (no_rawat,tgl_perawatan,jam_rawat,status,coding_system,coding_code,keyword,id_allergy_intolerance) values (?,?,?,?,?,?,?,?)")) {
                    ps.setString(1, noRawat); ps.setString(2, tgl); ps.setString(3, jam); ps.setString(4, status);
                    ps.setString(5, e.codingSystem); ps.setString(6, e.codingCode); ps.setString(7, e.keyword); ps.setString(8, id);
                    ps.executeUpdate();
                }
            } catch (Exception ex) {
                System.out.println("Notifikasi Bridging : " + ApiSatuSehat.pesanError(ex));
                gagal.append("- ").append(noRawat).append(" ").append(e.keyword).append(" : ").append(ApiSatuSehat.pesanError(ex)).append("\n");
            }
        }
        return gagal.toString();
    }

    /** Dialog pemilih alergi bergaya Khanza (bisa pilih lebih dari satu). Null bila dibatalkan. */
    public static String pilih(Component parent, String isianSekarang) {
        return SatuSehatPilihAlergi.tampilkan(parent, isianSekarang);
    }
}
