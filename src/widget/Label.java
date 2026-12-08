package widget;

import java.awt.Color;
import java.awt.Font;

/**
 *
 * @author usu
 */
public class Label extends usu.widget.Label {

    /*
     * Serial version UID
     */
    private static final long serialVersionUID = 1L;

    // RSPK: font dasar dari form; bila teks tidak muat di lebar label, font dikecilkan
    // sedikit (lihat FontUI.fontPas) agar tidak terpotong "...". Ukuran/posisi label tetap.
    private Font fontDasar;
    private boolean sedangPas;

    public Label() {
        super();
        //setForeground(new Color(90,90,90));
        setForeground(new Color(50,50,50));
        setFont(new java.awt.Font("Tahoma", 0, 12));

        setHorizontalAlignment(RIGHT);
        setVerticalAlignment(CENTER);
        setHorizontalTextPosition(CENTER);
        setVerticalTextPosition(CENTER);
    }

    // RSPK: font & judul border diatur terpusat di widget.FontUI
    @Override
    public void setFont(java.awt.Font f) {
        fontDasar = FontUI.ubah(f);
        super.setFont(fontDasar);
        pasLebar();
    }

    @Override
    public void setBorder(javax.swing.border.Border b) {
        super.setBorder(FontUI.ubahBorder(b));
    }

    @Override
    public void setText(String teks) {
        super.setText(teks);
        pasLebar();
    }

    @Override
    public void setIcon(javax.swing.Icon ikon) {
        super.setIcon(ikon);
        pasLebar();
    }

    @Override
    public void setBounds(int x, int y, int w, int h) {
        super.setBounds(x, y, w, h);
        pasLebar();
    }

    private int butuh(Font f) {
        return FontUI.lebarButuh(this, f, getText(), getIcon(), getIconTextGap(), getHorizontalTextPosition(), getInsets());
    }

    private void pasLebar() {
        if (sedangPas || fontDasar == null || getWidth() <= 0) {
            return;
        }
        sedangPas = true;
        try {
            Font pakai = FontUI.fontPas(fontDasar, getWidth(), this::butuh);
            if (!pakai.equals(getFont())) {
                super.setFont(pakai);
            }
        } finally {
            sedangPas = false;
        }
    }
}
