package widget;

import java.awt.Color;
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
}
