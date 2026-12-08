
package widget;

import java.awt.Color;
import javax.swing.JTextField;

/**
 *
 * @author usu
 */
public class TextBox2 extends JTextField {

    // RSPK: font & judul border diatur terpusat di widget.FontUI
    @Override
    public void setFont(java.awt.Font f) {
        super.setFont(FontUI.ubah(f));
    }

    @Override
    public void setBorder(javax.swing.border.Border b) {
        super.setBorder(FontUI.ubahBorder(b));
    }

    public TextBox2() {
        super();
        setFont(new java.awt.Font("Tahoma", 0, 12));        
        setSelectionColor(new Color(255,255,255));
        setSelectedTextColor(new Color(255,0,0));
        setForeground(new Color(50,50,50));
        setBackground(new Color(255,255,255));
        setHorizontalAlignment(LEFT);
        setSize(WIDTH,23);
    }
}
