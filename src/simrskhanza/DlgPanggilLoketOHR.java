package simrskhanza;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fungsi.koneksiDB;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;

/**
 * Dialog ringkas (non-modal) pemicu panggilan Antrean Loket OHR langsung dari
 * menu Registrasi (DlgReg) SIMRS Khanza.
 *
 * Konfigurasi di setting/database-extra.xml:
 * - LOKETANTRIAN : nomor loket bawaan PC ini (mis. 1, 2, 3)
 * - URLAPIOHR    : alamat server OHR Mobile (mis. http://192.168.1.10:8000 atau https://apps.rspelitakasih.id)
 * - TOKENAPIOHR  : samakan dengan ANTRIAN_API_TOKEN di .env OHR Mobile
 */
public class DlgPanggilLoketOHR extends JDialog {
    private static final String LAYANAN_DEFAULT = "pendaftaran";

    private final ObjectMapper mapper = new ObjectMapper();
    private final widget.ComboBox cmbLoket = new widget.ComboBox();
    private final JLabel lblNomor = new JLabel("—", SwingConstants.CENTER);
    private final JLabel lblDetail = new JLabel("Memuat status antrean...", SwingConstants.CENTER);
    private final JLabel lblStatistik = new JLabel("Menunggu: 0   |   Selesai: 0   |   Dilewati: 0", SwingConstants.CENTER);
    private final JLabel lblPesan = new JLabel("Siap", SwingConstants.LEFT);

    private final widget.Button btnPanggil = new widget.Button();
    private final widget.Button btnUlang = new widget.Button();
    private final widget.Button btnSelesai = new widget.Button();
    private final widget.Button btnLewati = new widget.Button();
    private final widget.Button btnRefresh = new widget.Button();
    private final widget.Button btnTutup = new widget.Button();

    private final Timer pollTimer;
    private int jumlahLoket = 4;
    private int loketAktif = 1;
    private boolean sedangMemuat = false;
    private boolean sedangUbahCombo = false;

