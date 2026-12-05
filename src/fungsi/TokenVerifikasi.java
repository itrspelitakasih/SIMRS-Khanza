package fungsi;

import AESsecurity.EnkripsiAES;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Token QR verifikasi keaslian dokumen (dibaca aplikasi web verifyPDF, function.php).
 *
 * Format: "2." + base64url( nonce[12] || ciphertext || tag[16] ), AES-256-GCM, AAD "verifyPDF-v2",
 * isi JSON {"x":"jenis","t":"nomor"}. GCM membuat token tidak bisa dipalsukan tanpa kunci rahasia,
 * berbeda dengan token lama (EnkripsiAES, kunci bawaan Khanza yang publik).
 *
 * Kunci: properti QRVERIFYKEY di setting/database-extra.xml (cadangan: setting/database.xml), berisi 32 byte acak dalam base64
 * (buat dengan: openssl rand -base64 32), boleh juga dienkripsi EnkripsiAES seperti properti lain.
 * Boleh juga berupa kata sandi biasa: kuncinya = SHA-256 dari teks itu (verifyPDF config.php memakai aturan yang sama).
 * Nilainya harus sama dengan 'qr_key' di verify-config.php pada server web.
 *
 * JANGAN mengganti kunci di EnkripsiAES: kelas itu juga dipakai untuk mendekripsi setting database.
 */
public final class TokenVerifikasi {
    private static final String URL_VERIFIKASI = "https://apps.rspelitakasih.id/verifyPDF/?id=";
    private static final byte[] AAD = "verifyPDF-v2".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom RNG = new SecureRandom();
    private static volatile byte[] kunci;

    private TokenVerifikasi() {}

    /** URL lengkap untuk QR code, mis. url("sks", noSurat). */
    public static String url(String jenis, String nomor) {
        return URL_VERIFIKASI + token(jenis, nomor);
    }

    /** True bila QRVERIFYKEY terisi, jadi token yang dibuat adalah token v2 yang tidak bisa dipalsukan. */
    public static boolean adaKunci() {
        return kunci() != null;
    }

