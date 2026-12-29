package widget;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.font.TextAttribute;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.TitledBorder;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.UIResource;

/**
 * RSPK: pengaturan font UI terpusat untuk semua komponen widget.
 *
 * Font UI aplikasi = Tahoma (lebar menu, label & kolom form dirancang untuk
 * Tahoma). Klien Ubuntu tidak punya Tahoma: tanpa itu Java memakai DejaVu
 * Sans yang +/-13% lebih lebar sehingga teks menu/label terpotong. Karena itu
 * file font/tahoma.ttf & font/tahomabd.ttf di folder aplikasi (ikut dist dan
 * paket update, TIDAK di repo GitHub karena lisensi Microsoft) didaftarkan ke
 * Java saat aplikasi dibuka bila sistem belum punya Tahoma.
 *
 * Semua komponen widget meneruskan setFont()/setBorder() lewat kelas ini:
 * font lain yang tertulis di form (Arial, Dialog, SansSerif, ...) dijadikan
 * {@link #NAMA}; ukuran dikali {@link #SKALA}. -Dfontui=off = font asli form.
 */
public final class FontUI {

    /** Nama font UI aplikasi. */
    public static final String NAMA = System.getProperty("fontui.nama", "Tahoma"); // -Dfontui.nama=... hanya untuk uji
    /** Pengali ukuran font (1 = ukuran sesuai form). */
    public static final float SKALA = 1f;
    /** File font di folder aplikasi yang didaftarkan bila sistem belum punya NAMA. */
    private static final String[] FILE_FONT = {"font/tahoma.ttf", "font/tahomabd.ttf"};

    /** Font yang diganti ke NAMA (nama logis saat dibuat, huruf kecil). */
    private static final Set<String> DIGANTI = new HashSet<>(Arrays.asList(
            "tahoma", "arial", "dialog", "sansserif", "sans serif", "segoe ui", "verdana", "dejavu sans",
            "helvetica", "microsoft sans serif", "lucida sans", "lucida grande", "comic sans ms"));

    private static final Map<Font, Font> CACHE = new ConcurrentHashMap<>();
    private static final boolean AKTIF;

    static {
        // -Dfontui=off : kembali ke font asli form (darurat / pembanding)
        AKTIF = !"off".equalsIgnoreCase(System.getProperty("fontui"));
        if (AKTIF) {
            daftarkan();
        }
    }

    private FontUI() {
    }

    /** Daftarkan Tahoma dari folder aplikasi bila sistem (mis. Ubuntu) belum punya. */
    private static void daftarkan() {
        try {
            GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
            for (String f : ge.getAvailableFontFamilyNames()) {
                if (f.equalsIgnoreCase(NAMA)) {
                    return;
                }
            }
            int n = 0;
            for (String nama : FILE_FONT) {
                File f = new File(nama);
                if (f.isFile()) {
                    ge.registerFont(Font.createFont(Font.TRUETYPE_FONT, f));
                    n++;
                }
            }
            System.out.println(n > 0 ? "FontUI : " + NAMA + " didaftarkan dari folder font/"
                    : "FontUI : " + NAMA + " tidak ada di sistem dan folder font/ kosong, teks bisa lebih lebar/terpotong");
        } catch (Exception e) {
            System.out.println("FontUI : " + e);
        }
    }

    /** Font yang dipakai untuk font form f (idempoten). */
    public static Font ubah(Font f) {
        if (f == null || !AKTIF) {
            return f;
        }
        boolean ganti = DIGANTI.contains(f.getName().toLowerCase()) && !f.getName().equalsIgnoreCase(NAMA);
        if (!ganti && (SKALA == 1f || !f.getName().equalsIgnoreCase(NAMA))) {
            return f;
        }
        Font hasil = CACHE.get(f);
        if (hasil == null) {
            Map<TextAttribute, Object> attr = new HashMap<>(f.getAttributes());
            attr.put(TextAttribute.FAMILY, NAMA);
            attr.put(TextAttribute.SIZE, f.getSize2D() * SKALA);
            hasil = Font.getFont(attr);
            CACHE.put(f, hasil);
        }
        return f instanceof UIResource ? new FontUIResource(hasil) : hasil;
    }