    public DlgPanggilLoketOHR(Frame parent) {
        super(parent, "Panggil Antrean Loket OHR", false);
        this.loketAktif = parseLoketDefault();
        initUI();

        this.pollTimer = new Timer(5000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (isVisible() && !sedangMemuat) {
                    kirimPerintah("GET", "/api/antrean-loket/status", false);
                }
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                pollTimer.stop();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                pollTimer.stop();
            }
        });
    }

    public void tampilkan() {
        if (!isVisible()) {
            setLocationRelativeTo(getOwner());
            setVisible(true);
        } else {
            toFront();
            requestFocus();
        }
        pollTimer.start();
        kirimPerintah("GET", "/api/antrean-loket/status", true);
    }

    private void initUI() {
        setDefaultCloseOperation(JDialog.HIDE_ON_CLOSE);
        setSize(450, 340);
        setResizable(false);

        widget.InternalFrame frame = new widget.InternalFrame();
        frame.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(220, 225, 230)),
                "::[ Panggil Antrean Loket OHR ]::",
                javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION,
                javax.swing.border.TitledBorder.DEFAULT_POSITION,
                new Font("Tahoma", Font.PLAIN, 11),
                new Color(50, 50, 50)
        ));
        frame.setLayout(new BorderLayout(6, 6));

        // Bagian Atas: Pilihan Loket + Refresh
        widget.panelisi panelAtas = new widget.panelisi();
        panelAtas.setLayout(new FlowLayout(FlowLayout.LEFT, 8, 6));
        widget.Label lblLoket = new widget.Label();
        lblLoket.setText("Loket Saya :");
        lblLoket.setPreferredSize(new Dimension(75, 24));
        panelAtas.add(lblLoket);

        isiOpsiLoket(jumlahLoket);
        cmbLoket.setPreferredSize(new Dimension(130, 26));
        cmbLoket.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (sedangUbahCombo || cmbLoket.getSelectedIndex() < 0) {
                    return;
                }
                loketAktif = cmbLoket.getSelectedIndex() + 1;
                kirimPerintah("GET", "/api/antrean-loket/status", true);
            }
        });
        panelAtas.add(cmbLoket);

        btnRefresh.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png")));
        btnRefresh.setText("Muat Ulang");
        btnRefresh.setPreferredSize(new Dimension(110, 26));
        btnRefresh.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("GET", "/api/antrean-loket/status", true);
            }
        });
        panelAtas.add(btnRefresh);
        frame.add(panelAtas, BorderLayout.PAGE_START);

        // Bagian Tengah: Nomor Sedang Dilayani + Statistik
        JPanel panelTengah = new JPanel(new BorderLayout(4, 6));
        panelTengah.setBackground(new Color(248, 250, 252));
        panelTengah.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));

        JLabel lblJudulNomor = new JLabel("SEDANG DILAYANI", SwingConstants.CENTER);
        lblJudulNomor.setFont(new Font("Tahoma", Font.BOLD, 11));
        lblJudulNomor.setForeground(new Color(100, 116, 139));
        panelTengah.add(lblJudulNomor, BorderLayout.PAGE_START);

        JPanel panelAngka = new JPanel(new BorderLayout(2, 4));
        panelAngka.setOpaque(false);
        lblNomor.setFont(new Font("Tahoma", Font.BOLD, 44));
        lblNomor.setForeground(new Color(37, 99, 235));
        panelAngka.add(lblNomor, BorderLayout.CENTER);

        lblDetail.setFont(new Font("Tahoma", Font.PLAIN, 12));
        lblDetail.setForeground(new Color(71, 85, 105));
        panelAngka.add(lblDetail, BorderLayout.PAGE_END);
        panelTengah.add(panelAngka, BorderLayout.CENTER);

        lblStatistik.setFont(new Font("Tahoma", Font.BOLD, 12));
        lblStatistik.setForeground(new Color(30, 41, 59));
        lblStatistik.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(226, 232, 240)));
        lblStatistik.setPreferredSize(new Dimension(100, 26));
        panelTengah.add(lblStatistik, BorderLayout.PAGE_END);

        frame.add(panelTengah, BorderLayout.CENTER);

        // Bagian Bawah: Tombol Aksi + Status Bar
        JPanel panelBawah = new JPanel(new BorderLayout(4, 6));
        panelBawah.setOpaque(false);

        JPanel panelTombol = new JPanel(new GridLayout(2, 3, 6, 6));
        panelTombol.setOpaque(false);

        btnPanggil.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/42a.png")));
        btnPanggil.setText("Panggil Berikutnya");
        btnPanggil.setToolTipText("Panggil nomor antrean berikutnya ke loket ini");
        btnPanggil.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/panggil", true);
            }
        });

        btnUlang.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png")));
        btnUlang.setText("Panggil Ulang");
        btnUlang.setToolTipText("Ulangi panggilan suara & popup TV untuk nomor saat ini");
        btnUlang.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/panggil-ulang", true);
            }
        });

        btnSelesai.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png")));
        btnSelesai.setText("Selesai");
        btnSelesai.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/selesai", true);
            }
        });

        btnLewati.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Cancel-2-16x16.png")));
        btnLewati.setText("Lewati");
        btnLewati.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                kirimPerintah("POST", "/api/antrean-loket/lewati", true);
            }
        });

        btnTutup.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png")));
        btnTutup.setText("Tutup");
        btnTutup.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                pollTimer.stop();
                setVisible(false);
            }
        });

        panelTombol.add(btnPanggil);
        panelTombol.add(btnUlang);
        panelTombol.add(btnSelesai);
        panelTombol.add(btnLewati);
        panelTombol.add(new JLabel(""));
        panelTombol.add(btnTutup);
        panelBawah.add(panelTombol, BorderLayout.CENTER);

        lblPesan.setFont(new Font("Tahoma", Font.PLAIN, 11));
        lblPesan.setForeground(new Color(71, 85, 105));
        lblPesan.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        panelBawah.add(lblPesan, BorderLayout.PAGE_END);

        frame.add(panelBawah, BorderLayout.PAGE_END);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(frame, BorderLayout.CENTER);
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
            lblDetail.setText("URLAPIOHR / TOKENAPIOHR belum diisi di setting/database-extra.xml");
            lblPesan.setText("Konfigurasi OHR belum lengkap.");
            if (tampilkanPesan) {
                JOptionPane.showMessageDialog(
                        this,
                        "Isi URLAPIOHR dan TOKENAPIOHR terlebih dahulu pada file setting/database-extra.xml.\n"
                                + "Samakan TOKENAPIOHR dengan ANTRIAN_API_TOKEN di .env OHR Mobile.",
                        "Pengaturan OHR Belum Lengkap",
                        JOptionPane.WARNING_MESSAGE
                );
            }
            return;
        }

        sedangMemuat = true;
        if (tampilkanPesan) {
            lblPesan.setText("Menghubungi server OHR...");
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
                    conn.setConnectTimeout(5000);
                    conn.setReadTimeout(7000);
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
                        errorText = "Token API OHR tidak valid (HTTP 401). Periksa TOKENAPIOHR di setting/database-extra.xml.";
                        return null;
                    }

                    if (status < 200 || status >= 300) {
                        errorText = "Server OHR mengembalikan HTTP " + status;
                        return null;
                    }

                    return mapper.readTree(sb.toString());
                } catch (Exception ex) {
                    errorText = "Gagal terhubung ke OHR: " + ex.getMessage();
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
                        lblPesan.setText(errorText != null ? errorText : "Gagal memuat status antrean.");
                        setTombolAktif(true, false);
                        if (tampilkanPesan && errorText != null && !"GET".equals(method)) {
                            JOptionPane.showMessageDialog(DlgPanggilLoketOHR.this, errorText, "Antrean Loket OHR", JOptionPane.ERROR_MESSAGE);
                        }
                        return;
                    }

                    int serverJumlahLoket = root.path("jumlah_loket").asInt(jumlahLoket);
                    if (serverJumlahLoket != jumlahLoket && serverJumlahLoket >= 1) {
                        jumlahLoket = serverJumlahLoket;
                        isiOpsiLoket(jumlahLoket);
                    }

                    int menunggu = root.path("menunggu").asInt(0);
                    int selesai = root.path("selesai").asInt(0);
                    int dilewati = root.path("dilewati").asInt(0);
                    lblStatistik.setText("Menunggu: " + menunggu + "   |   Selesai: " + selesai + "   |   Dilewati: " + dilewati);

                    JsonNode sedang = root.path("sedang");
                    boolean adaSedang = !sedang.isMissingNode() && !sedang.isNull();
                    if (adaSedang) {
                        lblNomor.setText(teksJson(sedang, "kode", "-"));
                        String nama = teksJson(sedang, "nama", "");
                        String rm = teksJson(sedang, "no_rkm_medis", "");
                        int panggilKe = sedang.path("panggil_ke").asInt(1);
                        String info = (nama.isEmpty() ? "Tanpa nama" : nama)
                                + (rm.isEmpty() ? "" : " - RM " + rm)
                                + " - Loket " + sedang.path("loket").asInt(loketAktif)
                                + (panggilKe > 1 ? " (" + panggilKe + "x)" : "");
                        lblDetail.setText(info);
                    } else {
                        lblNomor.setText("-");
                        lblDetail.setText("Belum ada nomor yang dipanggil di Loket " + loketAktif);
                    }

                    if (tampilkanPesan) {
                        lblPesan.setText(teksJson(root, "message", "Siap"));
                    }
                    setTombolAktif(true, adaSedang);
                } catch (Exception ex) {
                    lblPesan.setText("Kesalahan membaca respons OHR: " + ex.getMessage());
                    setTombolAktif(true, false);
                }
            }
        }.execute();
    }
}
