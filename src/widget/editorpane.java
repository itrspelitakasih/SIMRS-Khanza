package widget;

import java.awt.Color;
import java.awt.Container;
import java.awt.Font;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.regex.Pattern;
import javax.swing.JEditorPane;
import javax.swing.JViewport;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.text.Caret;

public class editorpane extends JEditorPane {

    // RSPK: font & judul border diatur terpusat di widget.FontUI
    @Override
    public void setFont(java.awt.Font f) {
        super.setFont(FontUI.ubah(f));
    }

    @Override
    public void setBorder(javax.swing.border.Border b) {
        super.setBorder(FontUI.ubahBorder(b));
    }

    /*
     * RSPK: isi HTML (riwayat, MCU, surat, dst.) memakai font yang ditulis di HTML/CSS bawaan Khanza (mis.
     * "font: 8.5px Arial", face='Arial'). Font itu diganti ke font UI (widget.FontUI) saat ditampilkan:
     * HTMLEditorKit biasa ditukar dengan KitFontUI yang dokumennya memakai GayaFontUI. Teks/HTML yang
     * diambil lewat getText() (untuk cetak/ekspor) tidak berubah, hanya tampilan di layar.
     * Font yang bukan daftar FontUI (mis. Consolas/monospace, Serif) tidak disentuh.
     */
    @Override
    public void setEditorKit(javax.swing.text.EditorKit kit) {
        if (kit != null && kit.getClass() == javax.swing.text.html.HTMLEditorKit.class) {
            kit = new KitFontUI();
        }
        super.setEditorKit(kit);
    }

    @Override
    public void setDocument(javax.swing.text.Document doc) {
        // Pola Khanza: doc = kit.createDefaultDocument() dari HTMLEditorKit biasa lalu setDocument(doc):
        // dokumen HTML kosong itu ditukar dengan dokumen KitFontUI (tidak ada yang menulis langsung ke doc lama).
        if (doc instanceof javax.swing.text.html.HTMLDocument
                && !(((javax.swing.text.html.HTMLDocument) doc).getStyleSheet() instanceof GayaFontUI)
                && doc.getLength() == 0
                && getEditorKit() instanceof KitFontUI) {
            doc = getEditorKit().createDefaultDocument();
        }
        super.setDocument(doc);
    }

    /** StyleSheet dokumen: font hasil CSS dilewatkan ke FontUI (Arial, Verdana, SansSerif, ... -> Tahoma). */
    static final class GayaFontUI extends javax.swing.text.html.StyleSheet {
        private static final long serialVersionUID = 1L;

        @Override
        public Font getFont(javax.swing.text.AttributeSet a) {
            return FontUI.ubah(super.getFont(a));
        }
    }

    /** HTMLEditorKit yang membuat dokumen dengan GayaFontUI (sama dengan HTMLEditorKit.createDefaultDocument). */
    static final class KitFontUI extends javax.swing.text.html.HTMLEditorKit {
        private static final long serialVersionUID = 1L;

        @Override
        public javax.swing.text.Document createDefaultDocument() {
            GayaFontUI ss = new GayaFontUI();
            ss.addStyleSheet(getStyleSheet());
            javax.swing.text.html.HTMLDocument doc = new javax.swing.text.html.HTMLDocument(ss);
            doc.setParser(getParser());
            doc.setAsynchronousLoadPriority(4);
            doc.setTokenThreshold(100);
            return doc;
        }
    }

    private static final long serialVersionUID = 2L;

    static final Color AKSEN   = new Color(30, 120, 210);
    static final Color GARIS   = new Color(239, 244, 234);   
    static final Color TEKS    = new Color(50, 50, 50);

    private static final Border PADDING         = new EmptyBorder(6, 8, 6, 8);
    private static final Border BORDER_MANDIRI  = new CompoundBorder(new LineBorder(GARIS), PADDING);
    private static final int    KEDIP_CARET     = 500;
    private static final Pattern LEBIH_KECIL    = Pattern.compile("<(?=[\\s\\d=])");

    public editorpane() {
        super();
        setFont(new Font("Tahoma", Font.PLAIN, 12));   // RSPK: font 12
        setForeground(TEKS);
        setBackground(Color.WHITE);
        setSelectionColor(new Color(0xCFE3F7));
        setSelectedTextColor(new Color(0x0B2E55));
        setCaretColor(AKSEN);
        setBorder(BORDER_MANDIRI);

        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);

        aturCaret();
        addPropertyChangeListener("editable", new PropertyChangeListener() {
            @Override
            public void propertyChange(PropertyChangeEvent e) {
                aturCaret();
            }
        });
    }

    private void aturCaret() {
        Caret c = getCaret();
        if (c == null) {
            return;
        }
        if (isEditable()) {
            c.setBlinkRate(KEDIP_CARET);
            c.setVisible(hasFocus());
        } else {
            c.setBlinkRate(0);
            c.setVisible(false);
        }
    }

    @Override
    public void setText(String t) {
        if (t != null && "text/html".equals(getContentType())) {
            t = LEBIH_KECIL.matcher(t).replaceAll("&lt;");
        }
        super.setText(t);
    }

    @Override
    public void setCaret(Caret c) {
        super.setCaret(c);
        aturCaret();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        Container p = getParent();
        if (p instanceof JViewport) {
            if (getBorder() == BORDER_MANDIRI) {
                setBorder(PADDING);
            }
        } else if (getBorder() == PADDING) {
            setBorder(BORDER_MANDIRI);
        }
    }
}