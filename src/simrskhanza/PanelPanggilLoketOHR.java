package simrskhanza;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDB;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/**
 * Panel ringkas Panggil Antrean Loket yang dipasang langsung di area kanan atas
 * FormInput pada DlgReg (Registrasi Periksa Hari Ini).
 *
 * Menggunakan setting/database-extra.xml:
 * - LOKETANTRIAN : nomor loket default PC ini (1..20)
 * - URLAPIOHR    : URL server antrian lokal (mis. http://192.168.1.10/webappsrspk2/antrian)
 * - TOKENAPIOHR  : Bearer token API sesuai Pengaturan Admin Antrian
 */
public class PanelPanggilLoketOHR extends JPanel {
    private static final String LAYANAN_DEFAULT = "pendaftaran";

    private final ObjectMapper mapper = new ObjectMapper();
    private final widget.ComboBox cmbLoket = new widget.ComboBox();
    private final JLabel lblMenunggu = new JLabel("Menunggu: 0", SwingConstants.RIGHT);
    private final JLabel lblNomor = new JLabel("—", SwingConstants.CENTER);
    private final JLabel lblInfo = new JLabel("Siap", SwingConstants.LEFT);

    private final widget.Button btnRefresh = new widget.Button();
    private final widget.Button btnPanggil = new widget.Button();
    private final widget.Button btnUlang = new widget.Button();
    private final widget.Button btnSelesai = new widget.Button();
    private final widget.Button btnLewati = new widget.Button();

    private final Timer pollTimer;
    private int jumlahLoket = 4;
    private int loketAktif = 1;
    private boolean sedangMemuat = false;
    private boolean sedangUbahCombo = false;