    /**
     * RSPK: parameter URL "&qr=..." untuk QR petugas di nota/kwitansi billing (webapps billing/qrnota.php, verifyPDF jenis "kw").
     * Kosong bila QRVERIFYKEY belum diisi (token lama bisa dipalsukan, nota tetap mencetak QR teks lama).
     */
    public static String paramNota(String noRawat, String tanggal, String petugas, String nomor) {
        if (!adaKunci()) {
            return "";
        }
        tanggal = tanggal == null ? "" : tanggal.trim();
        if (tanggal.length() < 10) {
            tanggal = new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date());
        }
        noRawat = noRawat == null ? "" : noRawat.trim();
        petugas = petugas == null ? "" : petugas.trim();
        nomor = nomor == null ? "" : nomor.trim().replace("|", "/");
        String isi = noRawat + "|" + tanggal.substring(0, 10) + "|" + petugas + "|" + nomor;
        catatNota(noRawat, tanggal.substring(0, 10), petugas, nomor);
        try {
            return "&qr=" + java.net.URLEncoder.encode(token("kw", isi), "UTF-8");
        } catch (Exception e) {
            System.out.println("TokenVerifikasi: gagal membuat parameter QR nota: " + e);
            return "";
        }
    }

    /** RSPK: tabel catatan nota/kwitansi ber-QR, untuk verifikasi manual nomor di verifyPDF (jenis "nota"). */
    public static final String DDL_NOTA_VERIFIKASI = "CREATE TABLE IF NOT EXISTS nota_verifikasi ("
            + "no_nota varchar(50) NOT NULL, no_rawat varchar(17) NOT NULL, tanggal date NOT NULL, petugas varchar(20) NOT NULL, "
            + "waktu datetime NOT NULL, PRIMARY KEY (no_nota), KEY no_rawat (no_rawat)) ENGINE=InnoDB";
    private static volatile boolean tabelNotaSiap = false;

    /** Catat nota yang dicetak dengan QR (nomor sama ditimpa dengan cetakan terakhir). Gagal mencatat tidak menggagalkan cetak. */
    private static void catatNota(String noRawat, String tanggal, String petugas, String nomor) {
        if (nomor.isEmpty() || noRawat.isEmpty()) {
            return;
        }
        try {
            java.sql.Connection c = koneksiDB.condb();
            if (!tabelNotaSiap) {
                try (java.sql.Statement st = c.createStatement()) {
                    st.execute(DDL_NOTA_VERIFIKASI);
                }
                tabelNotaSiap = true;
            }
            try (java.sql.PreparedStatement ps = c.prepareStatement("replace into nota_verifikasi (no_nota,no_rawat,tanggal,petugas,waktu) values (?,?,?,?,now())")) {
                ps.setString(1, nomor.length() > 50 ? nomor.substring(0, 50) : nomor);
                ps.setString(2, noRawat);
                ps.setString(3, tanggal);
                ps.setString(4, petugas.length() > 20 ? petugas.substring(0, 20) : petugas);
                ps.executeUpdate();
            }
        } catch (Exception e) {
            System.out.println("TokenVerifikasi: gagal mencatat nota_verifikasi: " + e);
        }
    }

    public static String token(String jenis, String nomor) {
        jenis = jenis == null ? "" : jenis.trim();
        nomor = nomor == null ? "" : nomor.trim();
        byte[] k = kunci();
        if (k == null) {
            // Tanpa kunci: tetap cetak token lama agar pencetakan tidak gagal. Token lama hanya diterima
            // server web bila dokumennya bertanggal sebelum batas 'qr_legacy_sampai'.
            System.out.println("TokenVerifikasi: QRVERIFYKEY belum diisi di setting/database-extra.xml, memakai token lama");
            return EnkripsiAES.encrypt("{'x':'" + jenis + "','t':'" + nomor + "'}");
        }
        try {
            String json = "{\"x\":\"" + escape(jenis) + "\",\"t\":\"" + escape(nomor) + "\"}";
            byte[] nonce = new byte[12];
            RNG.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(AAD);
            byte[] ct = cipher.doFinal(json.getBytes(StandardCharsets.UTF_8)); // ciphertext || tag
            byte[] out = new byte[nonce.length + ct.length];
            System.arraycopy(nonce, 0, out, 0, nonce.length);
            System.arraycopy(ct, 0, out, nonce.length, ct.length);
            return "2." + Base64.getUrlEncoder().withoutPadding().encodeToString(out);
        } catch (Exception e) {
            System.out.println("TokenVerifikasi: gagal membuat token: " + e);
            return "";
        }
    }

    private static byte[] kunci() {
        byte[] k = kunci;
        if (k != null) {
            return k;
        }
        String nilai = null;
        try (FileInputStream fis = new FileInputStream("setting/database.xml")) {
            Properties prop = new Properties();
            prop.loadFromXML(fis);
            nilai = prop.getProperty("QRVERIFYKEY");
        } catch (Exception e) {
            System.out.println("TokenVerifikasi: tidak bisa membaca setting/database.xml: " + e);
        }
        // RSPK: setting tambahan (database-extra.xml) menimpa database.xml
        java.io.File extra = new java.io.File("setting/database-extra.xml");
        if (extra.exists()) {
            try (FileInputStream fis = new FileInputStream(extra)) {
                Properties prop = new Properties();
                prop.loadFromXML(fis);
                String v = prop.getProperty("QRVERIFYKEY");
                if (v != null && !v.trim().isEmpty()) {
                    nilai = v;
                }
            } catch (Exception e) {
                System.out.println("TokenVerifikasi: tidak bisa membaca setting/database-extra.xml: " + e);
            }
        }
        k = decodeKunci(nilai);
        if (k == null && nilai != null && !nilai.trim().isEmpty()) {
            String t = nilai.trim();
            // Nilai terenkripsi EnkripsiAES (base64, kelipatan 16 byte); selain itu jangan didekripsi
            if (t.length() >= 24 && t.length() % 4 == 0 && t.matches("[A-Za-z0-9+/=]+")) {
                k = decodeKunci(EnkripsiAES.decrypt(t));
            }
            // Kata sandi biasa (bukan base64 32 byte): kunci = SHA-256(teks). Harus sama dengan config.php verifyPDF.
            if (k == null) {
                try {
                    k = java.security.MessageDigest.getInstance("SHA-256").digest(t.getBytes(StandardCharsets.UTF_8));
                } catch (Exception e) {
                    System.out.println("TokenVerifikasi: gagal membuat kunci dari kata sandi: " + e);
                }
            }
        }
        if (k != null) {
            kunci = k;
        }
        return k;
    }

    private static byte[] decodeKunci(String b64) {
        if (b64 == null || b64.trim().isEmpty()) {
            return null;
        }
        try {
            byte[] k = Base64.getDecoder().decode(b64.trim());
            return k.length == 32 ? k : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c < 0x20) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
