package widget;

import java.awt.Color;
import java.awt.Font;
import java.awt.Insets;

public class Button extends usu.widget.ButtonGlass {

    private static final long serialVersionUID = 1L;

    // RSPK: bila teks tidak muat di lebar tombol (mis. tombol bawah Simpan/Baru/Ganti/Hapus di Ubuntu),
    // margin kiri-kanan & jarak ikon dirapatkan dulu, baru font dikecilkan sedikit (FontUI.fontPas).
    // Ukuran/posisi tombol tetap sehingga tata letak form tidak berubah.
    private Font fontDasar;
    private Insets marginDasar;
    private int jarakDasar = -1;
    private boolean sedangPas;

    public Button() {
        super();
        setFont(new java.awt.Font("Tahoma", 1, 11));
        setForeground(new Color(50,50,50));
        setGlassColor(new Color(240,245,240));
        setMargin(new Insets(2, 7, 2, 7));
        setIconTextGap(4);
        setRoundRect(true);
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
    public void setMargin(Insets m) {
        if (!sedangPas) {
            marginDasar = m;
        }
        super.setMargin(m);
        pasLebar();
    }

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
    public void setIcon(javax.swing.Icon ikon) {
        super.setIcon(ikon);
        pasLebar();
    }

    @Override
    public void setBounds(int x, int y, int w, int h) {
        super.setBounds(x, y, w, h);
        pasLebar();
    }

    /** Lebar butuh dengan font f, margin m dan jarak ikon j (inset border tetap, margin diganti m). */
    private int butuh(Font f, Insets m, int j) {
        Insets ins = getInsets();
        Insets kini = getMargin();
        if (kini != null && m != null) {
            ins = new Insets(ins.top, ins.left - kini.left + m.left, ins.bottom, ins.right - kini.right + m.right);
        }
        return FontUI.lebarButuh(this, f, getText(), getIcon(), j, getHorizontalTextPosition(), ins);
    }

    private void pasLebar() {
        if (sedangPas || fontDasar == null || getWidth() <= 0) {
            return;
        }
        sedangPas = true;
        try {
            // hitung keadaan akhir dulu (dari keadaan asli), terapkan hanya bila berbeda: tidak memicu layout berulang
            Insets m = marginDasar != null ? marginDasar : getMargin();
            int j = jarakDasar >= 0 ? jarakDasar : getIconTextGap();
            Font pakai = fontDasar;
            int lebar = getWidth();
            if (butuh(fontDasar, m, j) > lebar) {
                // 1. rapatkan margin kiri-kanan & jarak ikon
                if (m != null && (m.left > 1 || m.right > 1)) {
                    m = new Insets(m.top, 1, m.bottom, 1);
                }
                if (getIcon() != null && j > 2) {
                    j = 2;
                }
                // 2. masih tidak muat: kecilkan font sedikit
                final Insets mm = m;
                final int jj = j;
                pakai = FontUI.fontPas(fontDasar, lebar, f -> butuh(f, mm, jj));
            }
            if (m != null && !m.equals(getMargin())) {
                super.setMargin(m);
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
}