    public PanelPanggilLoketOHR() {
        this.loketAktif = parseLoketDefault();
        initUI();

        this.pollTimer = new Timer(5000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (isShowing() && !sedangMemuat) {
                    kirimPerintah("GET", "/api/antrean-loket/status", false);
                }
            }
        });

        addHierarchyListener(new HierarchyListener() {
            @Override
            public void hierarchyChanged(HierarchyEvent e) {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                    if (isShowing()) {
                        pollTimer.start();
                        kirimPerintah("GET", "/api/antrean-loket/status", false);
                    } else {
                        pollTimer.stop();
                    }
                }
            }
        });
    }

    private void initUI() {
        setLayout(new BorderLayout(4, 4));
        setBackground(new Color(248, 250, 252));
        setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(203, 213, 225)),
                "::[ Panggil Antrean Loket ]::",
                javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
                javax.swing.border.TitledBorder.DEFAULT_POSITION,
                new Font("Tahoma", Font.BOLD, 11),
                new Color(30, 58, 138)
        ));

        // Baris 1: Pilih Loket + Counter Menunggu + Refresh
        JPanel rowAtas = new JPanel(new BorderLayout(4, 0));
        rowAtas.setOpaque(false);
        rowAtas.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));

        JPanel kiriAtas = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        kiriAtas.setOpaque(false);
        isiOpsiLoket(jumlahLoket);
        cmbLoket.setPreferredSize(new Dimension(92, 22));
        cmbLoket.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (sedangUbahCombo || cmbLoket.getSelectedIndex() < 0) {
                    return;
                }
                loketAktif = cmbLoket.getSelectedIndex() + 1;
                kirimPerintah("GET", "/api/antrean-loket/status", false);
            }
        });
        kiriAtas.add(cmbLoket);

        btnRefresh.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png")));
        btnRefresh.setToolTipText("Muat ulang status antrean loket");
        btnRefresh.setPreferredSize(new Dimension(26, 22));
        btnRefresh.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("GET", "/api/antrean-loket/status", true);
            }
        });
        kiriAtas.add(btnRefresh);
        rowAtas.add(kiriAtas, BorderLayout.WEST);

        lblMenunggu.setFont(new Font("Tahoma", Font.BOLD, 11));
        lblMenunggu.setForeground(new Color(79, 70, 229));
        rowAtas.add(lblMenunggu, BorderLayout.CENTER);
        add(rowAtas, BorderLayout.NORTH);

        // Baris 2: Nomor Aktif Besar (Kiri) + Tombol Panggil Berikutnya (Kanan)
        JPanel rowTengah = new JPanel(new GridLayout(1, 2, 6, 0));
        rowTengah.setOpaque(false);
        rowTengah.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        JPanel boxNomor = new JPanel(new BorderLayout());
        boxNomor.setBackground(Color.WHITE);
        boxNomor.setBorder(BorderFactory.createLineBorder(new Color(226, 232, 240)));
        lblNomor.setFont(new Font("Tahoma", Font.BOLD, 28));
        lblNomor.setForeground(new Color(29, 78, 216));
        boxNomor.add(lblNomor, BorderLayout.CENTER);
        rowTengah.add(boxNomor);

        btnPanggil.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/42a.png")));
        btnPanggil.setText("Panggil Berikutnya");
        btnPanggil.setMnemonic('L');
        btnPanggil.setToolTipText("Panggil antrean berikutnya ke loket ini (Alt+L)");
        btnPanggil.setFont(new Font("Tahoma", Font.BOLD, 11));
        btnPanggil.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/panggil", true);
            }
        });
        rowTengah.add(btnPanggil);
        add(rowTengah, BorderLayout.CENTER);

        // Baris 3 & 4: Tombol Ulang / Selesai / Lewati + Status Ringkas
        JPanel rowBawah = new JPanel(new BorderLayout(0, 3));
        rowBawah.setOpaque(false);
        rowBawah.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));

        JPanel panelAksi = new JPanel(new GridLayout(1, 3, 5, 0));
        panelAksi.setOpaque(false);
        panelAksi.setPreferredSize(new Dimension(100, 26));

        btnUlang.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png")));
        btnUlang.setText("Ulang");
        btnUlang.setToolTipText("Panggil ulang nomor yang sedang dilayani");
        btnUlang.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/panggil-ulang", true);
            }
        });

        btnSelesai.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png")));
        btnSelesai.setText("Selesai");
        btnSelesai.setToolTipText("Tandai antrean saat ini selesai dilayani");
        btnSelesai.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/selesai", true);
            }
        });

        btnLewati.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Cancel-2-16x16.png")));
        btnLewati.setText("Lewati");
        btnLewati.setToolTipText("Lewati nomor antrean saat ini");
        btnLewati.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/lewati", true);
            }
        });

        panelAksi.add(btnUlang);
        panelAksi.add(btnSelesai);
        panelAksi.add(btnLewati);
        rowBawah.add(panelAksi, BorderLayout.CENTER);

        lblInfo.setFont(new Font("Tahoma", Font.PLAIN, 10));
        lblInfo.setForeground(new Color(100, 116, 139));
        rowBawah.add(lblInfo, BorderLayout.SOUTH);

        add(rowBawah, BorderLayout.SOUTH);
        setTombolAktif(true, false);
    }

    private void isiOpsiLoket(int total) {
        int aman = Math.max(1, Math.min(total, 20));
        if (loketAktif > aman) {
            loketAktif = aman;
        }
        sedangUbahCombo = true;
        cmbLoket.removeAllItems();
        for (int i = 1; i <= aman; i++) {
            cmbLoket.addItem("Loket " + i);
        }
        cmbLoket.setSelectedIndex(loketAktif - 1);
        sedangUbahCombo = false;
    }

    private int parseLoketDefault() {
        try {
            int nilai = Integer.parseInt(koneksiDB.LOKETANTRIAN());
            return Math.max(1, Math.min(nilai, 20));
        } catch (Exception e) {
            return 1;
        }
    }

    private void setTombolAktif(boolean aktif, boolean adaSedang) {
        btnPanggil.setEnabled(aktif);
        btnRefresh.setEnabled(aktif);
        btnUlang.setEnabled(aktif && adaSedang);
        btnSelesai.setEnabled(aktif && adaSedang);
        btnLewati.setEnabled(aktif && adaSedang);
    }

    private static String teksJson(JsonNode parent, String field, String fallback) {
        if (parent == null || parent.isMissingNode() || parent.isNull()) {
            return fallback;
        }
        JsonNode n = parent.path(field);
        if (n.isMissingNode() || n.isNull()) {
            return fallback;
        }
        String val = n.asText();
        return (val == null || val.isEmpty()) ? fallback : val;
    }

    private void kirimPerintah(final String method, final String endpoint, final boolean tampilkanPesan) {
        final String baseUrl = koneksiDB.URLAPIOHR();
        final String token = koneksiDB.TOKENAPIOHR();

        if (baseUrl.isEmpty() || token.isEmpty()) {
            lblInfo.setText("Isi URLAPIOHR & TOKENAPIOHR di setting/database-extra.xml");
            if (tampilkanPesan) {
                JOptionPane.showMessageDialog(
                        this,
                        "Isi URLAPIOHR dan TOKENAPIOHR terlebih dahulu pada file setting/database-extra.xml.",
                        "Pengaturan Antrean Loket",
                        JOptionPane.WARNING_MESSAGE
                );
            }
            return;
        }

        sedangMemuat = true;
        if (tampilkanPesan) {
            lblInfo.setText("Menghubungi server antrian...");
            setTombolAktif(false, false);
        }

        final int loketDipilih = loketAktif;

        new SwingWorker<JsonNode, Void>() {
            private String errorText = null;

            @Override
            protected JsonNode doInBackground() {
                HttpURLConnection conn = null;
                try {
                    String cleanBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
                    String fullUrl = cleanBase + endpoint;
                    if ("GET".equals(method)) {
                        fullUrl += "?layanan=" + LAYANAN_DEFAULT + "&loket=" + loketDipilih;
                    }

                    conn = (HttpURLConnection) new URL(fullUrl).openConnection();
                    conn.setRequestMethod(method);
                    conn.setConnectTimeout(4000);
                    conn.setReadTimeout(6000);
                    conn.setRequestProperty("Accept", "application/json");
                    conn.setRequestProperty("Authorization", "Bearer " + token);

                    if ("POST".equals(method)) {
                        conn.setDoOutput(true);
                        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                        String payload = "{\"layanan\":\"" + LAYANAN_DEFAULT + "\",\"loket\":" + loketDipilih + "}";
                        try (OutputStream os = conn.getOutputStream()) {
                            os.write(payload.getBytes(StandardCharsets.UTF_8));
                        }
                    }

                    int status = conn.getResponseCode();
                    InputStream is = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
                    StringBuilder sb = new StringBuilder();
                    if (is != null) {
                        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = br.readLine()) != null) {
                                sb.append(line);
                            }
                        }
                    }

                    if (status == 401) {
                        errorText = "Token API tidak valid (HTTP 401). Cek TOKENAPIOHR.";
                        return null;
                    }
                    if (status < 200 || status >= 300) {
                        errorText = "Server antrian HTTP " + status;
                        return null;
                    }

                    return mapper.readTree(sb.toString());
                } catch (Exception ex) {
                    errorText = "Gagal terhubung ke server antrian.";
                    return null;
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }

            @Override
            protected void done() {
                sedangMemuat = false;
                try {
                    JsonNode root = get();
                    if (root == null) {
                        lblInfo.setText(errorText != null ? errorText : "Gagal memuat status.");
                        setTombolAktif(true, false);
                        if (tampilkanPesan && errorText != null && !"GET".equals(method)) {
                            JOptionPane.showMessageDialog(PanelPanggilLoketOHR.this, errorText, "Antrean Loket", JOptionPane.ERROR_MESSAGE);
                        }
                        return;
                    }

                    int serverJumlahLoket = root.path("jumlah_loket").asInt(jumlahLoket);
                    if (serverJumlahLoket != jumlahLoket && serverJumlahLoket >= 1) {
                        jumlahLoket = serverJumlahLoket;
                        isiOpsiLoket(jumlahLoket);
                    }

                    int menunggu = root.path("menunggu").asInt(0);
                    lblMenunggu.setText("Menunggu: " + menunggu);

                    JsonNode sedang = root.path("sedang");
                    boolean adaSedang = !sedang.isMissingNode() && !sedang.isNull();
                    if (adaSedang) {
                        lblNomor.setText(teksJson(sedang, "kode", "-"));
                        int panggilKe = sedang.path("panggil_ke").asInt(1);
                        String info = "Loket " + sedang.path("loket").asInt(loketAktif)
                                + (panggilKe > 1 ? " (" + panggilKe + "x)" : "");
                        String nama = teksJson(sedang, "nama", "");
                        if (!nama.isEmpty()) {
                            info += " - " + nama;
                        }
                        lblInfo.setText(tampilkanPesan ? teksJson(root, "message", info) : info);
                    } else {
                        lblNomor.setText("-");
                        lblInfo.setText(tampilkanPesan ? teksJson(root, "message", "Belum ada panggilan") : "Loket " + loketAktif + " siap");
                    }

                    setTombolAktif(true, adaSedang);
                } catch (Exception ex) {
                    lblInfo.setText("Gagal membaca respons antrian.");
                    setTombolAktif(true, false);
                }
            }
        }.execute();
    }
}
