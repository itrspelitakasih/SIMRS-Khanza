package widget;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.image.BufferedImage;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JMenu;

/**
 * RSPK: menyamakan jarak antar tombol di toolbar dan menu bar halaman utama. Lebar tiap tombol dihitung dari
 * isinya (gambar ikon tanpa tepi transparan + teks) ditambah ruang kiri-kanan yang sama, jadi jarak antar
 * tombol seragam. Tombol yang ditambah belakangan dan teks yang berubah (Log In/Log Out) ikut dihitung.
 */
public final class TataMenu {

    private TataMenu() {}

    /**
     * @param wadah toolbar atau menu bar
     * @param jarak jarak gambar ikon ke teks
     * @param ruang ruang kosong di kiri dan kanan isi tombol
     */
    public static void rapikan(Container wadah, int jarak, int ruang) {
        for (Component c : wadah.getComponents()) {
            pasang(c, jarak, ruang);
        }
        wadah.addContainerListener(new ContainerAdapter() {
            @Override
            public void componentAdded(ContainerEvent e) {
                pasang(e.getChild(), jarak, ruang);
            }
        });
    }

    private static void pasang(Component c, int jarak, int ruang) {
        if (!(c instanceof AbstractButton)) {
            return;
        }
        AbstractButton b = (AbstractButton) c;
        if (b.getClientProperty(TataMenu.class) != null) {
            return;
        }
        b.putClientProperty(TataMenu.class, Boolean.TRUE);
        if (b.getIcon() != null) {
            b.setIcon(new IkonRapat(b.getIcon(), b));
        }
        b.setIconTextGap(jarak);
        if (b instanceof JMenu) {
            b.setBorder(BorderFactory.createEmptyBorder(0, ruang, 0, ruang));
        }
        hitung(b, ruang);
        b.addPropertyChangeListener(AbstractButton.TEXT_CHANGED_PROPERTY, e -> hitung(b, ruang));
    }

    private static void hitung(AbstractButton b, int ruang) {
        FontMetrics fm = b.getFontMetrics(b.getFont());
        String teks = b.getText() == null ? "" : b.getText();
        int isi = fm.stringWidth(teks);
        if (b.getIcon() != null) {
            isi += b.getIcon().getIconWidth() + (teks.isEmpty() ? 0 : b.getIconTextGap());
        }
        b.setPreferredSize(new Dimension(isi + ruang * 2, b.getPreferredSize().height));
        b.revalidate();
    }

    /** Ikon tanpa kolom transparan di kiri-kanan dan tanpa ruang tambahan di bawahnya, supaya sejajar dengan teks. */
    private static final class IkonRapat implements Icon {
        private final Icon asli;
        private int kiri, atas, lebar, tinggi;

        IkonRapat(Icon asli, Component c) {
            this.asli = asli;
            int w = asli.getIconWidth(), h = asli.getIconHeight();
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics g = img.createGraphics();
            asli.paintIcon(c, g, 0, 0);
            g.dispose();
            int x1 = w, x2 = -1, y1 = h, y2 = -1;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((img.getRGB(x, y) >>> 24) > 40) {
                        x1 = Math.min(x1, x);
                        x2 = Math.max(x2, x);
                        y1 = Math.min(y1, y);
                        y2 = Math.max(y2, y);
                    }
                }
            }
            boolean kosong = x2 < 0;
            kiri = kosong ? 0 : x1;
            atas = kosong ? 0 : y1;
            lebar = kosong ? w : x2 - x1 + 1;
            tinggi = kosong ? h : y2 - y1 + 1;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            asli.paintIcon(c, g, x - kiri, y - atas);
        }

        @Override
        public int getIconWidth() {
            return lebar;
        }

        @Override
        public int getIconHeight() {
            return tinggi;
        }
    }
}
