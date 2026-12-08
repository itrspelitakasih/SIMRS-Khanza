/*
 * To change this template, choose Tools | Templates
 * and open the template in the editor.
 */

package widget;

import java.awt.Color;
import javax.swing.JCheckBox;

/**
 *
 * @author dosen3
 */
public class CekBox extends JCheckBox{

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

    // RSPK: bila teks tidak muat di lebar komponen, jarak ikon dirapatkan lalu font dikecilkan
    // sedikit (FontUI.fontPas, min 80%). Ukuran/posisi komponen tetap.
    private java.awt.Font fontDasar;
    private int jarakDasar = -1;
    private boolean sedangPas;

    @Override
    public void setIconTextGap(int jarak) {
        if (!sedangPas) {
            jarakDasar = jarak;
        }
        super.setIconTextGap(jarak);
        pasLebar();
    }

    @Override
    public void setText(String teks) {
        super.setText(teks);
        pasLebar();
    }

    @Override
    public void setBounds(int x, int y, int w, int h) {
        super.setBounds(x, y, w, h);
        pasLebar();
    }

    private void pasLebar() {
        if (sedangPas || fontDasar == null || getWidth() <= 0) {
            return;
        }
        sedangPas = true;
        try {
            if (jarakDasar < 0) {
                jarakDasar = getIconTextGap();
            }
            final javax.swing.Icon ikon = getIcon() != null ? getIcon() : javax.swing.UIManager.getIcon("CheckBox.icon");
            int j = jarakDasar;
            java.awt.Font pakai = fontDasar;
            int lebar = getWidth();
            if (FontUI.lebarButuh(this, fontDasar, getText(), ikon, j, getHorizontalTextPosition(), getInsets()) > lebar) {
                if (j > 2) {
                    j = 2;
                }
                final int jj = j;
                pakai = FontUI.fontPas(fontDasar, lebar, f -> FontUI.lebarButuh(this, f, getText(), ikon, jj, getHorizontalTextPosition(), getInsets()));
            }
            if (getIconTextGap() != j) {
                super.setIconTextGap(j);
            }
            if (!pakai.equals(getFont())) {
                super.setFont(pakai);
            }
        } finally {
            sedangPas = false;
        }
    }


    private static final long serialVersionUID = 1L;

    public CekBox(){
        super();
        setFont(new java.awt.Font("Tahoma", 0, 12));
        //setBackground(new Color(209,209,209));
        //setForeground(new Color(90,90,90));
        setBackground(new Color(255,255,255));
        setForeground(new Color(50,50,50));
        setFocusPainted(false);
        
        this.setBorder(javax.swing.BorderFactory.createLineBorder(new Color(239,244,234)));
        setOpaque(true);
        setSize(WIDTH,23);
    }
}