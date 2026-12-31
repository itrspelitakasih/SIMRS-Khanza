package widget;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import javax.swing.GrayFilter;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import usu.widget.glass.ButtonImageReflection;

/**
 *
 * @author usu
 */
public class ButtonBig extends ButtonImageReflection {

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
     * Serial version UID
     */
    private static final long serialVersionUID = 1L;

    public ButtonBig() {
        super();
        setForeground(new Color(50,50,50));
        setFont(new java.awt.Font("Tahoma", 0, 12));
    }

    // RSPK: pantulan bayangan di bawah ikon dimatikan. Induk hanya membuat pantulan untuk ImageIcon,
    // jadi ikon dibungkus Icon biasa; JARAK_TEKS mengganti ruang bekas pantulan di atas teks.
    private static final int JARAK_TEKS = 8;

    @Override
    public void setIcon(Icon ikon) {
        super.setIcon(ikon instanceof ImageIcon ? new IkonPolos((ImageIcon) ikon) : ikon);
    }

    private static class IkonPolos implements Icon {
        private final ImageIcon gambar;
        private ImageIcon abu; // untuk tombol nonaktif, dibuat saat pertama diperlukan

        IkonPolos(ImageIcon gambar) {
            this.gambar = gambar;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            if (c != null && !c.isEnabled()) {
                if (abu == null) {
                    abu = new ImageIcon(GrayFilter.createDisabledImage(gambar.getImage()));
                }
                abu.paintIcon(c, g, x, y);
            } else {
                gambar.paintIcon(c, g, x, y);
            }
        }

        @Override
        public int getIconWidth() {
            return gambar.getIconWidth();
        }

        @Override
        public int getIconHeight() {
            int tinggi = gambar.getIconHeight();
            return tinggi <= 16 ? tinggi : tinggi + JARAK_TEKS; // ikon kecil (lonceng di bar status) sejajar teks
        }
    }
}
