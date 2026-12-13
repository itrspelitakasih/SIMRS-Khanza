package komunikasi;

import fungsi.PengaturanRSPK;
import fungsi.TelegramHapus;
import fungsi.akses;
import fungsi.koneksiDB;
import fungsi.koneksiDBWa;
import java.awt.Image;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.ImageIcon;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

/**
 * RSPK: Pengaturan WA (server GOWA, device WA tiap komputer dengan scan QR / kode pairing) dan laporan
 * penghapusan data ke Telegram. Menggantikan setting GOWA_* di setting/database-extra.xml; nilai disimpan
 * di DB lewat fungsi.PengaturanRSPK (password & token terenkripsi). Hanya Admin Utama.
 */
public class DlgSetWATelegram extends javax.swing.JDialog {
    private final DefaultTableModel tabMode;
    private final Timer pemantau;
    private long qrBerakhir = 0;
    private int qrPutaran = 0;
    private boolean menungguLogin = false, sibuk = false;

    /** Creates new form DlgSetWATelegram
     * @param parent
     * @param modal */
    public DlgSetWATelegram(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        tabMode = new DefaultTableModel(null, new Object[]{"Komputer", "Device ID", "Keterangan", "Status", "Nomor WA", "Diubah"}) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        tbKomputer.setModel(tabMode);
        int[] lebar = {170, 150, 150, 110, 150, 130};
        for (int i = 0; i < lebar.length; i++) {
            tbKomputer.getColumnModel().getColumn(i).setPreferredWidth(lebar[i]);
        }
        tbKomputer.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_OFF);
        LblInfoServer.setText("<html><div style='width:450px'>Semua komputer memakai server ini. Komputer yang sudah scan WA sendiri (tab WA Komputer Ini) "
                + "mengirim dari nomornya sendiri; komputer lain memakai GOWA_DEVICE_ID di setting komputernya "
                + "(wa_rana/wa_poli dari paket update), dan bila kosong memakai Device Default.<br>"
                + "Bila belum disimpan di sini, aplikasi tetap membaca setting/database-extra.xml.</div></html>");
        LblInfoTele.setText("<html><div style='width:450px'>Setiap penghapusan data (kecuali tabel di atas) dilaporkan ke Telegram: waktu, petugas, komputer, "
                + "tabel dan kunci data (No.Rawat/No.RM dsb), TANPA nama pasien. Dikirim berkelompok tiap 10 detik; "
                + "bila internet putus disimpan dulu lalu dikirim ulang.</div></html>");
        pemantau = new Timer(3000, e -> pantauLogin());
        pemantau.setRepeats(true);
        tampil();
        if (!adminUtama()) {
            TabPengaturan.setEnabled(false);
            BtnSimpan.setEnabled(false);
        }
    }

    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        internalFrame1 = new widget.InternalFrame();
        TabPengaturan = new widget.TabPane();
        panelServer = new widget.panelisi();
        label1 = new widget.Label();
        TUrl = new widget.TextBox();
        label2 = new widget.Label();
        TUser = new widget.TextBox();
        label3 = new widget.Label();
        TPass = new widget.PasswordBox();
        label4 = new widget.Label();
        TDeviceDefault = new widget.TextBox();
        LblSumber = new widget.Label();
        BtnTesServer = new widget.Button();
        LblInfoServer = new widget.Label();
        panelKomputer = new widget.panelisi();
        label5 = new widget.Label();
        LblKomputer = new widget.Label();
        label6 = new widget.Label();
        TDevice = new widget.TextBox();
        label7 = new widget.Label();
        TKeterangan = new widget.TextBox();
        label8 = new widget.Label();
        LblStatus = new widget.Label();
        label9 = new widget.Label();
        LblNomor = new widget.Label();
        BtnScanQR = new widget.Button();
        BtnCekStatus = new widget.Button();
        label10 = new widget.Label();
        THP = new widget.TextBox();
        BtnKodePairing = new widget.Button();
        LblKodePairing = new widget.Label();
        BtnSambungUlang = new widget.Button();
        BtnLogout = new widget.Button();
        BtnPakaiDefault = new widget.Button();
        LblQR = new widget.Label();
        LblQRInfo = new widget.Label();
        panelDaftar = new widget.panelisi();
        Scroll1 = new widget.ScrollPane();
        tbKomputer = new widget.Table();
        panelDaftarBawah = new widget.panelisi();
        BtnTampilDaftar = new widget.Button();
        BtnHapusTautan = new widget.Button();
        panelTelegram = new widget.panelisi();
        label11 = new widget.Label();
        CmbTeleAktif = new widget.ComboBox();
        label12 = new widget.Label();
        TToken = new widget.PasswordBox();
        label13 = new widget.Label();
        TChatId = new widget.TextBox();
        label14 = new widget.Label();
        ScrollKecuali = new widget.ScrollPane();
        TKecuali = new widget.TextArea();
        LblInfoTele = new widget.Label();
        BtnTesTele = new widget.Button();
        panelBawah = new widget.panelisi();
        BtnSimpan = new widget.Button();
        BtnKeluar = new widget.Button();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Pengaturan WA & Telegram ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setPreferredSize(new java.awt.Dimension(780, 540));
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        TabPengaturan.setBackground(new java.awt.Color(255, 255, 253));
        TabPengaturan.setFont(new java.awt.Font("Tahoma", 0, 11)); // NOI18N
        TabPengaturan.setName("TabPengaturan"); // NOI18N
        panelServer.setName("panelServer"); // NOI18N
        panelServer.setLayout(null);

        label1.setText("Alamat Server :");
        label1.setName("label1"); // NOI18N
        panelServer.add(label1);
        label1.setBounds(0, 12, 120, 23);

        TUrl.setToolTipText("Alamat server GOWA, mis. https://gowa.rspelitakasih.id");
        TUrl.setName("TUrl"); // NOI18N
        panelServer.add(TUrl);
        TUrl.setBounds(124, 12, 360, 23);

        label2.setText("User :");
        label2.setName("label2"); // NOI18N
        panelServer.add(label2);
        label2.setBounds(0, 42, 120, 23);

        TUser.setToolTipText("User Basic Auth server GOWA (kosongkan bila tanpa auth)");
        TUser.setName("TUser"); // NOI18N
        panelServer.add(TUser);
        TUser.setBounds(124, 42, 200, 23);

        label3.setText("Password :");
        label3.setName("label3"); // NOI18N
        panelServer.add(label3);
        label3.setBounds(0, 72, 120, 23);

        TPass.setToolTipText("Password Basic Auth server GOWA, disimpan terenkripsi");
        TPass.setName("TPass"); // NOI18N
        panelServer.add(TPass);
        TPass.setBounds(124, 72, 200, 23);

        label4.setText("Device Default :");
        label4.setName("label4"); // NOI18N
        panelServer.add(label4);
        label4.setBounds(0, 102, 120, 23);

        TDeviceDefault.setToolTipText("Device untuk komputer yang belum scan WA sendiri dan tidak punya GOWA_DEVICE_ID di setting komputernya");
        TDeviceDefault.setName("TDeviceDefault"); // NOI18N
        panelServer.add(TDeviceDefault);
        TDeviceDefault.setBounds(124, 102, 200, 23);

        LblSumber.setForeground(new java.awt.Color(120, 80, 0));
        LblSumber.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblSumber.setText("-");
        LblSumber.setName("LblSumber"); // NOI18N
        panelServer.add(LblSumber);
        LblSumber.setBounds(124, 130, 640, 23);

        BtnTesServer.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png"))); // NOI18N
        BtnTesServer.setMnemonic('T');
        BtnTesServer.setText("Tes Koneksi");
        BtnTesServer.setToolTipText("Cek server GOWA dan daftar device (Alt+T)");
        BtnTesServer.setName("BtnTesServer"); // NOI18N
        BtnTesServer.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnTesServerActionPerformed(evt);
            }
        });
        panelServer.add(BtnTesServer);
        BtnTesServer.setBounds(124, 160, 140, 30);

        LblInfoServer.setForeground(new java.awt.Color(80, 80, 80));
        LblInfoServer.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblInfoServer.setText("-");
        LblInfoServer.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        LblInfoServer.setName("LblInfoServer"); // NOI18N
        panelServer.add(LblInfoServer);
        LblInfoServer.setBounds(124, 200, 600, 90);

        TabPengaturan.addTab("Server GOWA", panelServer);

        panelKomputer.setName("panelKomputer"); // NOI18N
        panelKomputer.setLayout(null);

        label5.setText("Komputer :");
        label5.setName("label5"); // NOI18N
        panelKomputer.add(label5);
        label5.setBounds(0, 12, 100, 23);

        LblKomputer.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblKomputer.setText("-");
        LblKomputer.setName("LblKomputer"); // NOI18N
        panelKomputer.add(LblKomputer);
        LblKomputer.setBounds(104, 12, 300, 23);

        label6.setText("Device ID :");
        label6.setName("label6"); // NOI18N
        panelKomputer.add(label6);
        label6.setBounds(0, 42, 100, 23);

        TDevice.setToolTipText("ID device WA untuk komputer ini (huruf kecil, angka, tanda -)");
        TDevice.setName("TDevice"); // NOI18N
        panelKomputer.add(TDevice);
        TDevice.setBounds(104, 42, 286, 23);

        label7.setText("Keterangan :");
        label7.setName("label7"); // NOI18N
        panelKomputer.add(label7);
        label7.setBounds(0, 72, 100, 23);

        TKeterangan.setToolTipText("Mis. Pendaftaran, Kasir, Farmasi");
        TKeterangan.setName("TKeterangan"); // NOI18N
        panelKomputer.add(TKeterangan);
        TKeterangan.setBounds(104, 72, 286, 23);

        label8.setText("Status :");
        label8.setName("label8"); // NOI18N
        panelKomputer.add(label8);
        label8.setBounds(0, 102, 100, 23);

        LblStatus.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblStatus.setText("-");
        LblStatus.setName("LblStatus"); // NOI18N
        panelKomputer.add(LblStatus);
        LblStatus.setBounds(104, 102, 300, 23);

        label9.setText("Nomor WA :");
        label9.setName("label9"); // NOI18N
        panelKomputer.add(label9);
        label9.setBounds(0, 132, 100, 23);

        LblNomor.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblNomor.setText("-");
        LblNomor.setName("LblNomor"); // NOI18N
        panelKomputer.add(LblNomor);
        LblNomor.setBounds(104, 132, 300, 23);

        BtnScanQR.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/16whatsapp.png"))); // NOI18N
        BtnScanQR.setMnemonic('Q');
        BtnScanQR.setText("Buat & Scan QR");
        BtnScanQR.setToolTipText("Buat device (bila belum ada) lalu tampilkan QR untuk discan dari WhatsApp > Perangkat Tertaut");
        BtnScanQR.setName("BtnScanQR"); // NOI18N
        BtnScanQR.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnScanQRActionPerformed(evt);
            }
        });
        panelKomputer.add(BtnScanQR);
        BtnScanQR.setBounds(104, 166, 140, 30);

        BtnCekStatus.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png"))); // NOI18N
        BtnCekStatus.setMnemonic('C');
        BtnCekStatus.setText("Cek Status");
        BtnCekStatus.setToolTipText("Cek status device di server GOWA");
        BtnCekStatus.setName("BtnCekStatus"); // NOI18N
        BtnCekStatus.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCekStatusActionPerformed(evt);
            }
        });
        panelKomputer.add(BtnCekStatus);
        BtnCekStatus.setBounds(250, 166, 140, 30);

        label10.setText("No.HP :");
        label10.setName("label10"); // NOI18N
        panelKomputer.add(label10);
        label10.setBounds(0, 210, 100, 23);

        THP.setToolTipText("Nomor WA yang akan ditautkan, untuk login dengan kode pairing (tanpa kamera)");
        THP.setName("THP"); // NOI18N
        panelKomputer.add(THP);
        THP.setBounds(104, 210, 140, 23);

        BtnKodePairing.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/34.png"))); // NOI18N
        BtnKodePairing.setMnemonic('P');
        BtnKodePairing.setText("Kode Pairing");
        BtnKodePairing.setToolTipText("Minta kode pairing; masukkan di WhatsApp > Perangkat Tertaut > Tautkan dengan nomor telepon");
        BtnKodePairing.setName("BtnKodePairing"); // NOI18N
        BtnKodePairing.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKodePairingActionPerformed(evt);
            }
        });
        panelKomputer.add(BtnKodePairing);
        BtnKodePairing.setBounds(250, 207, 140, 30);

        LblKodePairing.setFont(new java.awt.Font("Tahoma", 1, 16)); // NOI18N
        LblKodePairing.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblKodePairing.setText("");
        LblKodePairing.setName("LblKodePairing"); // NOI18N
        panelKomputer.add(LblKodePairing);
        LblKodePairing.setBounds(104, 242, 286, 30);

        BtnSambungUlang.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/refresh.png"))); // NOI18N
        BtnSambungUlang.setMnemonic('U');
        BtnSambungUlang.setText("Sambung Ulang");
        BtnSambungUlang.setToolTipText("Sambungkan ulang device yang terputus");
        BtnSambungUlang.setName("BtnSambungUlang"); // NOI18N
        BtnSambungUlang.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSambungUlangActionPerformed(evt);
            }
        });
        panelKomputer.add(BtnSambungUlang);
        BtnSambungUlang.setBounds(104, 280, 140, 30);

        BtnLogout.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/stop_f2.png"))); // NOI18N
        BtnLogout.setMnemonic('L');
        BtnLogout.setText("Logout WA");
        BtnLogout.setToolTipText("Keluarkan WA dari device ini (untuk ganti nomor)");
        BtnLogout.setName("BtnLogout"); // NOI18N
        BtnLogout.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnLogoutActionPerformed(evt);
            }
        });
        panelKomputer.add(BtnLogout);
        BtnLogout.setBounds(250, 280, 140, 30);

        BtnPakaiDefault.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png"))); // NOI18N
        BtnPakaiDefault.setMnemonic('D');
        BtnPakaiDefault.setText("Pakai Device Default");
        BtnPakaiDefault.setToolTipText("Lepas device khusus komputer ini, kembali memakai device bawaan (setting komputer / Device Default)");
        BtnPakaiDefault.setName("BtnPakaiDefault"); // NOI18N
        BtnPakaiDefault.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnPakaiDefaultActionPerformed(evt);
            }
        });
        panelKomputer.add(BtnPakaiDefault);
        BtnPakaiDefault.setBounds(104, 316, 286, 30);

        LblQR.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(200, 220, 200)));
        LblQR.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        LblQR.setText("QR muncul di sini");
        LblQR.setName("LblQR"); // NOI18N
        panelKomputer.add(LblQR);
        LblQR.setBounds(420, 12, 300, 300);

        LblQRInfo.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        LblQRInfo.setText("");
        LblQRInfo.setName("LblQRInfo"); // NOI18N
        panelKomputer.add(LblQRInfo);
        LblQRInfo.setBounds(420, 316, 300, 23);

        TabPengaturan.addTab("WA Komputer Ini", panelKomputer);

        panelDaftar.setName("panelDaftar"); // NOI18N
        panelDaftar.setLayout(new java.awt.BorderLayout(1, 1));

        Scroll1.setName("Scroll1"); // NOI18N
        Scroll1.setOpaque(true);

        tbKomputer.setAutoCreateRowSorter(true);
        tbKomputer.setToolTipText("Komputer yang punya device WA sendiri; komputer lain memakai device bawaan (setting komputer / Device Default)");
        tbKomputer.setName("tbKomputer"); // NOI18N
        Scroll1.setViewportView(tbKomputer);

        panelDaftar.add(Scroll1, java.awt.BorderLayout.CENTER);

        panelDaftarBawah.setName("panelDaftarBawah"); // NOI18N
        panelDaftarBawah.setPreferredSize(new java.awt.Dimension(100, 46));
        panelDaftarBawah.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        BtnTampilDaftar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/refresh.png"))); // NOI18N
        BtnTampilDaftar.setMnemonic('W');
        BtnTampilDaftar.setText("Tampilkan");
        BtnTampilDaftar.setToolTipText("Muat ulang daftar dan status device");
        BtnTampilDaftar.setName("BtnTampilDaftar"); // NOI18N
        BtnTampilDaftar.setPreferredSize(new java.awt.Dimension(120, 30));
        BtnTampilDaftar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnTampilDaftarActionPerformed(evt);
            }
        });
        panelDaftarBawah.add(BtnTampilDaftar);

        BtnHapusTautan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/stop_f2.png"))); // NOI18N
        BtnHapusTautan.setMnemonic('H');
        BtnHapusTautan.setText("Hapus Tautan");
        BtnHapusTautan.setToolTipText("Komputer terpilih kembali memakai device bawaan (setting komputer / Device Default)");
        BtnHapusTautan.setName("BtnHapusTautan"); // NOI18N
        BtnHapusTautan.setPreferredSize(new java.awt.Dimension(130, 30));
        BtnHapusTautan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnHapusTautanActionPerformed(evt);
            }
        });
        panelDaftarBawah.add(BtnHapusTautan);

        panelDaftar.add(panelDaftarBawah, java.awt.BorderLayout.PAGE_END);

        TabPengaturan.addTab("Daftar Komputer", panelDaftar);

        panelTelegram.setName("panelTelegram"); // NOI18N
        panelTelegram.setLayout(null);

        label11.setText("Aktif :");
        label11.setName("label11"); // NOI18N
        panelTelegram.add(label11);
        label11.setBounds(0, 12, 120, 23);

        CmbTeleAktif.setModel(new javax.swing.DefaultComboBoxModel(new String[] { "Yes", "No" }));
        CmbTeleAktif.setToolTipText("Kirim laporan penghapusan data ke Telegram");
        CmbTeleAktif.setName("CmbTeleAktif"); // NOI18N
        panelTelegram.add(CmbTeleAktif);
        CmbTeleAktif.setBounds(124, 12, 80, 23);

        label12.setText("Bot Token :");
        label12.setName("label12"); // NOI18N
        panelTelegram.add(label12);
        label12.setBounds(0, 42, 120, 23);

        TToken.setToolTipText("Token bot dari @BotFather, disimpan terenkripsi");
        TToken.setName("TToken"); // NOI18N
        panelTelegram.add(TToken);
        TToken.setBounds(124, 42, 380, 23);

        label13.setText("Chat ID :");
        label13.setName("label13"); // NOI18N
        panelTelegram.add(label13);
        label13.setBounds(0, 72, 120, 23);

        TChatId.setToolTipText("ID grup/akun tujuan (grup biasanya diawali -100)");
        TChatId.setName("TChatId"); // NOI18N
        panelTelegram.add(TChatId);
        TChatId.setBounds(124, 72, 200, 23);

        label14.setText("Dikecualikan :");
        label14.setName("label14"); // NOI18N
        panelTelegram.add(label14);
        label14.setBounds(0, 102, 120, 23);

        ScrollKecuali.setName("ScrollKecuali"); // NOI18N
        ScrollKecuali.setOpaque(true);

        TKecuali.setColumns(20);
        TKecuali.setLineWrap(true);
        TKecuali.setRows(3);
        TKecuali.setToolTipText("Tabel yang tidak dilaporkan, dipisah koma; % = apa saja (mis. temporary%)");
        TKecuali.setName("TKecuali"); // NOI18N
        ScrollKecuali.setViewportView(TKecuali);

        panelTelegram.add(ScrollKecuali);
        ScrollKecuali.setBounds(124, 102, 480, 70);

        LblInfoTele.setForeground(new java.awt.Color(80, 80, 80));
        LblInfoTele.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        LblInfoTele.setText("-");
        LblInfoTele.setVerticalAlignment(javax.swing.SwingConstants.TOP);
        LblInfoTele.setName("LblInfoTele"); // NOI18N
        panelTelegram.add(LblInfoTele);
        LblInfoTele.setBounds(124, 176, 600, 70);

        BtnTesTele.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/34.png"))); // NOI18N
        BtnTesTele.setMnemonic('U');
        BtnTesTele.setText("Kirim Pesan Uji");
        BtnTesTele.setToolTipText("Kirim pesan uji dengan token & chat ID di atas");
        BtnTesTele.setName("BtnTesTele"); // NOI18N
        BtnTesTele.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnTesTeleActionPerformed(evt);
            }
        });
        panelTelegram.add(BtnTesTele);
        BtnTesTele.setBounds(124, 250, 160, 30);

        TabPengaturan.addTab("Telegram", panelTelegram);

        internalFrame1.add(TabPengaturan, java.awt.BorderLayout.CENTER);

        panelBawah.setName("panelBawah"); // NOI18N
        panelBawah.setPreferredSize(new java.awt.Dimension(100, 56));
        panelBawah.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        BtnSimpan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpan.setMnemonic('S');
        BtnSimpan.setText("Simpan");
        BtnSimpan.setToolTipText("Simpan setting server GOWA dan Telegram (Alt+S)");
        BtnSimpan.setName("BtnSimpan"); // NOI18N
        BtnSimpan.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnSimpan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpanActionPerformed(evt);
            }
        });
        panelBawah.add(BtnSimpan);

        BtnKeluar.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/exit.png"))); // NOI18N
        BtnKeluar.setMnemonic('K');
        BtnKeluar.setText("Keluar");
        BtnKeluar.setToolTipText("Alt+K");
        BtnKeluar.setName("BtnKeluar"); // NOI18N
        BtnKeluar.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnKeluar.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKeluarActionPerformed(evt);
            }
        });
        panelBawah.add(BtnKeluar);

        internalFrame1.add(panelBawah, java.awt.BorderLayout.PAGE_END);

        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void BtnTesServerActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnTesServerActionPerformed
        if (!boleh()) {
            return;
        }
        final GoWADevice api = apiForm();
        jalankan("Menghubungi server GOWA...", () -> {
            String versi = api.versi();
            List<GoWADevice.Status> d = api.daftar();
            StringBuilder b = new StringBuilder("Server GOWA terhubung.\nVersi : " + versi + "\nJumlah device : " + d.size());
            for (GoWADevice.Status s : d) {
                b.append("\n - ").append(s.deviceId).append(" : ").append(s.login ? "login " + s.jid : "belum login");
            }
            return b.toString();
        }, pesan -> JOptionPane.showMessageDialog(this, pesan));
    }//GEN-LAST:event_BtnTesServerActionPerformed

    private void BtnScanQRActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnScanQRActionPerformed
        if (!boleh() || !deviceValid()) {
            return;
        }
        qrPutaran = 0;
        mintaQR(true);
    }//GEN-LAST:event_BtnScanQRActionPerformed

    private void BtnCekStatusActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCekStatusActionPerformed
        if (!boleh() || !deviceValid()) {
            return;
        }
        final GoWADevice api = apiForm();
        final String dev = TDevice.getText().trim();
        jalankan("Cek status...", () -> api.status(dev), s -> tampilStatus((GoWADevice.Status) s));
    }//GEN-LAST:event_BtnCekStatusActionPerformed

    private void BtnKodePairingActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKodePairingActionPerformed
        if (!boleh() || !deviceValid()) {
            return;
        }
        String hp = THP.getText().replaceAll("[^0-9]", "");
        if (hp.startsWith("0")) {
            hp = "62" + hp.substring(1);
        }
        if (hp.length() < 10) {
            JOptionPane.showMessageDialog(this, "Isi No.HP WhatsApp yang akan ditautkan, mis. 08123456789");
            THP.requestFocus();
            return;
        }
        final GoWADevice api = apiForm();
        final String dev = TDevice.getText().trim(), nomor = hp, ket = TKeterangan.getText().trim();
        jalankan("Meminta kode pairing...", () -> {
            api.buat(dev);
            PengaturanRSPK.simpanDeviceKomputer(PengaturanRSPK.namaKomputer(), dev, ket);
            return api.loginKode(dev, nomor);
        }, kode -> {
            LblKodePairing.setText(String.valueOf(kode));
            LblQR.setIcon(null);
            LblQR.setText("<html><center>Buka WhatsApp di HP &gt; Perangkat Tertaut &gt; Tautkan perangkat &gt;<br>"
                    + "Tautkan dengan nomor telepon, lalu ketik kode:<br><br><font size=6>" + kode + "</font></center></html>");
            LblQRInfo.setText("Menunggu WA ditautkan...");
            menungguLogin = true;
            qrBerakhir = 0;
            pemantau.start();
        });
    }//GEN-LAST:event_BtnKodePairingActionPerformed

    private void BtnSambungUlangActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSambungUlangActionPerformed
        if (!boleh() || !deviceValid()) {
            return;
        }
        final GoWADevice api = apiForm();
        final String dev = TDevice.getText().trim();
        jalankan("Menyambung ulang...", () -> {
            api.sambungUlang(dev);
            Thread.sleep(2000);
            return api.status(dev);
        }, s -> tampilStatus((GoWADevice.Status) s));
    }//GEN-LAST:event_BtnSambungUlangActionPerformed

    private void BtnLogoutActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnLogoutActionPerformed
        if (!boleh() || !deviceValid()) {
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Keluarkan WhatsApp dari device " + TDevice.getText().trim()
                + "?\nKomputer ini tidak bisa mengirim WA sampai discan ulang.", "Logout WA", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        final GoWADevice api = apiForm();
        final String dev = TDevice.getText().trim();
        jalankan("Logout...", () -> {
            api.logout(dev);
            return api.status(dev);
        }, s -> tampilStatus((GoWADevice.Status) s));
    }//GEN-LAST:event_BtnLogoutActionPerformed

    private void BtnPakaiDefaultActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnPakaiDefaultActionPerformed
        if (!boleh()) {
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Komputer " + PengaturanRSPK.namaKomputer()
                + " kembali memakai device bawaan?\n(Device di server GOWA tidak dihapus.)", "Pakai Device Default", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            PengaturanRSPK.hapusDeviceKomputer(PengaturanRSPK.namaKomputer());
            berhentiPantau();
            tampilKomputer();
            JOptionPane.showMessageDialog(this, "Komputer ini sekarang memakai device bawaan ("
                    + koneksiDBWa.GOWA_DEVICE_ID() + ").");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Gagal : " + e.getMessage());
        }
    }//GEN-LAST:event_BtnPakaiDefaultActionPerformed

    private void BtnTampilDaftarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnTampilDaftarActionPerformed
        tampilDaftar();
    }//GEN-LAST:event_BtnTampilDaftarActionPerformed

    private void BtnHapusTautanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnHapusTautanActionPerformed
        if (!boleh()) {
            return;
        }
        int baris = tbKomputer.getSelectedRow();
        if (baris < 0) {
            JOptionPane.showMessageDialog(this, "Pilih komputer di tabel dulu.");
            return;
        }
        String host = tbKomputer.getValueAt(baris, 0).toString();
        if (JOptionPane.showConfirmDialog(this, "Komputer " + host + " kembali memakai device bawaan?",
                "Hapus Tautan", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            PengaturanRSPK.hapusDeviceKomputer(host);
            tampilDaftar();
            if (host.equals(PengaturanRSPK.namaKomputer())) {
                tampilKomputer();
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Gagal : " + e.getMessage());
        }
    }//GEN-LAST:event_BtnHapusTautanActionPerformed

    private void BtnTesTeleActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnTesTeleActionPerformed
        if (!boleh()) {
            return;
        }
        final String token = new String(TToken.getPassword()).trim(), chat = TChatId.getText().trim();
        if (token.isEmpty() || chat.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Isi Bot Token dan Chat ID dulu.");
            return;
        }
        jalankan("Mengirim pesan uji...", () -> {
            TelegramHapus.kirim(token, chat, "\u2705 Pesan uji laporan penghapusan data SIMRS\nKomputer: "
                    + PengaturanRSPK.namaKomputer() + " (" + akses.getalamatip() + ")\nOleh: " + akses.getkode());
            return "Pesan uji terkirim. Cek grup/akun Telegram tujuan.";
        }, pesan -> JOptionPane.showMessageDialog(this, pesan));
    }//GEN-LAST:event_BtnTesTeleActionPerformed

    private void BtnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpanActionPerformed
        if (!boleh()) {
            return;
        }
        if (TUrl.getText().trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Alamat server GOWA masih kosong.");
            TabPengaturan.setSelectedIndex(0);
            TUrl.requestFocus();
            return;
        }
        String token = new String(TToken.getPassword()).trim();
        if ("Yes".equals(CmbTeleAktif.getSelectedItem()) && (token.isEmpty() || TChatId.getText().trim().isEmpty())) {
            JOptionPane.showMessageDialog(this, "Telegram diaktifkan, isi Bot Token dan Chat ID.");
            TabPengaturan.setSelectedIndex(3);
            return;
        }
        try {
            PengaturanRSPK.simpan(PengaturanRSPK.GOWA_BASE_URL, TUrl.getText().trim());
            PengaturanRSPK.simpan(PengaturanRSPK.GOWA_USERNAME, TUser.getText().trim());
            PengaturanRSPK.simpanRahasia(PengaturanRSPK.GOWA_PASSWORD, new String(TPass.getPassword()));
            PengaturanRSPK.simpan(PengaturanRSPK.GOWA_DEVICE_DEFAULT, TDeviceDefault.getText().trim());
            PengaturanRSPK.simpan(PengaturanRSPK.TELEGRAM_AKTIF, String.valueOf(CmbTeleAktif.getSelectedItem()));
            PengaturanRSPK.simpanRahasia(PengaturanRSPK.TELEGRAM_BOT_TOKEN, token);
            PengaturanRSPK.simpan(PengaturanRSPK.TELEGRAM_CHAT_ID, TChatId.getText().trim());
            PengaturanRSPK.simpan(PengaturanRSPK.TELEGRAM_PENGECUALIAN, TKecuali.getText().trim().replaceAll("\\s*[,;\\n]\\s*", ","));
            if (!TDevice.getText().trim().isEmpty() && !PengaturanRSPK.deviceKomputerIni().isEmpty()) {
                PengaturanRSPK.simpanDeviceKomputer(PengaturanRSPK.namaKomputer(), PengaturanRSPK.deviceKomputerIni(), TKeterangan.getText().trim());
            }
            tampilSumber();
            JOptionPane.showMessageDialog(this, "Pengaturan WA & Telegram tersimpan.\nBerlaku di semua komputer (paling lambat 1 menit).");
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Gagal menyimpan : " + e.getMessage());
        }
    }//GEN-LAST:event_BtnSimpanActionPerformed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        berhentiPantau();
        dispose();
    }//GEN-LAST:event_BtnKeluarActionPerformed

    /**
    * @param args the command line arguments
    */
    public static void main(String args[]) {
        java.awt.EventQueue.invokeLater(() -> {
            DlgSetWATelegram dialog = new DlgSetWATelegram(new javax.swing.JFrame(), true);
            dialog.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    System.exit(0);
                }
            });
            dialog.setVisible(true);
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private widget.Button BtnCekStatus;
    private widget.Button BtnHapusTautan;
    private widget.Button BtnKeluar;
    private widget.Button BtnKodePairing;
    private widget.Button BtnLogout;
    private widget.Button BtnPakaiDefault;
    private widget.Button BtnSambungUlang;
    private widget.Button BtnScanQR;
    private widget.Button BtnSimpan;
    private widget.Button BtnTampilDaftar;
    private widget.Button BtnTesServer;
    private widget.Button BtnTesTele;
    private widget.ComboBox CmbTeleAktif;
    private widget.InternalFrame internalFrame1;
    private widget.Label label1;
    private widget.Label label10;
    private widget.Label label11;
    private widget.Label label12;
    private widget.Label label13;
    private widget.Label label14;
    private widget.Label label2;
    private widget.Label label3;
    private widget.Label label4;
    private widget.Label label5;
    private widget.Label label6;
    private widget.Label label7;
    private widget.Label label8;
    private widget.Label label9;
    private widget.Label LblInfoServer;
    private widget.Label LblInfoTele;
    private widget.Label LblKodePairing;
    private widget.Label LblKomputer;
    private widget.Label LblNomor;
    private widget.Label LblQR;
    private widget.Label LblQRInfo;
    private widget.Label LblStatus;
    private widget.Label LblSumber;
    private widget.panelisi panelBawah;
    private widget.panelisi panelDaftar;
    private widget.panelisi panelDaftarBawah;
    private widget.panelisi panelKomputer;
    private widget.panelisi panelServer;
    private widget.panelisi panelTelegram;
    private widget.ScrollPane Scroll1;
    private widget.ScrollPane ScrollKecuali;
    private widget.TabPane TabPengaturan;
    private widget.Table tbKomputer;
    private widget.TextBox TChatId;
    private widget.TextBox TDevice;
    private widget.TextBox TDeviceDefault;
    private widget.TextBox THP;
    private widget.TextArea TKecuali;
    private widget.TextBox TKeterangan;
    private widget.PasswordBox TPass;
    private widget.PasswordBox TToken;
    private widget.TextBox TUrl;
    private widget.TextBox TUser;
    // End of variables declaration//GEN-END:variables

    // ===================== logika =====================

    private interface Tugas {
        Object jalan() throws Exception;
    }

    private interface Selesai {
        void terima(Object hasil);
    }

    /** Panggilan jaringan/DB di latar; komponen Swing hanya diubah di done() (aman untuk klien Ubuntu). */
    private void jalankan(String status, Tugas tugas, Selesai selesai) {
        if (sibuk) {
            return;
        }
        sibuk = true;
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
        LblQRInfo.setText(status);
        new SwingWorker<Object, Void>() {
            @Override
            protected Object doInBackground() throws Exception {
                return tugas.jalan();
            }

            @Override
            protected void done() {
                sibuk = false;
                setCursor(java.awt.Cursor.getDefaultCursor());
                if (LblQRInfo.getText().equals(status)) {
                    LblQRInfo.setText("");
                }
                try {
                    selesai.terima(get());
                } catch (Exception e) {
                    Throwable t = e.getCause() == null ? e : e.getCause();
                    JOptionPane.showMessageDialog(DlgSetWATelegram.this, "Gagal : " + t.getMessage());
                }
            }
        }.execute();
    }

    private boolean adminUtama() {
        return "Admin Utama".equals(akses.getkode());
    }

    private boolean boleh() {
        if (!adminUtama()) {
            JOptionPane.showMessageDialog(this, "Pengaturan WA & Telegram hanya bisa diubah oleh Admin Utama.");
            return false;
        }
        return true;
    }

    private boolean deviceValid() {
        String d = TDevice.getText().trim();
        if (!d.matches("[A-Za-z0-9._-]{3,60}")) {
            JOptionPane.showMessageDialog(this, "Device ID 3-60 karakter: huruf, angka, titik, - atau _.");
            TabPengaturan.setSelectedIndex(1);
            TDevice.requestFocus();
            return false;
        }
        if (TUrl.getText().trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Isi dan simpan alamat server GOWA di tab Server GOWA dulu.");
            TabPengaturan.setSelectedIndex(0);
            return false;
        }
        return true;
    }

    /** Memakai isian form (boleh belum disimpan) supaya bisa dites sebelum Simpan. */
    private GoWADevice apiForm() {
        return new GoWADevice(TUrl.getText(), TUser.getText(), new String(TPass.getPassword()));
    }

    private void tampil() {
        PengaturanRSPK.segarkan();
        // server: dari DB bila sudah diatur, selain itu isi dari database-extra.xml agar tinggal disimpan
        TUrl.setText(koneksiDBWa.GOWA_BASE_URL());
        TUser.setText(koneksiDBWa.GOWA_USERNAME());
        TPass.setText(koneksiDBWa.GOWA_PASSWORD());
        String def = PengaturanRSPK.ambil(PengaturanRSPK.GOWA_DEVICE_DEFAULT);
        if (def.isEmpty() && !koneksiDBWa.GOWA_DARI_DB()) {
            def = koneksiDBWa.GOWA_DEVICE_ID_SETTING();
        }
        TDeviceDefault.setText(def);
        tampilSumber();
        CmbTeleAktif.setSelectedItem("Yes".equalsIgnoreCase(PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_AKTIF)) ? "Yes" : "No");
        TToken.setText(PengaturanRSPK.ambilRahasia(PengaturanRSPK.TELEGRAM_BOT_TOKEN));
        TChatId.setText(PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_CHAT_ID));
        TKecuali.setText(PengaturanRSPK.ada(PengaturanRSPK.TELEGRAM_PENGECUALIAN)
                ? PengaturanRSPK.ambil(PengaturanRSPK.TELEGRAM_PENGECUALIAN) : PengaturanRSPK.PENGECUALIAN_BAWAAN);
        tampilKomputer();
        tampilDaftar();
    }

    private void tampilSumber() {
        if (!PengaturanRSPK.siap()) {
            LblSumber.setText("Tabel pengaturan tidak bisa dibuat di database; setting tetap dari database-extra.xml.");
        } else if (koneksiDBWa.GOWA_DARI_DB()) {
            LblSumber.setText("Sumber setting : database (diatur dari menu ini).");
        } else {
            LblSumber.setText("Sumber : database-extra.xml (tekan Simpan untuk memindahkan ke database)");
        }
    }

    private void tampilKomputer() {
        String host = PengaturanRSPK.namaKomputer();
        LblKomputer.setText(host);
        String dev = PengaturanRSPK.deviceKomputerIni();
        if (dev.isEmpty()) {
            dev = "pc-" + host.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
            String bawaan = koneksiDBWa.GOWA_DEVICE_ID_SETTING();
            LblStatus.setText(bawaan.isEmpty() ? "Belum punya device sendiri (memakai Device Default)"
                    : "Belum punya device sendiri (memakai " + bawaan + " dari setting komputer)");
        } else {
            LblStatus.setText("-");
        }
        TDevice.setText(dev);
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement("select keterangan from rspk_wa_komputer where hostname=?")) {
            ps.setString(1, host);
            try (ResultSet rs = ps.executeQuery()) {
                TKeterangan.setText(rs.next() && rs.getString(1) != null ? rs.getString(1) : "");
            }
        } catch (Exception e) {
            TKeterangan.setText("");
        }
        LblNomor.setText("-");
        LblKodePairing.setText("");
        LblQR.setIcon(null);
        LblQR.setText("QR muncul di sini");
    }

    private void tampilDaftar() {
        final List<Object[]> baris = new ArrayList<>();
        try (PreparedStatement ps = koneksiDB.condb().prepareStatement(
                "select hostname,device_id,keterangan,date_format(diubah,'%d-%m-%Y %H:%i') from rspk_wa_komputer order by hostname");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                baris.add(new Object[]{rs.getString(1), rs.getString(2), rs.getString(3), "...", "", rs.getString(4)});
            }
        } catch (Exception e) {
            System.out.println("Notif Pengaturan WA : " + e.getMessage());
        }
        tabMode.setRowCount(0);
        for (Object[] b : baris) {
            tabMode.addRow(b);
        }
        if (baris.isEmpty() || TUrl.getText().trim().isEmpty()) {
            return;
        }
        final GoWADevice api = apiForm();
        new SwingWorker<Map<String, GoWADevice.Status>, Void>() {
            @Override
            protected Map<String, GoWADevice.Status> doInBackground() throws Exception {
                Map<String, GoWADevice.Status> m = new HashMap<>();
                for (GoWADevice.Status s : api.daftar()) {
                    m.put(s.deviceId, s);
                }
                return m;
            }

            @Override
            protected void done() {
                Map<String, GoWADevice.Status> m;
                try {
                    m = get();
                } catch (Exception e) {
                    m = null;
                }
                for (int i = 0; i < tabMode.getRowCount(); i++) {
                    GoWADevice.Status s = m == null ? null : m.get(String.valueOf(tabMode.getValueAt(i, 1)));
                    tabMode.setValueAt(m == null ? "server tidak terjangkau" : s == null ? "belum dibuat" : s.login ? (s.terhubung ? "Terhubung" : "Login, terputus") : "Belum login", i, 3);
                    tabMode.setValueAt(s == null ? "" : nomor(s.jid), i, 4);
                }
            }
        }.execute();
    }

    private void mintaQR(boolean buatDulu) {
        final GoWADevice api = apiForm();
        final String dev = TDevice.getText().trim(), ket = TKeterangan.getText().trim();
        jalankan("Meminta QR...", () -> {
            if (buatDulu) {
                api.buat(dev);
                PengaturanRSPK.simpanDeviceKomputer(PengaturanRSPK.namaKomputer(), dev, ket);
            }
            GoWADevice.Status s = api.status(dev);
            if (s.login) {
                return s;
            }
            GoWADevice.QR qr = api.loginQR(dev);
            byte[] gambar = api.unduh(qr.link);
            return new Object[]{qr, gambar};
        }, hasil -> {
            if (hasil instanceof GoWADevice.Status) {
                tampilStatus((GoWADevice.Status) hasil);
                JOptionPane.showMessageDialog(this, "Device " + dev + " sudah login (" + nomor(((GoWADevice.Status) hasil).jid) + ").\n"
                        + "Untuk ganti nomor, tekan Logout WA dulu.");
                return;
            }
            Object[] h = (Object[]) hasil;
            GoWADevice.QR qr = (GoWADevice.QR) h[0];
            ImageIcon ic = new ImageIcon((byte[]) h[1]);
            LblQR.setText("");
            LblQR.setIcon(new ImageIcon(ic.getImage().getScaledInstance(280, 280, Image.SCALE_SMOOTH)));
            LblKodePairing.setText("");
            qrBerakhir = System.currentTimeMillis() + Math.max(15, qr.durasi) * 1000L;
            qrPutaran++;
            LblQRInfo.setText("Scan dari WhatsApp > Perangkat Tertaut (" + Math.max(15, qr.durasi) + " detik)");
            menungguLogin = true;
            pemantau.start();
        });
    }

    /** Dipanggil Timer tiap 3 detik selama menunggu scan/pairing: cek status, perbarui QR yang kedaluwarsa. */
    private void pantauLogin() {
        if (!menungguLogin || sibuk) {
            return;
        }
        if (qrBerakhir > 0 && System.currentTimeMillis() > qrBerakhir) {
            if (qrPutaran >= 5) {
                berhentiPantau();
                LblQR.setIcon(null);
                LblQR.setText("QR kedaluwarsa. Tekan Buat & Scan QR lagi.");
                LblQRInfo.setText("");
                return;
            }
            mintaQR(false);
            return;
        }
        final GoWADevice api = apiForm();
        final String dev = TDevice.getText().trim();
        new SwingWorker<GoWADevice.Status, Void>() {
            @Override
            protected GoWADevice.Status doInBackground() throws Exception {
                return api.status(dev);
            }

            @Override
            protected void done() {
                try {
                    GoWADevice.Status s = get();
                    if (s.login) {
                        berhentiPantau();
                        tampilStatus(s);
                        LblQR.setIcon(null);
                        LblQR.setText("<html><center><font size=5 color=#2e7d32>WA terhubung</font><br>" + nomor(s.jid) + "</center></html>");
                        LblKodePairing.setText("");
                        tampilDaftar();
                    } else if (qrBerakhir > 0) {
                        LblQRInfo.setText("Scan dari WhatsApp > Perangkat Tertaut ("
                                + Math.max(0, (qrBerakhir - System.currentTimeMillis()) / 1000) + " detik)");
                    }
                } catch (Exception e) {
                    System.out.println("Notif Pengaturan WA : " + e.getMessage());
                }
            }
        }.execute();
    }

    private void berhentiPantau() {
        menungguLogin = false;
        qrBerakhir = 0;
        pemantau.stop();
    }

    private void tampilStatus(GoWADevice.Status s) {
        LblStatus.setText(s.login ? (s.terhubung ? "Terhubung" : "Login, tapi terputus (tekan Sambung Ulang)") : "Belum login (scan QR / kode pairing)");
        LblStatus.setForeground(s.login && s.terhubung ? new java.awt.Color(46, 125, 50) : new java.awt.Color(198, 40, 40));
        LblNomor.setText(s.login ? nomor(s.jid) + (s.nama.isEmpty() ? "" : " - " + s.nama) : "-");
    }

    /** 6281234567890:12@s.whatsapp.net -> +6281234567890 */
    private static String nomor(String jid) {
        if (jid == null || jid.isEmpty()) {
            return "";
        }
        String n = jid.replaceAll("[:@].*$", "");
        return n.matches("[0-9]+") ? "+" + n : jid;
    }
}