    /** Ukuran font semua item menu (klik kanan, sub menu, menu bar): seragam walau di form tertulis 11 atau 12. */
    static final float UKURAN_MENU = 12f;

    /** Font item menu: nama lewat {@link #ubah(Font)}, ukuran selalu {@link #UKURAN_MENU}. */
    static Font ubahMenu(Font f) {
        Font hasil = ubah(f);
        if (hasil == null || !AKTIF || hasil instanceof UIResource || hasil.getSize2D() == UKURAN_MENU * SKALA) {
            return hasil;
        }
        return hasil.deriveFont(UKURAN_MENU * SKALA);
    }

    /** Ukuran font terkecil saat teks dipaskan ke lebar komponen (dikali ukuran asli). */
    static final float PAS_MIN = 0.8f;

    /**
     * Lebar yang dibutuhkan teks + ikon + inset komponen bila memakai font f
     * (rumus sama dengan BasicLabelUI/BasicButtonUI). 0 = tidak bisa diukur (HTML/kosong).
     */
    static int lebarButuh(javax.swing.JComponent c, Font f, String teks, javax.swing.Icon ikon, int jarakIkon, int posisiTeks, java.awt.Insets ins) {
        if (teks == null || teks.isEmpty() || javax.swing.plaf.basic.BasicHTML.isHTMLString(teks)) {
            return 0;
        }
        int w = javax.swing.SwingUtilities.computeStringWidth(c.getFontMetrics(f), teks);
        if (ikon != null) {
            w = posisiTeks == javax.swing.SwingConstants.CENTER ? Math.max(w, ikon.getIconWidth()) : w + ikon.getIconWidth() + jarakIkon;
        }
        return w + ins.left + ins.right;
    }

    /** Font dasar, atau turunannya yang lebih kecil (min PAS_MIN) agar teks muat di lebar. */
    static Font fontPas(Font dasar, int lebar, java.util.function.ToIntFunction<Font> butuh) {
        if (dasar == null || lebar <= 0 || butuh.applyAsInt(dasar) <= lebar) {
            return dasar;
        }
        float min = Math.max(8f, dasar.getSize2D() * PAS_MIN);
        Font pakai = dasar;
        for (float s = dasar.getSize2D() - 0.5f; s >= min; s -= 0.5f) {
            pakai = dasar.deriveFont(s);
            if (butuh.applyAsInt(pakai) <= lebar) {
                break;
            }
        }
        return pakai;
    }

    /** Ganti font judul TitledBorder (juga di dalam CompoundBorder); border yang sama dikembalikan. */
    public static Border ubahBorder(Border b) {
        if (b instanceof TitledBorder) {
            TitledBorder t = (TitledBorder) b;
            if (t.getTitleFont() != null) {
                t.setTitleFont(ubah(t.getTitleFont()));
            }
            ubahBorder(t.getBorder());
        } else if (b instanceof CompoundBorder) {
            ubahBorder(((CompoundBorder) b).getOutsideBorder());
            ubahBorder(((CompoundBorder) b).getInsideBorder());
        }
        return b;
    }

    /**
     * Ganti font bawaan Look and Feel (JOptionPane, tooltip, judul border tanpa
     * font, komponen javax.swing tanpa font sendiri) ke NAMA. Dipanggil sekali
     * di awal aplikasi, sebelum form dibuat.
     */
    public static void pasangDefault() {
        if (!AKTIF) {
            return;
        }
        UIDefaults d = UIManager.getDefaults();
        List<Object> kunci = new ArrayList<>(Collections.list(d.keys()));
        for (Object k : kunci) {
            Object v = d.get(k);
            if (v instanceof Font) {
                UIManager.put(k, ubah((Font) v));
            }
        }
    }
}
