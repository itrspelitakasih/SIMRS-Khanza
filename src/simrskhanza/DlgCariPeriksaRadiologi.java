package simrskhanza;

import java.io.IOException;
import java.util.Base64;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.event.WindowListener;
import java.awt.event.KeyAdapter;
import java.awt.event.WindowAdapter;
import javax.swing.WindowConstants;
import bridging.ApiOrthanc;
import bridging.OrthancDICOM;
import bridging.SatuSehatKirimServiceRequestRadiologi;
import com.fasterxml.jackson.databind.JsonNode;
import kepegawaian.DlgCariPetugas;
import keuangan.Jurnal;
import fungsi.WarnaTable;
import fungsi.batasInput;
import fungsi.koneksiDB;
import fungsi.sekuel;
import fungsi.validasi;
import fungsi.akses;
import fungsi.akuntindakanradiologi;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.application.Platform;
import javafx.beans.value.ObservableValue;
import javafx.concurrent.Worker;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Scene;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import javax.swing.JOptionPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.event.DocumentEvent;
import javax.swing.event.HyperlinkEvent;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import javax.swing.text.Document;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;
import kepegawaian.DlgCariDokter;
import laporan.DlgBerkasRawat;
import org.apache.commons.io.FileUtils;
import org.apache.http.client.HttpClient;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.http.entity.mime.HttpMultipartMode;
import org.apache.http.entity.mime.MultipartEntity;
import org.apache.http.entity.mime.content.ByteArrayBody;
import org.apache.http.impl.client.DefaultHttpClient;
import rekammedis.MasterCariTemplateHasilRadiologi;
import rekammedis.RMRiwayatPerawatan;
import komunikasi.GoWAService;
import komunikasi.AsistenAI;
import javax.swing.SwingWorker;
import java.io.FileOutputStream;
import java.net.URI;
import java.net.URL;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;

public class DlgCariPeriksaRadiologi extends javax.swing.JDialog {

    //TAMBAH TOMBOL
    private widget.panelisi PanelMenuDicom;
    private widget.Button BtnJpgDicom;
    private widget.Button BtnACSNDicom;
    private javax.swing.JDialog WindowGantiACSN;
    private widget.InternalFrame internalFrameACSN;
    private widget.Button BtnCloseACSN;
    private widget.Button BtnSimpanACSN;
    private widget.Button BtnCariACSN;
    private widget.Label jLabelACSN;
    private widget.TextBox AccessionNumber;
    private javax.swing.JSplitPane splitDicom;
    private javafx.embed.swing.JFXPanel jfxPanelDicom;
    private javafx.scene.web.WebEngine engineDicom;

    private final DefaultTableModel tabMode,tabModeDicom;
    private sekuel Sequel=new sekuel();
    private validasi Valid=new validasi();
    private String json="";
    private Jurnal jur=new Jurnal();
    private Connection koneksi=koneksiDB.condb();
    private DlgCariPasien member = new DlgCariPasien(null, false);
    private DlgCariDokter dokter = new DlgCariDokter(null, false);
    private DlgCariPetugas petugas = new DlgCariPetugas(null, false);
    private static final String PROMPT_HASIL_RADIOLOGI
            = "Anda membantu dokter spesialis radiologi menyusun draf hasil bacaan (expertise) radiologi dalam Bahasa Indonesia medis yang baku. "
            + "Anda TIDAK melihat gambar radiologi. Tulis hanya berdasarkan jenis pemeriksaan, data klinis dan catatan temuan dokter yang diberikan; "
            + "jangan menambahkan temuan patologis yang tidak disebutkan dalam catatan. "
            + "Bila catatan temuan tidak ada, buat kerangka laporan dengan deskripsi normal yang lazim untuk jenis pemeriksaan tersebut. "
            + "Format: teks polos tanpa markdown (tanpa **, #, tabel), uraian temuan per organ/struktur, lalu baris 'Kesan :' di akhir. "
            + "Jangan menulis kalimat pembuka/penutup, identitas pasien, maupun nama dokter.";
    private ApiOrthanc orthanc = new ApiOrthanc();
    private boolean sukses=false;
    private JsonNode root;
    private ObjectMapper mapper= new ObjectMapper();
    private int i;
    private StringBuilder htmlContent;
    private PreparedStatement ps, ps2, ps3, ps4, ps5, psrekening;
    private ResultSet rs, rs2, rs3, rs5, rsrekening;
    private String kamar, namakamar, pemeriksaan = "", pilihan = "", status = "", finger = "";
    private double ttl=0,item=0;
    private double ttljmdokter = 0, ttljmpetugas = 0, ttlkso = 0, ttlpendapatan = 0, ttlbhp = 0, ttljasasarana = 0,
            ttljmperujuk = 0, ttlmenejemen = 0;
    ;
    private String FileName = "", kodeberkas = "", kdpetugas = "", kdpenjab = "", Suspen_Piutang_Radiologi_Ranap = "",
            Radiologi_Ranap = "", Beban_Jasa_Medik_Dokter_Radiologi_Ranap = "",
            Utang_Jasa_Medik_Dokter_Radiologi_Ranap = "",
            Beban_Jasa_Medik_Petugas_Radiologi_Ranap = "", Utang_Jasa_Medik_Petugas_Radiologi_Ranap = "",
            Beban_Kso_Radiologi_Ranap = "", Utang_Kso_Radiologi_Ranap = "",
            HPP_Persediaan_Radiologi_Rawat_Inap = "", Persediaan_BHP_Radiologi_Rawat_Inap = "",
            Beban_Jasa_Sarana_Radiologi_Ranap = "", Utang_Jasa_Sarana_Radiologi_Ranap = "",
            Beban_Jasa_Perujuk_Radiologi_Ranap = "", Utang_Jasa_Perujuk_Radiologi_Ranap = "",
            Beban_Jasa_Menejemen_Radiologi_Ranap = "", Utang_Jasa_Menejemen_Radiologi_Ranap = "",
            Suspen_Piutang_Radiologi_Ralan = "", Radiologi_Ralan = "", Beban_Jasa_Medik_Dokter_Radiologi_Ralan = "",
            Utang_Jasa_Medik_Dokter_Radiologi_Ralan = "",
            Beban_Jasa_Medik_Petugas_Radiologi_Ralan = "", Utang_Jasa_Medik_Petugas_Radiologi_Ralan = "",
            Beban_Kso_Radiologi_Ralan = "", Utang_Kso_Radiologi_Ralan = "",
            HPP_Persediaan_Radiologi_Rawat_Jalan = "", Persediaan_BHP_Radiologi_Rawat_Jalan = "",
            Beban_Jasa_Sarana_Radiologi_Ralan = "", Utang_Jasa_Sarana_Radiologi_Ralan = "",
            Beban_Jasa_Perujuk_Radiologi_Ralan = "", Utang_Jasa_Perujuk_Radiologi_Ralan = "",
            Beban_Jasa_Menejemen_Radiologi_Ralan = "", Utang_Jasa_Menejemen_Radiologi_Ralan = "";
    private MasterCariTemplateHasilRadiologi templatehasil;

    //TAMBAH FUNGSI
    private String buildUrlGambarRadiologi(String lokasi) {
        if (lokasi == null) {
            return "";
        }

        lokasi = lokasi.trim().replace("\\", "/");

        if (lokasi.startsWith("http://") || lokasi.startsWith("https://")) {
            return lokasi;
        }

        while (lokasi.startsWith("/")) {
            lokasi = lokasi.substring(1);
        }

        String base
                = "http://" + koneksiDB.HOSTHYBRIDWEB() + ":"
                + koneksiDB.PORTWEB() + "/"
                + koneksiDB.HYBRIDWEB();

        if (lokasi.startsWith("radiologi/")) {
            return base + "/" + lokasi;
        }

        return base + "/radiologi/" + lokasi;
    }

    /**
     * Creates new form DlgProgramStudi
     *
     * @param parent
     * @param modal
     */
    public DlgCariPeriksaRadiologi(java.awt.Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        DlgPengajuanHapus.pasangMenu(jPopupMenu1, tbDokter, 0, "Radiologi"); // RSPK: Ajukan Hapus paling atas
        initLayoutDicom();
        initACSN();
        WindowURLSertisign.setSize(570,100);
        WindowPhrase.setSize(320,100);

        Object[] row = {"No.Rawat", "Pasien", "Petugas", "Tgl.Periksa", "Jam Periksa", "Dokter Perujuk",
            "Penanggung Jawab"};
        tabMode=new DefaultTableModel(null,row){
            @Override
            public boolean isCellEditable(int rowIndex, int colIndex) {
                return false;
            }
        };
        tbDokter.setModel(tabMode);

        tbDokter.setPreferredScrollableViewportSize(new Dimension(800,800));
        tbDokter.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

        for (i = 0; i < 7; i++) {
            TableColumn column = tbDokter.getColumnModel().getColumn(i);
            if(i==0){
                column.setPreferredWidth(110);
            }else if(i==1){
                column.setPreferredWidth(350);
            }else if(i==2){
                column.setPreferredWidth(150);
            }else if(i==3){
                column.setPreferredWidth(200);
            }else if(i==4){
                column.setPreferredWidth(80);
            }else if(i==5){
                column.setPreferredWidth(170);
            }else if(i==6){
                column.setPreferredWidth(170);
            }
        }
        tbDokter.setDefaultRenderer(Object.class, new WarnaTable());

        tabModeDicom=new DefaultTableModel(null,new Object[]{
            "UUID Pasien","ID Studies","ID Series"}){
            @Override
            public boolean isCellEditable(int rowIndex, int colIndex) {
                return false;
            }
        };
        tbListDicom.setModel(tabModeDicom);
        tbListDicom.setPreferredScrollableViewportSize(new Dimension(500,500));
        tbListDicom.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);

        for (i = 0; i < 3; i++) {
            TableColumn column = tbListDicom.getColumnModel().getColumn(i);
            if(i==0){
                column.setPreferredWidth(100);
            }else if(i==1){
                column.setPreferredWidth(310);
            }else if(i==2){
                column.setPreferredWidth(310);
            }
        }
        tbListDicom.setDefaultRenderer(Object.class, new WarnaTable());

        NoRawat.setDocument(new batasInput((byte)17).getKata(NoRawat));
        kdmem.setDocument(new batasInput((byte)8).getKata(kdmem));
        kdptg.setDocument(new batasInput((byte)25).getKata(kdptg));
        TCari.setDocument(new batasInput((byte)100).getKata(TCari));
        if (koneksiDB.CARICEPAT().equals("aktif")) {
            TCari.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent e) {
                    if (TCari.getText().length() > 2) {
                        tampil();
                    }
                }

                @Override
                public void removeUpdate(DocumentEvent e) {
                    if (TCari.getText().length() > 2) {
                        tampil();
                    }
                }

                @Override
                public void changedUpdate(DocumentEvent e) {
                    if (TCari.getText().length() > 2) {
                        tampil();
                    }
                }
            });
        }
        member.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {
            }

            @Override
            public void windowClosing(WindowEvent e) {
            }

            @Override
            public void windowClosed(WindowEvent e) {
                if (akses.getform().equals("DlgCariPeriksaRadiologi")) {
                    if (member.getTable().getSelectedRow() != -1) {
                        kdmem.setText(member.getTable().getValueAt(member.getTable().getSelectedRow(), 0).toString());
                        nmmem.setText(member.getTable().getValueAt(member.getTable().getSelectedRow(), 1).toString());
                    }
                    kdmem.requestFocus();
                }
            }

            @Override
            public void windowIconified(WindowEvent e) {
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
            }

            @Override
            public void windowActivated(WindowEvent e) {
            }

            @Override
            public void windowDeactivated(WindowEvent e) {
            }
        });

        member.getTable().addKeyListener(new KeyListener() {
            @Override
            public void keyTyped(KeyEvent e) {
            }

            @Override
            public void keyPressed(KeyEvent e) {
                if (akses.getform().equals("DlgCariPeriksaRadiologi")) {
                    if (e.getKeyCode() == KeyEvent.VK_SPACE) {
                        member.dispose();
                    }
                }
            }

            @Override
            public void keyReleased(KeyEvent e) {
            }
        });

        petugas.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {
            }

            @Override
            public void windowClosing(WindowEvent e) {
            }

            @Override
            public void windowClosed(WindowEvent e) {
                if (akses.getform().equals("DlgCariPeriksaRadiologi")) {
                    if (petugas.getTable().getSelectedRow() != -1) {
                        if (pilihan.equals("ubahpetugas")) {
                            KdPtgUbah.setText(
                                    petugas.getTable().getValueAt(petugas.getTable().getSelectedRow(), 0).toString());
                            NmPtgUbah.setText(
                                    petugas.getTable().getValueAt(petugas.getTable().getSelectedRow(), 1).toString());
                            KdPtgUbah.requestFocus();
                        } else if (pilihan.equals("caripetugas")) {
                            kdptg.setText(
                                    petugas.getTable().getValueAt(petugas.getTable().getSelectedRow(), 0).toString());
                            nmptg.setText(
                                    petugas.getTable().getValueAt(petugas.getTable().getSelectedRow(), 1).toString());
                            kdptg.requestFocus();
                        }
                    }

                }
            }

            @Override
            public void windowIconified(WindowEvent e) {
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
            }

            @Override
            public void windowActivated(WindowEvent e) {
            }

            @Override
            public void windowDeactivated(WindowEvent e) {
            }
        });

        dokter.addWindowListener(new WindowListener() {
            @Override
            public void windowOpened(WindowEvent e) {
            }

            @Override
            public void windowClosing(WindowEvent e) {
            }

            @Override
            public void windowClosed(WindowEvent e) {
                if (akses.getform().equals("DlgCariPeriksaRadiologi")) {
                    if (dokter.getTable().getSelectedRow() != -1) {
                        if (pilihan.equals("perujuk")) {
                            KodePerujuk.setText(
                                    dokter.getTable().getValueAt(dokter.getTable().getSelectedRow(), 0).toString());
                            NmPerujuk.setText(
                                    dokter.getTable().getValueAt(dokter.getTable().getSelectedRow(), 1).toString());
                            KodePerujuk.requestFocus();
                        } else if (pilihan.equals("penjab")) {
                            KodePj.setText(
                                    dokter.getTable().getValueAt(dokter.getTable().getSelectedRow(), 0).toString());
                            NmDokterPj.setText(
                                    dokter.getTable().getValueAt(dokter.getTable().getSelectedRow(), 1).toString());
                            KodePj.requestFocus();
                        }
                    }
                }
            }

            @Override
            public void windowIconified(WindowEvent e) {
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
            }

            @Override
            public void windowActivated(WindowEvent e) {
            }

            @Override
            public void windowDeactivated(WindowEvent e) {
            }
        });


        try {
            psrekening = koneksi.prepareStatement(
                    "select set_akun_ranap.Suspen_Piutang_Radiologi_Ranap,set_akun_ranap.Radiologi_Ranap,set_akun_ranap.Beban_Jasa_Medik_Dokter_Radiologi_Ranap,"
                    + "set_akun_ranap.Utang_Jasa_Medik_Dokter_Radiologi_Ranap,set_akun_ranap.Beban_Jasa_Medik_Petugas_Radiologi_Ranap,set_akun_ranap.Utang_Jasa_Medik_Petugas_Radiologi_Ranap,"
                    + "set_akun_ranap.Beban_Kso_Radiologi_Ranap,set_akun_ranap.Utang_Kso_Radiologi_Ranap,set_akun_ranap.HPP_Persediaan_Radiologi_Rawat_Inap,"
                    + "set_akun_ranap.Persediaan_BHP_Radiologi_Rawat_Inap,set_akun_ranap.Beban_Jasa_Sarana_Radiologi_Ranap,set_akun_ranap.Utang_Jasa_Sarana_Radiologi_Ranap,"
                    + "set_akun_ranap.Beban_Jasa_Perujuk_Radiologi_Ranap,set_akun_ranap.Utang_Jasa_Perujuk_Radiologi_Ranap,set_akun_ranap.Beban_Jasa_Menejemen_Radiologi_Ranap,"
                    + "set_akun_ranap.Utang_Jasa_Menejemen_Radiologi_Ranap from set_akun_ranap");
            try {
                rsrekening = psrekening.executeQuery();
                while (rsrekening.next()) {
                    Suspen_Piutang_Radiologi_Ranap = rsrekening.getString("Suspen_Piutang_Radiologi_Ranap");
                    Radiologi_Ranap = rsrekening.getString("Radiologi_Ranap");
                    Beban_Jasa_Medik_Dokter_Radiologi_Ranap = rsrekening
                            .getString("Beban_Jasa_Medik_Dokter_Radiologi_Ranap");
                    Utang_Jasa_Medik_Dokter_Radiologi_Ranap = rsrekening
                            .getString("Utang_Jasa_Medik_Dokter_Radiologi_Ranap");
                    Beban_Jasa_Medik_Petugas_Radiologi_Ranap = rsrekening
                            .getString("Beban_Jasa_Medik_Petugas_Radiologi_Ranap");
                    Utang_Jasa_Medik_Petugas_Radiologi_Ranap = rsrekening
                            .getString("Utang_Jasa_Medik_Petugas_Radiologi_Ranap");
                    Beban_Kso_Radiologi_Ranap = rsrekening.getString("Beban_Kso_Radiologi_Ranap");
                    Utang_Kso_Radiologi_Ranap = rsrekening.getString("Utang_Kso_Radiologi_Ranap");
                    HPP_Persediaan_Radiologi_Rawat_Inap = rsrekening.getString("HPP_Persediaan_Radiologi_Rawat_Inap");
                    Persediaan_BHP_Radiologi_Rawat_Inap = rsrekening.getString("Persediaan_BHP_Radiologi_Rawat_Inap");
                    Beban_Jasa_Sarana_Radiologi_Ranap = rsrekening.getString("Beban_Jasa_Sarana_Radiologi_Ranap");
                    Utang_Jasa_Sarana_Radiologi_Ranap = rsrekening.getString("Utang_Jasa_Sarana_Radiologi_Ranap");
                    Beban_Jasa_Perujuk_Radiologi_Ranap = rsrekening.getString("Beban_Jasa_Perujuk_Radiologi_Ranap");
                    Utang_Jasa_Perujuk_Radiologi_Ranap = rsrekening.getString("Utang_Jasa_Perujuk_Radiologi_Ranap");
                    Beban_Jasa_Menejemen_Radiologi_Ranap = rsrekening.getString("Beban_Jasa_Menejemen_Radiologi_Ranap");
                    Utang_Jasa_Menejemen_Radiologi_Ranap = rsrekening.getString("Utang_Jasa_Menejemen_Radiologi_Ranap");
                }
            } catch (Exception e) {
                System.out.println("Notif Rekening : " + e);
            } finally {
                if (rsrekening != null) {
                    rsrekening.close();
                }
                if (psrekening != null) {
                    psrekening.close();
                }
            }

            psrekening = koneksi.prepareStatement(
                    "select set_akun_ralan.Suspen_Piutang_Radiologi_Ralan,set_akun_ralan.Radiologi_Ralan,set_akun_ralan.Beban_Jasa_Medik_Dokter_Radiologi_Ralan,"
                    + "set_akun_ralan.Utang_Jasa_Medik_Dokter_Radiologi_Ralan,set_akun_ralan.Beban_Jasa_Medik_Petugas_Radiologi_Ralan,set_akun_ralan.Utang_Jasa_Medik_Petugas_Radiologi_Ralan,"
                    + "set_akun_ralan.Beban_Kso_Radiologi_Ralan,set_akun_ralan.Utang_Kso_Radiologi_Ralan,set_akun_ralan.HPP_Persediaan_Radiologi_Rawat_Jalan,"
                    + "set_akun_ralan.Persediaan_BHP_Radiologi_Rawat_Jalan,set_akun_ralan.Beban_Jasa_Sarana_Radiologi_Ralan,set_akun_ralan.Utang_Jasa_Sarana_Radiologi_Ralan,"
                    + "set_akun_ralan.Beban_Jasa_Perujuk_Radiologi_Ralan,set_akun_ralan.Utang_Jasa_Perujuk_Radiologi_Ralan,set_akun_ralan.Beban_Jasa_Menejemen_Radiologi_Ralan,"
                    + "set_akun_ralan.Utang_Jasa_Menejemen_Radiologi_Ralan from set_akun_ralan");
            try {
                rsrekening = psrekening.executeQuery();
                while (rsrekening.next()) {
                    Suspen_Piutang_Radiologi_Ralan = rsrekening.getString("Suspen_Piutang_Radiologi_Ralan");
                    Radiologi_Ralan = rsrekening.getString("Radiologi_Ralan");
                    Beban_Jasa_Medik_Dokter_Radiologi_Ralan = rsrekening
                            .getString("Beban_Jasa_Medik_Dokter_Radiologi_Ralan");
                    Utang_Jasa_Medik_Dokter_Radiologi_Ralan = rsrekening
                            .getString("Utang_Jasa_Medik_Dokter_Radiologi_Ralan");
                    Beban_Jasa_Medik_Petugas_Radiologi_Ralan = rsrekening
                            .getString("Beban_Jasa_Medik_Petugas_Radiologi_Ralan");
                    Utang_Jasa_Medik_Petugas_Radiologi_Ralan = rsrekening
                            .getString("Utang_Jasa_Medik_Petugas_Radiologi_Ralan");
                    Beban_Kso_Radiologi_Ralan = rsrekening.getString("Beban_Kso_Radiologi_Ralan");
                    Utang_Kso_Radiologi_Ralan = rsrekening.getString("Utang_Kso_Radiologi_Ralan");
                    HPP_Persediaan_Radiologi_Rawat_Jalan = rsrekening.getString("HPP_Persediaan_Radiologi_Rawat_Jalan");
                    Persediaan_BHP_Radiologi_Rawat_Jalan = rsrekening.getString("Persediaan_BHP_Radiologi_Rawat_Jalan");
                    Beban_Jasa_Sarana_Radiologi_Ralan = rsrekening.getString("Beban_Jasa_Sarana_Radiologi_Ralan");
                    Utang_Jasa_Sarana_Radiologi_Ralan = rsrekening.getString("Utang_Jasa_Sarana_Radiologi_Ralan");
                    Beban_Jasa_Perujuk_Radiologi_Ralan = rsrekening.getString("Beban_Jasa_Perujuk_Radiologi_Ralan");
                    Utang_Jasa_Perujuk_Radiologi_Ralan = rsrekening.getString("Utang_Jasa_Perujuk_Radiologi_Ralan");
                    Beban_Jasa_Menejemen_Radiologi_Ralan = rsrekening.getString("Beban_Jasa_Menejemen_Radiologi_Ralan");
                    Utang_Jasa_Menejemen_Radiologi_Ralan = rsrekening.getString("Utang_Jasa_Menejemen_Radiologi_Ralan");
                }
            } catch (Exception e) {
                System.out.println("Notif Rekening : " + e);
            } finally {
                if (rsrekening != null) {
                    rsrekening.close();
                }
                if (psrekening != null) {
                    psrekening.close();
                }
            }
        } catch (Exception e) {
            System.out.println(e);
        }

        HTMLEditorKit kit = new HTMLEditorKit();
        LoadHTML.setEditable(true);
        LoadHTML.setEditorKit(kit);
        StyleSheet styleSheet = kit.getStyleSheet();
        styleSheet.addRule(
                ".isi td{border-right: 1px solid #e2e7dd;font: 8.5px Arial;height:12px;border-bottom: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"
                + ".isi2 td{font: 8.5px Arial;border:none;height:12px;background: #ffffff;color:#323232;}"
                + ".isi3 td{border-right: 1px solid #e2e7dd;font: 8.5px Arial;height:12px;border-top: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"
                + ".isi4 td{font: 11px Arial;height:12px;border-top: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"
                + ".isi5 td{font: 8.5px Arial;border:none;height:12px;background: #ffffff;color:#AA0000;}"
                + ".isi6 td{font: 8.5px Arial;border:none;height:12px;background: #ffffff;color:#FF0000;}"
                + ".isi7 td{font: 8.5px Arial;border:none;height:12px;background: #ffffff;color:#C8C800;}"
                + ".isi8 td{font: 8.5px Arial;border:none;height:12px;background: #ffffff;color:#00AA00;}"
                + ".isi9 td{font: 8.5px Arial;border:none;height:12px;background: #ffffff;color:#969696;}");
        Document doc = kit.createDefaultDocument();
        LoadHTML.setDocument(doc);
        LoadHTML.setEditable(false);
        LoadHTML.addHyperlinkListener(e -> {
            if (HyperlinkEvent.EventType.ACTIVATED.equals(e.getEventType())) {
              Desktop desktop = Desktop.getDesktop();
              try {
                desktop.browse(e.getURL().toURI());
              } catch (Exception ex) {
                ex.printStackTrace();
              }
            }
        });

        // RSPK: daftar & panel foto langsung tampil berdampingan (tidak perlu klik tombol tampil/sembunyi)
        ChkAccor.setSelected(true);
        isPhoto();
        internalFrame1.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                if (ChkAccor.isSelected()) {
        isPhoto();
                    internalFrame1.revalidate();
                }
            }
        });
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated
    // <editor-fold defaultstate="collapsed" desc="Generated
    // <editor-fold defaultstate="collapsed" desc="Generated
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        Kd2 = new widget.TextBox();
        jPopupMenu1 = new widget.PopupMenu();
        UploadPDF = new widget.MenuItem();
        MnCetakNota = new widget.MenuItem();
        MnUbahDokterPetugas = new widget.MenuItem();
        ppBerkasDigital = new widget.MenuItem();
        ppRiwayat = new widget.MenuItem();
        Penjab = new widget.TextBox();
        Jk = new widget.TextBox();
        Umur = new widget.TextBox();
        Alamat = new widget.TextBox();
        NoRM = new widget.TextBox();
        WindowGantiDokterParamedis = new javax.swing.JDialog();
        internalFrame5 = new widget.InternalFrame();
        FormInput = new widget.panelisi();
        BtnSimpan4 = new widget.Button();
        BtnCloseIn4 = new widget.Button();
        jLabel7 = new widget.Label();
        KodePj = new widget.TextBox();
        NmDokterPj = new widget.TextBox();
        btnDokterPj = new widget.Button();
        btnDokter = new widget.Button();
        NmPerujuk = new widget.TextBox();
        KodePerujuk = new widget.TextBox();
        jLabel9 = new widget.Label();
        jLabel12 = new widget.Label();
        KdPtgUbah = new widget.TextBox();
        NmPtgUbah = new widget.TextBox();
        btnPetugas1 = new widget.Button();
        Petugas = new widget.TextBox();
        WindowURLSertisign = new javax.swing.JDialog();
        internalFrame9 = new widget.InternalFrame();
        jLabel43 = new widget.Label();
        panelisi6 = new widget.panelisi();
        BtnCloseUrl = new widget.Button();
        BtnBukaURL = new widget.Button();
        jLabel44 = new widget.Label();
        URLSertisign = new widget.TextBox();
        BtnDownloadFile = new widget.Button();
        BtnDownloadBukaFile = new widget.Button();
        WindowPhrase = new javax.swing.JDialog();
        internalFrame8 = new widget.InternalFrame();
        jLabel45 = new widget.Label();
        panelisi5 = new widget.panelisi();
        BtnClosePhrase = new widget.Button();
        BtnSimpanTandaTangan = new widget.Button();
        jLabel46 = new widget.Label();
        Phrase = new widget.PasswordBox();
        internalFrame1 = new widget.InternalFrame();
        scrollPane1 = new widget.ScrollPane();
        tbDokter = new widget.Table();
        panelisi3 = new widget.panelisi();
        label15 = new widget.Label();
        NoRawat = new widget.TextBox();
        label11 = new widget.Label();
        Tgl1 = new widget.Tanggal();
        label16 = new widget.Label();
        label13 = new widget.Label();
        kdmem = new widget.TextBox();
        kdptg = new widget.TextBox();
        nmmem = new widget.TextBox();
        nmptg = new widget.TextBox();
        btnPasien = new widget.Button();
        btnPetugas = new widget.Button();
        label18 = new widget.Label();
        Tgl2 = new widget.Tanggal();
        panelisi1 = new widget.panelisi();
        label10 = new widget.Label();
        TCari = new widget.TextBox();
        BtnCari = new widget.Button();
        label9 = new widget.Label();
        BtnHapus = new widget.Button();
        BtnAll = new widget.Button();
        BtnPrint = new widget.Button();
        BtnKeluar = new widget.Button();
        PanelAccor = new widget.PanelBiasa();
        ChkAccor = new widget.CekBox();
        TabData = new widget.TabPane();
        FormPhoto = new widget.PanelBiasa();
        FormPass2 = new widget.PanelBiasa();
        btnAmbilPhoto = new widget.Button();
        BtnRefreshPhoto = new widget.Button();
        BtnKirimOrthanc = new widget.Button();
        btnDicomRouter = new widget.Button();
        BtnWAPasien = new widget.Button();
        BtnWAPT = new widget.Button();
        Scroll4 = new widget.ScrollPane();
        LoadHTML = new widget.editorpane();
        FormHasilRadiologi = new widget.PanelBiasa();
        Scroll3 = new widget.ScrollPane();
        HasilPeriksa = new widget.TextArea();
        panelGlass6 = new widget.panelisi();
        btnAmbilPhoto1 = new widget.Button();
        BtnGenerateAI = new widget.Button();
        BtnSimpan = new widget.Button();
        BtnPrint1 = new widget.Button();
        FormOrthan = new widget.PanelBiasa();
        Scroll5 = new widget.ScrollPane();
        tbListDicom = new widget.Table();
        panelGlass7 = new widget.panelisi();
        btnDicom = new widget.Button();
        PanelDataDicari = new widget.panelisi();
        label17 = new widget.Label();
        NoRawatDicari = new widget.Label();
        label19 = new widget.Label();
        TglDicari = new widget.Label();
        JamDicari = new widget.Label();
        label20 = new widget.Label();
        PasienDicari = new widget.Label();

        Kd2.setName("Kd2"); // NOI18N
        Kd2.setPreferredSize(new java.awt.Dimension(207, 23));

        jPopupMenu1.setName("jPopupMenu1"); // NOI18N

        UploadPDF.setBackground(new java.awt.Color(255, 255, 254));
        UploadPDF.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        UploadPDF.setForeground(new java.awt.Color(50, 50, 50));
        UploadPDF.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png"))); // NOI18N
        UploadPDF.setText("Upload PDF ke Berkas Digital");
        UploadPDF.setName("UploadPDF"); // NOI18N
        UploadPDF.setPreferredSize(new java.awt.Dimension(220, 26));
        UploadPDF.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                UploadPDFActionPerformed(evt);
            }
        });
        jPopupMenu1.add(UploadPDF);

        MnCetakNota.setBackground(new java.awt.Color(255, 255, 254));
        MnCetakNota.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        MnCetakNota.setForeground(new java.awt.Color(50, 50, 50));
        MnCetakNota.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png"))); // NOI18N
        MnCetakNota.setText("Cetak Nota Radiologi");
        MnCetakNota.setName("MnCetakNota"); // NOI18N
        MnCetakNota.setPreferredSize(new java.awt.Dimension(220, 28));
        MnCetakNota.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                MnCetakNotaActionPerformed(evt);
            }
        });
        jPopupMenu1.add(MnCetakNota);

        MnUbahDokterPetugas.setBackground(new java.awt.Color(255, 255, 254));
        MnUbahDokterPetugas.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        MnUbahDokterPetugas.setForeground(new java.awt.Color(50, 50, 50));
        MnUbahDokterPetugas.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png"))); // NOI18N
        MnUbahDokterPetugas.setText("Ubah P.J.Rad, Perujuk & Petugas");
        MnUbahDokterPetugas.setName("MnUbahDokterPetugas"); // NOI18N
        MnUbahDokterPetugas.setPreferredSize(new java.awt.Dimension(220, 28));
        MnUbahDokterPetugas.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                MnUbahDokterPetugasActionPerformed(evt);
            }
        });
        jPopupMenu1.add(MnUbahDokterPetugas);

        ppBerkasDigital.setBackground(new java.awt.Color(255, 255, 254));
        ppBerkasDigital.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        ppBerkasDigital.setForeground(new java.awt.Color(50, 50, 50));
        ppBerkasDigital.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png"))); // NOI18N
        ppBerkasDigital.setText("Berkas Digital Perawatan");
        ppBerkasDigital.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        ppBerkasDigital.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
        ppBerkasDigital.setName("ppBerkasDigital"); // NOI18N
        ppBerkasDigital.setPreferredSize(new java.awt.Dimension(220, 28));
        ppBerkasDigital.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ppBerkasDigitalBtnPrintActionPerformed(evt);
            }
        });
        jPopupMenu1.add(ppBerkasDigital);

        ppRiwayat.setBackground(new java.awt.Color(255, 255, 254));
        ppRiwayat.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        ppRiwayat.setForeground(new java.awt.Color(50, 50, 50));
        ppRiwayat.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/category.png"))); // NOI18N
        ppRiwayat.setText("Riwayat Perawatan");
        ppRiwayat.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        ppRiwayat.setHorizontalTextPosition(javax.swing.SwingConstants.RIGHT);
        ppRiwayat.setName("ppRiwayat"); // NOI18N
        ppRiwayat.setPreferredSize(new java.awt.Dimension(220, 28));
        ppRiwayat.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ppRiwayatBtnPrintActionPerformed(evt);
            }
        });
        jPopupMenu1.add(ppRiwayat);

        Penjab.setEditable(false);
        Penjab.setFocusTraversalPolicyProvider(true);
        Penjab.setName("Penjab"); // NOI18N
        Penjab.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                PenjabKeyPressed(evt);
            }
        });

        Jk.setEditable(false);
        Jk.setFocusTraversalPolicyProvider(true);
        Jk.setName("Jk"); // NOI18N

        Umur.setEditable(false);
        Umur.setHighlighter(null);
        Umur.setName("Umur"); // NOI18N

        Alamat.setEditable(false);
        Alamat.setHighlighter(null);
        Alamat.setName("Alamat"); // NOI18N

        NoRM.setName("NoRM"); // NOI18N
        NoRM.setPreferredSize(new java.awt.Dimension(207, 23));

        WindowGantiDokterParamedis.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        WindowGantiDokterParamedis.setName("WindowGantiDokterParamedis"); // NOI18N
        WindowGantiDokterParamedis.setUndecorated(true);
        WindowGantiDokterParamedis.setResizable(false);

        internalFrame5.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(239, 244, 234)), "::[ Ubah P.J.Rad, Perujuk & Petugas ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame5.setName("internalFrame5"); // NOI18N
        internalFrame5.setLayout(new java.awt.BorderLayout(1, 1));

        FormInput.setName("FormInput"); // NOI18N
        FormInput.setPreferredSize(new java.awt.Dimension(89, 434));
        FormInput.setLayout(null);

        BtnSimpan4.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpan4.setMnemonic('S');
        BtnSimpan4.setText("Simpan");
        BtnSimpan4.setToolTipText("Alt+S");
        BtnSimpan4.setName("BtnSimpan4"); // NOI18N
        BtnSimpan4.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpan4ActionPerformed(evt);
            }
        });
        FormInput.add(BtnSimpan4);
        BtnSimpan4.setBounds(470, 15, 100, 30);

        BtnCloseIn4.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/cross.png"))); // NOI18N
        BtnCloseIn4.setMnemonic('U');
        BtnCloseIn4.setText("Tutup");
        BtnCloseIn4.setToolTipText("Alt+U");
        BtnCloseIn4.setName("BtnCloseIn4"); // NOI18N
        BtnCloseIn4.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCloseIn4ActionPerformed(evt);
            }
        });
        FormInput.add(BtnCloseIn4);
        BtnCloseIn4.setBounds(470, 60, 100, 30);

        jLabel7.setText("Dokter P.J. :");
        jLabel7.setName("jLabel7"); // NOI18N
        FormInput.add(jLabel7);
        jLabel7.setBounds(0, 12, 92, 23);

        KodePj.setEditable(false);
        KodePj.setName("KodePj"); // NOI18N
        FormInput.add(KodePj);
        KodePj.setBounds(95, 12, 113, 23);

        NmDokterPj.setEditable(false);
        NmDokterPj.setHighlighter(null);
        NmDokterPj.setName("NmDokterPj"); // NOI18N
        FormInput.add(NmDokterPj);
        NmDokterPj.setBounds(210, 12, 208, 23);

        btnDokterPj.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnDokterPj.setMnemonic('4');
        btnDokterPj.setToolTipText("ALt+4");
        btnDokterPj.setName("btnDokterPj"); // NOI18N
        btnDokterPj.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDokterPjActionPerformed(evt);
            }
        });
        FormInput.add(btnDokterPj);
        btnDokterPj.setBounds(420, 12, 28, 23);

        btnDokter.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnDokter.setMnemonic('4');
        btnDokter.setToolTipText("ALt+4");
        btnDokter.setName("btnDokter"); // NOI18N
        btnDokter.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDokterActionPerformed(evt);
            }
        });
        FormInput.add(btnDokter);
        btnDokter.setBounds(420, 42, 28, 23);

        NmPerujuk.setEditable(false);
        NmPerujuk.setHighlighter(null);
        NmPerujuk.setName("NmPerujuk"); // NOI18N
        FormInput.add(NmPerujuk);
        NmPerujuk.setBounds(210, 42, 208, 23);

        KodePerujuk.setName("KodePerujuk"); // NOI18N
        KodePerujuk.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                KodePerujukKeyPressed(evt);
            }
        });
        FormInput.add(KodePerujuk);
        KodePerujuk.setBounds(95, 42, 113, 23);

        jLabel9.setText("Dokter Perujuk :");
        jLabel9.setName("jLabel9"); // NOI18N
        FormInput.add(jLabel9);
        jLabel9.setBounds(0, 42, 92, 23);

        jLabel12.setText("Petugas :");
        jLabel12.setName("jLabel12"); // NOI18N
        FormInput.add(jLabel12);
        jLabel12.setBounds(0, 72, 92, 23);

        KdPtgUbah.setName("KdPtgUbah"); // NOI18N
        KdPtgUbah.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                KdPtgUbahKeyPressed(evt);
            }
        });
        FormInput.add(KdPtgUbah);
        KdPtgUbah.setBounds(95, 72, 113, 23);

        NmPtgUbah.setEditable(false);
        NmPtgUbah.setName("NmPtgUbah"); // NOI18N
        FormInput.add(NmPtgUbah);
        NmPtgUbah.setBounds(210, 72, 208, 23);

        btnPetugas1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnPetugas1.setMnemonic('2');
        btnPetugas1.setToolTipText("Alt+2");
        btnPetugas1.setName("btnPetugas1"); // NOI18N
        btnPetugas1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnPetugas1ActionPerformed(evt);
            }
        });
        FormInput.add(btnPetugas1);
        btnPetugas1.setBounds(420, 72, 28, 23);

        internalFrame5.add(FormInput, java.awt.BorderLayout.CENTER);

        WindowGantiDokterParamedis.getContentPane().add(internalFrame5, java.awt.BorderLayout.CENTER);

        Petugas.setEditable(false);
        Petugas.setHighlighter(null);
        Petugas.setName("Petugas"); // NOI18N

        WindowURLSertisign.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        WindowURLSertisign.setModal(true);
        WindowURLSertisign.setName("WindowURLSertisign"); // NOI18N
        WindowURLSertisign.setUndecorated(true);
        WindowURLSertisign.setResizable(false);

        internalFrame9.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ URL File Hasil Tanda Tangan Sertisign ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 11), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame9.setName("internalFrame9"); // NOI18N
        internalFrame9.setLayout(new java.awt.BorderLayout());

        jLabel43.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jLabel43.setText("%");
        jLabel43.setName("jLabel43"); // NOI18N
        internalFrame9.add(jLabel43, java.awt.BorderLayout.CENTER);

        panelisi6.setName("panelisi6"); // NOI18N
        panelisi6.setPreferredSize(new java.awt.Dimension(100, 44));
        panelisi6.setLayout(null);

        BtnCloseUrl.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/cross.png"))); // NOI18N
        BtnCloseUrl.setMnemonic('T');
        BtnCloseUrl.setText("Tutup");
        BtnCloseUrl.setToolTipText("Alt+T");
        BtnCloseUrl.setName("BtnCloseUrl"); // NOI18N
        BtnCloseUrl.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCloseUrlActionPerformed(evt);
            }
        });
        panelisi6.add(BtnCloseUrl);
        BtnCloseUrl.setBounds(450, 40, 100, 30);

        BtnBukaURL.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        BtnBukaURL.setMnemonic('B');
        BtnBukaURL.setText("Buka URL");
        BtnBukaURL.setToolTipText("Alt+B");
        BtnBukaURL.setName("BtnBukaURL"); // NOI18N
        BtnBukaURL.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnBukaURLActionPerformed(evt);
            }
        });
        panelisi6.add(BtnBukaURL);
        BtnBukaURL.setBounds(10, 40, 105, 30);

        jLabel44.setText("URL :");
        jLabel44.setName("jLabel44"); // NOI18N
        panelisi6.add(jLabel44);
        jLabel44.setBounds(0, 10, 40, 23);

        URLSertisign.setEditable(false);
        URLSertisign.setHighlighter(null);
        URLSertisign.setName("URLSertisign"); // NOI18N
        panelisi6.add(URLSertisign);
        URLSertisign.setBounds(44, 10, 505, 23);

        BtnDownloadFile.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnDownloadFile.setMnemonic('D');
        BtnDownloadFile.setText("Download File");
        BtnDownloadFile.setToolTipText("Alt+D");
        BtnDownloadFile.setName("BtnDownloadFile"); // NOI18N
        BtnDownloadFile.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnDownloadFileActionPerformed(evt);
            }
        });
        panelisi6.add(BtnDownloadFile);
        BtnDownloadFile.setBounds(125, 40, 130, 30);

        BtnDownloadBukaFile.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/preview-16x16.png"))); // NOI18N
        BtnDownloadBukaFile.setMnemonic('F');
        BtnDownloadBukaFile.setText("Download & Buka File");
        BtnDownloadBukaFile.setToolTipText("Alt+F");
        BtnDownloadBukaFile.setName("BtnDownloadBukaFile"); // NOI18N
        BtnDownloadBukaFile.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnDownloadBukaFileActionPerformed(evt);
            }
        });
        panelisi6.add(BtnDownloadBukaFile);
        BtnDownloadBukaFile.setBounds(265, 40, 175, 30);

        internalFrame9.add(panelisi6, java.awt.BorderLayout.CENTER);

        WindowURLSertisign.getContentPane().add(internalFrame9, java.awt.BorderLayout.CENTER);

        WindowPhrase.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        WindowPhrase.setModal(true);
        WindowPhrase.setName("WindowPhrase"); // NOI18N
        WindowPhrase.setUndecorated(true);
        WindowPhrase.setResizable(false);

        internalFrame8.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ E-Sign / Tanda Tangan Elektronik ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 11), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame8.setName("internalFrame8"); // NOI18N
        internalFrame8.setLayout(new java.awt.BorderLayout());

        jLabel45.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jLabel45.setText("%");
        jLabel45.setName("jLabel45"); // NOI18N
        internalFrame8.add(jLabel45, java.awt.BorderLayout.CENTER);

        panelisi5.setName("panelisi5"); // NOI18N
        panelisi5.setPreferredSize(new java.awt.Dimension(100, 44));
        panelisi5.setLayout(null);

        BtnClosePhrase.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/cross.png"))); // NOI18N
        BtnClosePhrase.setMnemonic('U');
        BtnClosePhrase.setText("Batal");
        BtnClosePhrase.setToolTipText("Alt+U");
        BtnClosePhrase.setName("BtnClosePhrase"); // NOI18N
        BtnClosePhrase.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnClosePhraseActionPerformed(evt);
            }
        });
        panelisi5.add(BtnClosePhrase);
        BtnClosePhrase.setBounds(200, 40, 100, 30);

        BtnSimpanTandaTangan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpanTandaTangan.setMnemonic('S');
        BtnSimpanTandaTangan.setText("Simpan");
        BtnSimpanTandaTangan.setToolTipText("Alt+S");
        BtnSimpanTandaTangan.setName("BtnSimpanTandaTangan"); // NOI18N
        BtnSimpanTandaTangan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpanTandaTanganActionPerformed(evt);
            }
        });
        panelisi5.add(BtnSimpanTandaTangan);
        BtnSimpanTandaTangan.setBounds(10, 40, 100, 30);

        jLabel46.setText("Masukkan Passphrase :");
        jLabel46.setName("jLabel46"); // NOI18N
        panelisi5.add(jLabel46);
        jLabel46.setBounds(0, 10, 130, 23);

        Phrase.setForeground(new java.awt.Color(0, 0, 0));
        Phrase.setName("Phrase"); // NOI18N
        Phrase.setOpaque(true);
        panelisi5.add(Phrase);
        Phrase.setBounds(134, 10, 160, 23);

        internalFrame8.add(panelisi5, java.awt.BorderLayout.CENTER);

        WindowPhrase.getContentPane().add(internalFrame8, java.awt.BorderLayout.CENTER);

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setUndecorated(true);
        setResizable(false);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowOpened(java.awt.event.WindowEvent evt) {
                formWindowOpened(evt);
            }
        });

        internalFrame1.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Data Pemeriksaan Radiologi ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50))); // NOI18N
        internalFrame1.setName("internalFrame1"); // NOI18N
        internalFrame1.setLayout(new java.awt.BorderLayout(1, 1));

        scrollPane1.setName("scrollPane1"); // NOI18N
        scrollPane1.setOpaque(true);

        tbDokter.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {},
                {},
                {},
                {}
            },
            new String [] {

            }
        ));
        tbDokter.setComponentPopupMenu(jPopupMenu1);
        tbDokter.setName("tbDokter"); // NOI18N
        tbDokter.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                tbDokterMouseClicked(evt);
            }
        });
        tbDokter.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                tbDokterKeyPressed(evt);
            }
        });
        scrollPane1.setViewportView(tbDokter);

        internalFrame1.add(scrollPane1, java.awt.BorderLayout.CENTER);

        panelisi3.setName("panelisi3"); // NOI18N
        panelisi3.setPreferredSize(new java.awt.Dimension(100, 73));
        panelisi3.setLayout(null);

        label15.setText("No.Rawat :");
        label15.setName("label15"); // NOI18N
        label15.setPreferredSize(new java.awt.Dimension(60, 23));
        panelisi3.add(label15);
        label15.setBounds(0, 10, 75, 23);

        NoRawat.setName("NoRawat"); // NOI18N
        NoRawat.setPreferredSize(new java.awt.Dimension(207, 23));
        NoRawat.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                NoRawatKeyPressed(evt);
            }
        });
        panelisi3.add(NoRawat);
        NoRawat.setBounds(79, 10, 226, 23);

        label11.setText("Tanggal :");
        label11.setName("label11"); // NOI18N
        label11.setPreferredSize(new java.awt.Dimension(70, 23));
        panelisi3.add(label11);
        label11.setBounds(0, 40, 75, 23);

        Tgl1.setDisplayFormat("dd-MM-yyyy");
        Tgl1.setName("Tgl1"); // NOI18N
        Tgl1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                Tgl1KeyPressed(evt);
            }
        });
        panelisi3.add(Tgl1);
        Tgl1.setBounds(79, 40, 100, 23);

        label16.setText("Pasien :");
        label16.setName("label16"); // NOI18N
        label16.setPreferredSize(new java.awt.Dimension(60, 23));
        panelisi3.add(label16);
        label16.setBounds(385, 10, 60, 23);

        label13.setText("Petugas :");
        label13.setName("label13"); // NOI18N
        label13.setPreferredSize(new java.awt.Dimension(70, 23));
        panelisi3.add(label13);
        label13.setBounds(385, 40, 60, 23);

        kdmem.setName("kdmem"); // NOI18N
        kdmem.setPreferredSize(new java.awt.Dimension(80, 23));
        kdmem.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                kdmemKeyPressed(evt);
            }
        });
        panelisi3.add(kdmem);
        kdmem.setBounds(449, 10, 80, 23);

        kdptg.setName("kdptg"); // NOI18N
        kdptg.setPreferredSize(new java.awt.Dimension(80, 23));
        kdptg.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                kdptgKeyPressed(evt);
            }
        });
        panelisi3.add(kdptg);
        kdptg.setBounds(449, 40, 80, 23);

        nmmem.setEditable(false);
        nmmem.setName("nmmem"); // NOI18N
        nmmem.setPreferredSize(new java.awt.Dimension(207, 23));
        panelisi3.add(nmmem);
        nmmem.setBounds(531, 10, 240, 23);

        nmptg.setEditable(false);
        nmptg.setName("nmptg"); // NOI18N
        nmptg.setPreferredSize(new java.awt.Dimension(207, 23));
        panelisi3.add(nmptg);
        nmptg.setBounds(531, 40, 240, 23);

        btnPasien.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnPasien.setMnemonic('1');
        btnPasien.setToolTipText("Alt+1");
        btnPasien.setName("btnPasien"); // NOI18N
        btnPasien.setPreferredSize(new java.awt.Dimension(28, 23));
        btnPasien.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnPasienActionPerformed(evt);
            }
        });
        panelisi3.add(btnPasien);
        btnPasien.setBounds(774, 10, 28, 23);

        btnPetugas.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnPetugas.setMnemonic('2');
        btnPetugas.setToolTipText("Alt+2");
        btnPetugas.setName("btnPetugas"); // NOI18N
        btnPetugas.setPreferredSize(new java.awt.Dimension(28, 23));
        btnPetugas.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnPetugasActionPerformed(evt);
            }
        });
        panelisi3.add(btnPetugas);
        btnPetugas.setBounds(774, 40, 28, 23);

        label18.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        label18.setText("s.d.");
        label18.setName("label18"); // NOI18N
        label18.setPreferredSize(new java.awt.Dimension(70, 23));
        panelisi3.add(label18);
        label18.setBounds(178, 40, 30, 23);

        Tgl2.setDisplayFormat("dd-MM-yyyy");
        Tgl2.setName("Tgl2"); // NOI18N
        Tgl2.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                Tgl2KeyPressed(evt);
            }
        });
        panelisi3.add(Tgl2);
        Tgl2.setBounds(205, 40, 100, 23);

        internalFrame1.add(panelisi3, java.awt.BorderLayout.PAGE_START);

        panelisi1.setName("panelisi1"); // NOI18N
        panelisi1.setPreferredSize(new java.awt.Dimension(100, 56));
        panelisi1.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 9));

        label10.setText("Key Word :");
        label10.setName("label10"); // NOI18N
        label10.setPreferredSize(new java.awt.Dimension(70, 23));
        panelisi1.add(label10);

        TCari.setName("TCari"); // NOI18N
        TCari.setPreferredSize(new java.awt.Dimension(170, 23));
        TCari.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                TCariKeyPressed(evt);
            }
        });
        panelisi1.add(TCari);

        BtnCari.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/accept.png"))); // NOI18N
        BtnCari.setMnemonic('5');
        BtnCari.setToolTipText("Alt+5");
        BtnCari.setName("BtnCari"); // NOI18N
        BtnCari.setPreferredSize(new java.awt.Dimension(28, 23));
        BtnCari.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnCariActionPerformed(evt);
            }
        });
        BtnCari.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnCariKeyPressed(evt);
            }
        });
        panelisi1.add(BtnCari);

        label9.setName("label9"); // NOI18N
        label9.setPreferredSize(new java.awt.Dimension(100, 30));
        panelisi1.add(label9);

        BtnHapus.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/stop_f2.png"))); // NOI18N
        BtnHapus.setMnemonic('H');
        BtnHapus.setText("Hapus");
        BtnHapus.setToolTipText("Alt+H");
        BtnHapus.setName("BtnHapus"); // NOI18N
        BtnHapus.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnHapus.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnHapusActionPerformed(evt);
            }
        });
        BtnHapus.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnHapusKeyPressed(evt);
            }
        });
        panelisi1.add(BtnHapus);

        BtnAll.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Search-16x16.png"))); // NOI18N
        BtnAll.setMnemonic('M');
        BtnAll.setText("Semua");
        BtnAll.setToolTipText("Alt+M");
        BtnAll.setName("BtnAll"); // NOI18N
        BtnAll.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnAll.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnAllActionPerformed(evt);
            }
        });
        BtnAll.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnAllKeyPressed(evt);
            }
        });
        panelisi1.add(BtnAll);

        BtnPrint.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/b_print.png"))); // NOI18N
        BtnPrint.setMnemonic('T');
        BtnPrint.setText("Cetak");
        BtnPrint.setToolTipText("Alt+T");
        BtnPrint.setName("BtnPrint"); // NOI18N
        BtnPrint.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnPrint.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnPrintActionPerformed(evt);
            }
        });
        BtnPrint.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnPrintKeyPressed(evt);
            }
        });
        panelisi1.add(BtnPrint);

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
        BtnKeluar.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnKeluarKeyPressed(evt);
            }
        });
        panelisi1.add(BtnKeluar);

        internalFrame1.add(panelisi1, java.awt.BorderLayout.PAGE_END);

        PanelAccor.setBackground(new java.awt.Color(255, 255, 255));
        PanelAccor.setName("PanelAccor"); // NOI18N
        PanelAccor.setPreferredSize(new java.awt.Dimension(445, 43));
        PanelAccor.setLayout(new java.awt.BorderLayout(1, 1));

        ChkAccor.setBackground(new java.awt.Color(255, 250, 250));
        ChkAccor.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/kiri.png"))); // NOI18N
        ChkAccor.setSelected(true);
        ChkAccor.setFocusable(false);
        ChkAccor.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        ChkAccor.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        ChkAccor.setName("ChkAccor"); // NOI18N
        ChkAccor.setPreferredSize(new java.awt.Dimension(15, 20));
        ChkAccor.setRolloverIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/kiri.png"))); // NOI18N
        ChkAccor.setRolloverSelectedIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/kanan.png"))); // NOI18N
        ChkAccor.setSelectedIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/kanan.png"))); // NOI18N
        ChkAccor.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ChkAccorActionPerformed(evt);
            }
        });
        PanelAccor.add(ChkAccor, java.awt.BorderLayout.WEST);

        TabData.setBackground(new java.awt.Color(254, 255, 254));
        TabData.setForeground(new java.awt.Color(50, 50, 50));
        TabData.setFont(new java.awt.Font("Tahoma", 0, 12)); // NOI18N
        TabData.setName("TabData"); // NOI18N
        TabData.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                TabDataMouseClicked(evt);
            }
        });

        FormPhoto.setBackground(new java.awt.Color(255, 255, 255));
        FormPhoto.setBorder(null);
        FormPhoto.setName("FormPhoto"); // NOI18N
        FormPhoto.setPreferredSize(new java.awt.Dimension(400, 700));
        FormPhoto.setLayout(new java.awt.BorderLayout());

        FormPass2.setBackground(new java.awt.Color(255, 255, 255));
        FormPass2.setBorder(null);
        FormPass2.setName("FormPass2"); // NOI18N
        FormPass2.setPreferredSize(new java.awt.Dimension(115, 40));

        btnAmbilPhoto.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/plus_16.png"))); // NOI18N
        btnAmbilPhoto.setMnemonic('U');
        btnAmbilPhoto.setToolTipText("Ambil");
        btnAmbilPhoto.setName("btnAmbilPhoto"); // NOI18N
        btnAmbilPhoto.setPreferredSize(new java.awt.Dimension(40, 30));
        btnAmbilPhoto.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAmbilPhotoActionPerformed(evt);
            }
        });
        FormPass2.add(btnAmbilPhoto);

        BtnRefreshPhoto.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/refresh.png"))); // NOI18N
        BtnRefreshPhoto.setMnemonic('U');
        BtnRefreshPhoto.setToolTipText("Refresh");
        BtnRefreshPhoto.setName("BtnRefreshPhoto"); // NOI18N
        BtnRefreshPhoto.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnRefreshPhotoActionPerformed(evt);
            }
        });
        FormPass2.add(BtnRefreshPhoto);

        BtnKirimOrthanc.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/2rightarrow.png"))); // NOI18N
        BtnKirimOrthanc.setMnemonic('U');
        BtnKirimOrthanc.setText("Kirim ORTHANC");
        BtnKirimOrthanc.setToolTipText("Alt+U");
        BtnKirimOrthanc.setName("BtnKirimOrthanc"); // NOI18N
        BtnKirimOrthanc.setPreferredSize(new java.awt.Dimension(140, 30));
        BtnKirimOrthanc.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnKirimOrthancActionPerformed(evt);
            }
        });
        FormPass2.add(BtnKirimOrthanc);

        btnDicomRouter.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        btnDicomRouter.setMnemonic('T');
        btnDicomRouter.setText("Kirim DICOMROUTER");
        btnDicomRouter.setToolTipText("Alt+T");
        btnDicomRouter.setName("btnDicomRouter"); // NOI18N
        btnDicomRouter.setPreferredSize(new java.awt.Dimension(160, 30));
        btnDicomRouter.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDicomRouterActionPerformed(evt);
            }
        });
        FormPass2.add(btnDicomRouter);

        BtnWAPasien.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/wa.png"))); // NOI18N
        BtnWAPasien.setText("Kirim ke Pasien");
        BtnWAPasien.setToolTipText("");
        BtnWAPasien.setName("BtnWAPasien"); // NOI18N
        BtnWAPasien.setPreferredSize(new java.awt.Dimension(150, 30));
        BtnWAPasien.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnWAPasienActionPerformed(evt);
            }
        });
        FormPass2.add(BtnWAPasien);

        BtnWAPT.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/wa.png"))); // NOI18N
        BtnWAPT.setText("Kirim ke PT");
        BtnWAPT.setToolTipText("");
        BtnWAPT.setName("BtnWAPT"); // NOI18N
        BtnWAPT.setPreferredSize(new java.awt.Dimension(150, 30));
        BtnWAPT.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnWAPTActionPerformed(evt);
            }
        });
        FormPass2.add(BtnWAPT);

        FormPhoto.add(FormPass2, java.awt.BorderLayout.PAGE_END);

        Scroll4.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(255, 255, 255)));
        Scroll4.setName("Scroll4"); // NOI18N
        Scroll4.setOpaque(true);
        Scroll4.setPreferredSize(new java.awt.Dimension(400, 400));

        LoadHTML.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 1, 1, 1));
        LoadHTML.setName("LoadHTML"); // NOI18N
        Scroll4.setViewportView(LoadHTML);

        FormPhoto.add(Scroll4, java.awt.BorderLayout.CENTER);

        TabData.addTab("Photo Radiologi", FormPhoto);

        FormHasilRadiologi.setBackground(new java.awt.Color(255, 255, 255));
        FormHasilRadiologi.setBorder(null);
        FormHasilRadiologi.setName("FormHasilRadiologi"); // NOI18N
        FormHasilRadiologi.setPreferredSize(new java.awt.Dimension(115, 73));
        FormHasilRadiologi.setLayout(new java.awt.BorderLayout(1, 1));

        Scroll3.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(255, 255, 255)));
        Scroll3.setName("Scroll3"); // NOI18N
        Scroll3.setOpaque(true);

        HasilPeriksa.setBorder(null);
        HasilPeriksa.setColumns(25);
        HasilPeriksa.setRows(40);
        HasilPeriksa.setName("HasilPeriksa"); // NOI18N
        Scroll3.setViewportView(HasilPeriksa);

        FormHasilRadiologi.add(Scroll3, java.awt.BorderLayout.CENTER);

        panelGlass6.setBorder(null);
        panelGlass6.setName("panelGlass6"); // NOI18N
        panelGlass6.setPreferredSize(new java.awt.Dimension(115, 40));

        btnAmbilPhoto1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png"))); // NOI18N
        btnAmbilPhoto1.setMnemonic('U');
        btnAmbilPhoto1.setText("Template");
        btnAmbilPhoto1.setToolTipText("Alt+U");
        btnAmbilPhoto1.setName("btnAmbilPhoto1"); // NOI18N
        btnAmbilPhoto1.setPreferredSize(new java.awt.Dimension(105, 30));
        btnAmbilPhoto1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnAmbilPhoto1ActionPerformed(evt);
            }
        });
        panelGlass6.add(btnAmbilPhoto1);

        BtnGenerateAI.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/Diversity-Avatars-Avatars-Robot-02.16.png"))); // NOI18N
        BtnGenerateAI.setText("Generate AI");
        BtnGenerateAI.setToolTipText("Susun draf hasil bacaan dengan Asisten AI dari jenis pemeriksaan, diagnosa klinis dan catatan temuan yang sudah diketik");
        BtnGenerateAI.setName("BtnGenerateAI"); // NOI18N
        BtnGenerateAI.setPreferredSize(new java.awt.Dimension(125, 30));
        BtnGenerateAI.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnGenerateAIActionPerformed(evt);
            }
        });
        panelGlass6.add(BtnGenerateAI);

        BtnSimpan.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png"))); // NOI18N
        BtnSimpan.setMnemonic('U');
        BtnSimpan.setText("Update");
        BtnSimpan.setToolTipText("Alt+U");
        BtnSimpan.setName("BtnSimpan"); // NOI18N
        BtnSimpan.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnSimpan.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnSimpanActionPerformed(evt);
            }
        });
        BtnSimpan.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnSimpanKeyPressed(evt);
            }
        });
        panelGlass6.add(BtnSimpan);

        BtnPrint1.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/b_print.png"))); // NOI18N
        BtnPrint1.setMnemonic('T');
        BtnPrint1.setText("Cetak");
        BtnPrint1.setToolTipText("Alt+T");
        BtnPrint1.setName("BtnPrint1"); // NOI18N
        BtnPrint1.setPreferredSize(new java.awt.Dimension(100, 30));
        BtnPrint1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                BtnPrint1ActionPerformed(evt);
            }
        });
        BtnPrint1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                BtnPrint1KeyPressed(evt);
            }
        });
        panelGlass6.add(BtnPrint1);

        FormHasilRadiologi.add(panelGlass6, java.awt.BorderLayout.PAGE_END);

        TabData.addTab("Hasil Bacaan Radiologi", FormHasilRadiologi);

        FormOrthan.setBackground(new java.awt.Color(255, 255, 255));
        FormOrthan.setBorder(null);
        FormOrthan.setName("FormOrthan"); // NOI18N
        FormOrthan.setPreferredSize(new java.awt.Dimension(115, 73));
        FormOrthan.setLayout(new java.awt.BorderLayout(1, 1));

        Scroll5.setBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(255, 255, 255)));
        Scroll5.setName("Scroll5"); // NOI18N
        Scroll5.setOpaque(true);

        tbListDicom.setName("tbListDicom"); // NOI18N
        tbListDicom.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                tbListDicomMouseClicked(evt);
            }
        });
        tbListDicom.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                tbListDicomKeyPressed(evt);
            }
        });
        Scroll5.setViewportView(tbListDicom);

        FormOrthan.add(Scroll5, java.awt.BorderLayout.CENTER);

        panelGlass7.setBorder(null);
        panelGlass7.setName("panelGlass7"); // NOI18N
        panelGlass7.setPreferredSize(new java.awt.Dimension(115, 40));

        btnDicom.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/item.png"))); // NOI18N
        btnDicom.setMnemonic('T');
        btnDicom.setText("Tampilkan DICOM");
        btnDicom.setToolTipText("Alt+T");
        btnDicom.setName("btnDicom"); // NOI18N
        btnDicom.setPreferredSize(new java.awt.Dimension(150, 30));
        btnDicom.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btnDicomActionPerformed(evt);
            }
        });
        panelGlass7.add(btnDicom);

        FormOrthan.add(panelGlass7, java.awt.BorderLayout.PAGE_END);

        TabData.addTab("Integrasi Orthanc", FormOrthan);

        PanelAccor.add(TabData, java.awt.BorderLayout.CENTER);

        PanelDataDicari.setBackground(new java.awt.Color(255, 250, 250));
        PanelDataDicari.setBorder(null);
        PanelDataDicari.setName("PanelDataDicari"); // NOI18N
        PanelDataDicari.setPreferredSize(new java.awt.Dimension(100, 44));
        PanelDataDicari.setWarnaAtas(new java.awt.Color(255, 250, 250));
        PanelDataDicari.setWarnaBawah(new java.awt.Color(255, 250, 250));
        PanelDataDicari.setLayout(null);

        label17.setText("No.Rawat :");
        label17.setName("label17"); // NOI18N
        label17.setPreferredSize(new java.awt.Dimension(65, 23));
        PanelDataDicari.add(label17);
        label17.setBounds(0, 10, 74, 23);

        NoRawatDicari.setBackground(new java.awt.Color(255, 255, 255));
        NoRawatDicari.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        NoRawatDicari.setName("NoRawatDicari"); // NOI18N
        NoRawatDicari.setPreferredSize(new java.awt.Dimension(105, 23));
        PanelDataDicari.add(NoRawatDicari);
        NoRawatDicari.setBounds(78, 10, 105, 23);

        label19.setText("Tanggal :");
        label19.setName("label19"); // NOI18N
        label19.setPreferredSize(new java.awt.Dimension(53, 23));
        PanelDataDicari.add(label19);
        label19.setBounds(185, 10, 55, 23);

        TglDicari.setBackground(new java.awt.Color(255, 255, 255));
        TglDicari.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        TglDicari.setName("TglDicari"); // NOI18N
        TglDicari.setPreferredSize(new java.awt.Dimension(65, 23));
        PanelDataDicari.add(TglDicari);
        TglDicari.setBounds(244, 10, 65, 23);

        JamDicari.setBackground(new java.awt.Color(255, 255, 255));
        JamDicari.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        JamDicari.setName("JamDicari"); // NOI18N
        JamDicari.setPreferredSize(new java.awt.Dimension(52, 23));
        PanelDataDicari.add(JamDicari);
        JamDicari.setBounds(311, 10, 52, 23);

        label20.setText("Pasien :");
        label20.setName("label20"); // NOI18N
        label20.setPreferredSize(new java.awt.Dimension(50, 23));
        PanelDataDicari.add(label20);
        label20.setBounds(368, 10, 51, 23);

        PasienDicari.setBackground(new java.awt.Color(255, 255, 255));
        PasienDicari.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        PasienDicari.setName("PasienDicari"); // NOI18N
        PasienDicari.setPreferredSize(new java.awt.Dimension(470, 23));
        PanelDataDicari.add(PasienDicari);
        PasienDicari.setBounds(423, 10, 270, 23);

        PanelAccor.add(PanelDataDicari, java.awt.BorderLayout.PAGE_START);

        internalFrame1.add(PanelAccor, java.awt.BorderLayout.EAST);

        getContentPane().add(internalFrame1, java.awt.BorderLayout.CENTER);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void btnPasienActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnPasienActionPerformed
        akses.setform("DlgCariPeriksaRadiologi");
        member.emptTeks();
        member.isCek();
            member.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            member.setLocationRelativeTo(internalFrame1);
        member.setAlwaysOnTop(false);
        member.setVisible(true);
    }//GEN-LAST:event_btnPasienActionPerformed

    private void btnPetugasActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnPetugasActionPerformed
        akses.setform("DlgCariPeriksaRadiologi");
        pilihan = "caripetugas";
        petugas.emptTeks();
        petugas.isCek();
            petugas.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            petugas.setLocationRelativeTo(internalFrame1);
        petugas.setAlwaysOnTop(false);
        petugas.setVisible(true);
    }//GEN-LAST:event_btnPetugasActionPerformed

    private void Tgl1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_Tgl1KeyPressed
        Valid.pindah(evt,kdmem,Tgl2);
    }//GEN-LAST:event_Tgl1KeyPressed

    private void kdmemKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_kdmemKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_PAGE_DOWN){
            Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=?", nmmem,kdmem.getText());
        }else if(evt.getKeyCode()==KeyEvent.VK_PAGE_UP){
            Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=?", nmmem,kdmem.getText());
            NoRawat.requestFocus();
        }else if(evt.getKeyCode()==KeyEvent.VK_UP){
            btnPasienActionPerformed(null);
        }else if(evt.getKeyCode()==KeyEvent.VK_ENTER){
            Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=?", nmmem,kdmem.getText());
            Tgl1.requestFocus();
        }
    }//GEN-LAST:event_kdmemKeyPressed

    private void NoRawatKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_NoRawatKeyPressed
        Valid.pindah(evt, BtnKeluar, kdptg);
    }//GEN-LAST:event_NoRawatKeyPressed

    private void kdptgKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_kdptgKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_PAGE_DOWN) {
            nmptg.setText(petugas.tampil3(kdptg.getText()));
        } else if (evt.getKeyCode() == KeyEvent.VK_PAGE_UP) {
            nmptg.setText(petugas.tampil3(kdptg.getText()));
            Tgl2.requestFocus();
        }else if(evt.getKeyCode()==KeyEvent.VK_UP){
            btnPetugasActionPerformed(null);
        }else if(evt.getKeyCode()==KeyEvent.VK_ENTER){
            nmptg.setText(petugas.tampil3(kdptg.getText()));
            NoRawat.requestFocus();
        }
    }//GEN-LAST:event_kdptgKeyPressed

    private void Tgl2KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_Tgl2KeyPressed
        Valid.pindah(evt, Tgl1,kdptg);
    }//GEN-LAST:event_Tgl2KeyPressed

    private void TCariKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_TCariKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_ENTER){
            BtnCariActionPerformed(null);
        }else if(evt.getKeyCode()==KeyEvent.VK_PAGE_DOWN){
            BtnCari.requestFocus();
        }else if(evt.getKeyCode()==KeyEvent.VK_PAGE_UP){
            BtnKeluar.requestFocus();
        }
    }//GEN-LAST:event_TCariKeyPressed

    private void BtnCariActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCariActionPerformed
        tampil();
    }//GEN-LAST:event_BtnCariActionPerformed

    private void BtnCariKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnCariKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnCariActionPerformed(null);
        }else{
            Valid.pindah(evt, TCari, BtnAll);
        }
    }//GEN-LAST:event_BtnCariKeyPressed

    private void BtnAllActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnAllActionPerformed
        TCari.setText("");
        NoRawat.setText("");
        kdmem.setText("");
        nmmem.setText("");
        kdptg.setText("");
        nmptg.setText("");
        tampil();
    }//GEN-LAST:event_BtnAllActionPerformed

    private void BtnAllKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnAllKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnAllActionPerformed(null);
        }else{
            Valid.pindah(evt, BtnHapus, BtnKeluar);
        }
    }//GEN-LAST:event_BtnAllKeyPressed

    private void BtnPrintActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnPrintActionPerformed
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        BtnCariActionPerformed(evt);
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis. Tidak ada data yang bisa anda print...!!!!");
            TCari.requestFocus();
        }else if(tabMode.getRowCount()!=0){
            try{
                widget.editorpane LoadHTMLCetak = new widget.editorpane();
                HTMLEditorKit kitCetak = new HTMLEditorKit();
                LoadHTMLCetak.setEditable(true);
                LoadHTMLCetak.setEditorKit(kitCetak);
                StyleSheet styleSheetCetak = kitCetak.getStyleSheet();
                styleSheetCetak.addRule(
                    ".isi td{border-right: 1px solid #e2e7dd;font: 8.5px tahoma;height:12px;border-bottom: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"+
                    ".isi2 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#323232;}"+
                    ".isi3 td{border-right: 1px solid #e2e7dd;font: 8.5px tahoma;height:12px;border-top: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"+
                    ".isi4 td{font: 11px tahoma;height:12px;border-top: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"+
                    ".isi5 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#AA0000;}"+
                    ".isi6 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#FF0000;}"+
                    ".isi7 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#C8C800;}"+
                    ".isi8 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#00AA00;}"+
                    ".isi9 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#969696;}"
                );
                Document docCetak = kitCetak.createDefaultDocument();
                LoadHTMLCetak.setDocument(docCetak);

                File g = new File("file2.css");
                BufferedWriter bg = new BufferedWriter(new FileWriter(g));
                bg.write(
                    ".isi td{border-right: 1px solid #e2e7dd;font: 8.5px tahoma;height:12px;border-bottom: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"+
                    ".isi2 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#323232;}"+
                    ".isi3 td{border-right: 1px solid #e2e7dd;font: 8.5px tahoma;height:12px;border-top: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"+
                    ".isi4 td{font: 11px tahoma;height:12px;border-top: 1px solid #e2e7dd;background: #ffffff;color:#323232;}"+
                    ".isi5 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#AA0000;}"+
                    ".isi6 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#FF0000;}"+
                    ".isi7 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#C8C800;}"+
                    ".isi8 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#00AA00;}"+
                    ".isi9 td{font: 8.5px tahoma;border:none;height:12px;background: #ffffff;color:#969696;}"
                );
                bg.close();

                File f;
                BufferedWriter bw;
                StringBuilder htmlContent;

                String pilihan =(String) JOptionPane.showInputDialog(null,"Silahkan pilih laporan..!","Pilihan Cetak",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Laporan 1 (HTML)","Laporan 2 (WPS)","Laporan 3 (Excel)","Laporan 4 (CSV)","Laporan 5 (Jasper)"},"Laporan 1 (HTML)");
                if(pilihan==null){
                    pilihan="";
                }
                switch (pilihan) {
                    case "Laporan 1 (HTML)":
                        htmlContent = new StringBuilder();
                        htmlContent.append("<tr class='isi2'>").
                                        append("<td valign='top' colspan='7' align='center'>").
                                            append("<font size='4' face='Tahoma'>").append(akses.getnamars()).append("</font><br>").
                                            append(akses.getalamatrs()).append(", ").append(akses.getkabupatenrs()).append(", ").append(akses.getpropinsirs()).append("<br>").
                                            append(akses.getkontakrs()).append(", E-mail : ").append(akses.getemailrs()).append("<br><br>").
                                            append("<font size='2' face='Tahoma'>DATA PEMERIKSAAN RADIOLOGI<br><br></font>").
                                        append("</td>").
                                    append("</tr>").
                                    append("<tr class='isi'>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>No.Rawat</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Pasien</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Petugas</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Tgl.Periksa</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Jam Periksa</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Dokter Perujuk</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Penanggung Jawab</b></td>").
                                    append("</tr>");
                        for(i=0;i<tabMode.getRowCount();i++){
                            htmlContent.append("<tr class='isi'>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,0).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,1).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,2).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,3).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,4).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,5).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,6).toString()).append("</td>").
                                        append("</tr>");
                        }
                        LoadHTMLCetak.setText(
                            "<html>"+
                              "<table width='100%' border='0' align='center' cellpadding='1px' cellspacing='0' class='tbl_form'>"+
                               htmlContent.toString()+
                              "</table>"+
                            "</html>"
                        );
                        htmlContent=null;

                        f = new File("DataPemeriksaanRadiologi.html");
                        bw = new BufferedWriter(new FileWriter(f));
                        bw.write(LoadHTMLCetak.getText().replaceAll("<head>","<head>"+
                                    "<link href=\"file2.css\" rel=\"stylesheet\" type=\"text/css\" />")
                        );
                        bw.close();
                        LoadHTMLCetak.setText("");
                        Desktop.getDesktop().browse(f.toURI());
                        break;
                    case "Laporan 2 (WPS)":
                        htmlContent = new StringBuilder();
                        htmlContent.append("<tr class='isi2'>").
                                        append("<td valign='top' colspan='7' align='center'>").
                                            append("<font size='4' face='Tahoma'>").append(akses.getnamars()).append("</font><br>").
                                            append(akses.getalamatrs()).append(", ").append(akses.getkabupatenrs()).append(", ").append(akses.getpropinsirs()).append("<br>").
                                            append(akses.getkontakrs()).append(", E-mail : ").append(akses.getemailrs()).append("<br><br>").
                                            append("<font size='2' face='Tahoma'>DATA PEMERIKSAAN RADIOLOGI<br><br></font>").
                                        append("</td>").
                                    append("</tr>").
                                    append("<tr class='isi'>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>No.Rawat</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Pasien</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Petugas</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Tgl.Periksa</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Jam Periksa</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Dokter Perujuk</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Penanggung Jawab</b></td>").
                                    append("</tr>");
                        for(i=0;i<tabMode.getRowCount();i++){
                            htmlContent.append("<tr class='isi'>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,0).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,1).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,2).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,3).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,4).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,5).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,6).toString()).append("</td>").
                                        append("</tr>");
                        }
                        LoadHTMLCetak.setText(
                            "<html>"+
                              "<table width='100%' border='0' align='center' cellpadding='1px' cellspacing='0' class='tbl_form'>"+
                               htmlContent.toString()+
                              "</table>"+
                            "</html>"
                        );
                        htmlContent=null;

                        f = new File("DataPemeriksaanRadiologi.wps");
                        bw = new BufferedWriter(new FileWriter(f));
                        bw.write(LoadHTMLCetak.getText().replaceAll("<head>","<head>"+
                                    "<link href=\"file2.css\" rel=\"stylesheet\" type=\"text/css\" />")
                        );
                        bw.close();
                        LoadHTMLCetak.setText("");
                        Valid.panggilUrl2(f.toString());
                        break;
                    case "Laporan 3 (Excel)":
                        htmlContent = new StringBuilder();
                        htmlContent.append("<tr class='isi2'>").
                                        append("<td valign='top' colspan='7' align='center'>").
                                            append("<font size='4' face='Tahoma'>").append(akses.getnamars()).append("</font><br>").
                                            append(akses.getalamatrs()).append(", ").append(akses.getkabupatenrs()).append(", ").append(akses.getpropinsirs()).append("<br>").
                                            append(akses.getkontakrs()).append(", E-mail : ").append(akses.getemailrs()).append("<br><br>").
                                            append("<font size='2' face='Tahoma'>DATA PEMERIKSAAN RADIOLOGI<br><br></font>").
                                        append("</td>").
                                    append("</tr>").
                                    append("<tr class='isi'>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>No.Rawat</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Pasien</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Petugas</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Tgl.Periksa</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Jam Periksa</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Dokter Perujuk</b></td>").
                                        append("<td valign='middle' bgcolor='#FFFAFA' align='center'><b>Penanggung Jawab</b></td>").
                                    append("</tr>");
                        for(i=0;i<tabMode.getRowCount();i++){
                            htmlContent.append("<tr class='isi'>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,0).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,1).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,2).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,3).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,4).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,5).toString()).append("</td>").
                                            append("<td valign='top'>").append(tbDokter.getValueAt(i,6).toString()).append("</td>").
                                        append("</tr>");
                        }
                        LoadHTMLCetak.setText(
                            "<html>"+
                              "<table width='100%' border='0' align='center' cellpadding='1px' cellspacing='0' class='tbl_form'>"+
                               htmlContent.toString()+
                              "</table>"+
                            "</html>"
                        );
                        htmlContent=null;

                        f = new File("DataPemeriksaanRadiologi.xls");
                        bw = new BufferedWriter(new FileWriter(f));
                        bw.write(LoadHTMLCetak.getText().replaceAll("<head>","<head>"+
                                    "<link href=\"file2.css\" rel=\"stylesheet\" type=\"text/css\" />")
                        );
                        bw.close();
                        LoadHTMLCetak.setText("");
                        Valid.panggilUrl2(f.toString());
                        break;
                    case "Laporan 4 (CSV)":
                        htmlContent = new StringBuilder();
                        htmlContent.append(
                            "\"No.Rawat\";\"Pasien\";\"Petugas\";\"Tgl.Periksa\";\"Jam Periksa\";\"Dokter Perujuk\";\"Penanggung Jawab\"\n"
                        );
                        for(i=0;i<tabMode.getRowCount();i++){
                            htmlContent.append("\"").append(tbDokter.getValueAt(i,0).toString()).append("\";\"").append(tbDokter.getValueAt(i,1).toString()).append("\";\"").append(tbDokter.getValueAt(i,2).toString()).append("\";\"").append(tbDokter.getValueAt(i,3).toString()).append("\";\"").append(tbDokter.getValueAt(i,4).toString()).append("\";\"").append(tbDokter.getValueAt(i,5).toString()).append("\";\"").append(tbDokter.getValueAt(i,6).toString()).append("\"\n");
                        }
                        f = new File("DataPemeriksaanRadiologi.csv");
                        bw = new BufferedWriter(new FileWriter(f));
                        bw.write(htmlContent.toString());
                        bw.close();
                        htmlContent=null;
                        Valid.panggilUrl2(f.toString());
                        break;
                    case "Laporan 5 (Jasper)":

                        Sequel.queryu("delete from temporary_radiologi");
                        int row=tabMode.getRowCount();
                        for(i=0;i<row;i++){
                            Sequel.menyimpan("temporary_radiologi","'"+i+"','"+
                                            tabMode.getValueAt(i,0).toString()+"','"+
                                            tabMode.getValueAt(i,1).toString()+"','"+
                                            tabMode.getValueAt(i,2).toString()+"','"+
                                            tabMode.getValueAt(i,3).toString()+"','"+
                                            tabMode.getValueAt(i,4).toString()+"','"+
                                            tabMode.getValueAt(i,5).toString()+"','"+
                                            tabMode.getValueAt(i,6).toString()+"','','','','','','','','','','','','','','','','','','','','','','','','','','','','','',''","Periksa Radiologi");
                        }

                        Map<String, Object> param = new HashMap<>();
                        param.put("namars",akses.getnamars());
                        param.put("alamatrs",akses.getalamatrs());
                        param.put("kotars",akses.getkabupatenrs());
                        param.put("propinsirs",akses.getpropinsirs());
                        param.put("kontakrs",akses.getkontakrs());
                        param.put("emailrs",akses.getemailrs());
                        param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
                        Valid.MyReport("rptDataRadiologi.jasper","report","::[ Data Pemeriksaan Radiologi ]::",param);
                        break;
                }
            }catch(Exception e){
                System.out.println("Notifikasi : "+e);
            }
        }
        this.setCursor(Cursor.getDefaultCursor());
    }//GEN-LAST:event_BtnPrintActionPerformed

    private void BtnPrintKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnPrintKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnPrintActionPerformed(null);
        }else{
            Valid.pindah(evt,BtnAll,BtnAll);
        }
    }//GEN-LAST:event_BtnPrintKeyPressed

    private void BtnKeluarActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnKeluarActionPerformed
        petugas.dispose();
        member.dispose();
        dispose();
    }//GEN-LAST:event_BtnKeluarActionPerformed

    private void BtnKeluarKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnKeluarKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            dispose();
        } else {
            Valid.pindah(evt, BtnPrint, NoRawat);
        }
    }//GEN-LAST:event_BtnKeluarKeyPressed

private void BtnHapusActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnHapusActionPerformed
    if(tabMode.getRowCount()==0){
        JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
        TCari.requestFocus();
    }else if(tbDokter.getSelectedRow()<= -1){
        JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
    }else {
        if(Kd2.getText().equals("")||Petugas.getText().equals("")){
           JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
        }else{
            if(Sequel.cariRegistrasi(tbDokter.getValueAt(tbDokter.getSelectedRow(),0).toString())>0){
                    JOptionPane.showMessageDialog(rootPane,
                            "Data billing sudah terverifikasi, data tidak boleh dihapus.\nSilahkan hubungi bagian kasir/keuangan ..!!");
                TCari.requestFocus();
            }else{
                    int reply = JOptionPane.showConfirmDialog(rootPane,
                            "Eeiiiiiits, udah bener belum data yang mau dihapus..??", "Konfirmasi",
                            JOptionPane.YES_NO_OPTION);
                if (reply == JOptionPane.YES_OPTION) {
                    try{
                        Sequel.AutoComitFalse();
                        sukses=true;
                        status="";
                            ttljmdokter = 0;
                            ttljmpetugas = 0;
                            ttlkso = 0;
                            ttlpendapatan = 0;
                            ttlbhp = 0;
                            ttljasasarana = 0;
                            ttljmperujuk = 0;
                            ttlmenejemen = 0;
                            ttljmdokter = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.tarif_tindakan_dokter) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttljmpetugas = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.tarif_tindakan_petugas) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttlkso = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.kso) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttlbhp = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.bhp) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttlpendapatan = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.biaya) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttljasasarana = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.bagian_rs) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttljmperujuk = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.tarif_perujuk) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");
                            ttlmenejemen = Sequel.cariIsiAngka(
                                    "select sum(periksa_radiologi.menejemen) from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");

                            status = Sequel.cariIsi(
                                    "select periksa_radiologi.status from periksa_radiologi where periksa_radiologi.no_rawat='"
                                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                    + "' and tgl_periksa='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                    + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4) + "'");

                            if (Sequel.queryu2tf(
                                    "delete from periksa_radiologi where periksa_radiologi.no_rawat=? and tgl_periksa=? and jam=?",
                                    3, new String[]{
                                        tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(),
                                        tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString(),
                                        tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString()
                        })==true){
                                Sequel.queryu2(
                                        "delete from hasil_radiologi where no_rawat=? and tgl_periksa=? and jam=?", 3,
                                        new String[]{
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(),
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString(),
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString()
                            });
                                Sequel.queryu2(
                                        "delete from gambar_radiologi where no_rawat=? and tgl_periksa=? and jam=?", 3,
                                        new String[]{
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(),
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString(),
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString()
                                        });

                                ttlbhp = ttlbhp + Sequel.cariIsiAngka(
                                        "select sum(beri_bhp_radiologi.total) from beri_bhp_radiologi where no_rawat='"
                                        + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0)
                                        + "' and tgl_periksa='"
                                        + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3)
                                        + "' and jam='" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4)
                                        + "'");
                                if (Sequel.queryu2tf(
                                        "delete from beri_bhp_radiologi where no_rawat=? and tgl_periksa=? and jam=?",
                                        3, new String[]{
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(),
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString(),
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString()
                            })==false){
                                sukses=false;
                            }
                        }else{
                            sukses=false;
                        }

                        if(sukses==true){
                            if(status.equals("Ranap")){
                                Sequel.queryu("delete from tampjurnal");
                                if(ttlpendapatan>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Suspen_Piutang_Radiologi_Ranap
                                                + "','Suspen Piutang Radiologi Ranap','0','" + ttlpendapatan + "'",
                                                "kredit=kredit+'" + (ttlpendapatan) + "'",
                                                "kd_rek='" + Suspen_Piutang_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Radiologi_Ranap + "','Pendapatan Radiologi Rawat Inap','"
                                                + ttlpendapatan + "','0'",
                                                "debet=debet+'" + (ttlpendapatan) + "'",
                                                "kd_rek='" + Radiologi_Ranap + "'");
                                }
                                if(ttljmdokter>0){
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Beban_Jasa_Medik_Dokter_Radiologi_Ranap
                                                + "','Beban Jasa Medik Dokter Radiologi Ranap','0','"
                                                + ttljmdokter + "'",
                                                "kredit=kredit+'" + (ttljmdokter) + "'",
                                                "kd_rek='" + Beban_Jasa_Medik_Dokter_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Utang_Jasa_Medik_Dokter_Radiologi_Ranap
                                                + "','Utang Jasa Medik Dokter Radiologi Ranap','" + ttljmdokter
                                                + "','0'",
                                                "debet=debet+'" + (ttljmdokter) + "'",
                                                "kd_rek='" + Utang_Jasa_Medik_Dokter_Radiologi_Ranap + "'");
                                }
                                if(ttljmpetugas>0){
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Beban_Jasa_Medik_Petugas_Radiologi_Ranap
                                                + "','Beban Jasa Medik Petugas Radiologi Ranap','0','"
                                                + ttljmpetugas + "'",
                                                "kredit=kredit+'" + (ttljmpetugas) + "'",
                                                "kd_rek='" + Beban_Jasa_Medik_Petugas_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Utang_Jasa_Medik_Petugas_Radiologi_Ranap
                                                + "','Utang Jasa Medik Petugas Radiologi Ranap','"
                                                + ttljmpetugas + "','0'",
                                                "debet=debet+'" + (ttljmpetugas) + "'",
                                                "kd_rek='" + Utang_Jasa_Medik_Petugas_Radiologi_Ranap + "'");
                                }
                                if(ttlbhp>0){
                                        Sequel.menyimpan("tampjurnal", "'" + HPP_Persediaan_Radiologi_Rawat_Inap
                                                + "','HPP Persediaan Radiologi Rawat Inap','0','" + ttlbhp + "'",
                                                "kredit=kredit+'" + (ttlbhp) + "'",
                                                "kd_rek='" + HPP_Persediaan_Radiologi_Rawat_Inap + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Persediaan_BHP_Radiologi_Rawat_Inap
                                                + "','Persediaan BHP Radiologi Rawat Inap','" + ttlbhp + "','0'",
                                                "debet=debet+'" + (ttlbhp) + "'",
                                                "kd_rek='" + Persediaan_BHP_Radiologi_Rawat_Inap + "'");
                                }
                                if(ttlkso>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Kso_Radiologi_Ranap
                                                + "','HPP Persediaan Radiologi Rawat Inap','0','" + ttlkso + "'",
                                                "kredit=kredit+'" + (ttlkso) + "'",
                                                "kd_rek='" + Beban_Kso_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Kso_Radiologi_Ranap
                                                + "','Persediaan BHP Radiologi Rawat Inap','" + ttlkso + "','0'",
                                                "debet=debet+'" + (ttlkso) + "'",
                                                "kd_rek='" + Utang_Kso_Radiologi_Ranap + "'");
                                }
                                if(ttljasasarana>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Jasa_Sarana_Radiologi_Ranap
                                                + "','Beban Jasa Sarana Radiologi Ranap','0','" + ttljasasarana + "'",
                                                "kredit=kredit+'" + (ttljasasarana) + "'",
                                                "kd_rek='" + Beban_Jasa_Sarana_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Jasa_Sarana_Radiologi_Ranap
                                                + "','Utang Jasa Sarana Radiologi Ranap','" + ttljasasarana + "','0'",
                                                "debet=debet+'" + (ttljasasarana) + "'",
                                                "kd_rek='" + Utang_Jasa_Sarana_Radiologi_Ranap + "'");
                                }
                                if(ttljmperujuk>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Jasa_Perujuk_Radiologi_Ranap
                                                + "','Beban Jasa Perujuk Radiologi Ranap','0','" + ttljmperujuk + "'",
                                                "kredit=kredit+'" + (ttljmperujuk) + "'",
                                                "kd_rek='" + Beban_Jasa_Perujuk_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Jasa_Perujuk_Radiologi_Ranap
                                                + "','Utang Jasa Perujuk Radiologi Ranap','" + ttljmperujuk + "','0'",
                                                "debet=debet+'" + (ttljmperujuk) + "'",
                                                "kd_rek='" + Utang_Jasa_Perujuk_Radiologi_Ranap + "'");
                                }
                                if(ttlmenejemen>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Jasa_Menejemen_Radiologi_Ranap
                                                + "','Beban Jasa Menejemen Radiologi Ranap','0','" + ttlmenejemen + "'",
                                                "kredit=kredit+'" + (ttlmenejemen) + "'",
                                                "kd_rek='" + Beban_Jasa_Menejemen_Radiologi_Ranap + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Jasa_Menejemen_Radiologi_Ranap
                                                + "','Utang Jasa Menejemen Radiologi Ranap','" + ttlmenejemen + "','0'",
                                                "debet=debet+'" + (ttlmenejemen) + "'",
                                                "kd_rek='" + Utang_Jasa_Menejemen_Radiologi_Ranap + "'");
                                    }
                                    sukses = jur.simpanJurnal(
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(), "U",
                                            "PEMBATALAN PEMERIKSAAN RADIOLOGI RAWAT INAP PASIEN "
                                            + tbDokter.getValueAt(tbDokter.getSelectedRow(), 1).toString()
                                            + " OLEH " + akses.getkode());
                            }else if(status.equals("Ralan")){
                                Sequel.queryu("delete from tampjurnal");
                                if(ttlpendapatan>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Suspen_Piutang_Radiologi_Ralan
                                                + "','Suspen Piutang Radiologi Ralan','0','" + ttlpendapatan + "'",
                                                "kredit=kredit+'" + (ttlpendapatan) + "'",
                                                "kd_rek='" + Suspen_Piutang_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Radiologi_Ralan + "','Pendapatan Radiologi Rawat Inap','"
                                                + ttlpendapatan + "','0'",
                                                "debet=debet+'" + (ttlpendapatan) + "'",
                                                "kd_rek='" + Radiologi_Ralan + "'");
                                }
                                if(ttljmdokter>0){
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Beban_Jasa_Medik_Dokter_Radiologi_Ralan
                                                + "','Beban Jasa Medik Dokter Radiologi Ralan','0','"
                                                + ttljmdokter + "'",
                                                "kredit=kredit+'" + (ttljmdokter) + "'",
                                                "kd_rek='" + Beban_Jasa_Medik_Dokter_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Utang_Jasa_Medik_Dokter_Radiologi_Ralan
                                                + "','Utang Jasa Medik Dokter Radiologi Ralan','" + ttljmdokter
                                                + "','0'",
                                                "debet=debet+'" + (ttljmdokter) + "'",
                                                "kd_rek='" + Utang_Jasa_Medik_Dokter_Radiologi_Ralan + "'");
                                }
                                if(ttljmpetugas>0){
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Beban_Jasa_Medik_Petugas_Radiologi_Ralan
                                                + "','Beban Jasa Medik Petugas Radiologi Ralan','0','"
                                                + ttljmpetugas + "'",
                                                "kredit=kredit+'" + (ttljmpetugas) + "'",
                                                "kd_rek='" + Beban_Jasa_Medik_Petugas_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal",
                                                "'" + Utang_Jasa_Medik_Petugas_Radiologi_Ralan
                                                + "','Utang Jasa Medik Petugas Radiologi Ralan','"
                                                + ttljmpetugas + "','0'",
                                                "debet=debet+'" + (ttljmpetugas) + "'",
                                                "kd_rek='" + Utang_Jasa_Medik_Petugas_Radiologi_Ralan + "'");
                                }
                                if(ttlbhp>0){
                                        Sequel.menyimpan("tampjurnal", "'" + HPP_Persediaan_Radiologi_Rawat_Jalan
                                                + "','HPP Persediaan Radiologi Rawat Jalan','0','" + ttlbhp + "'",
                                                "kredit=kredit+'" + (ttlbhp) + "'",
                                                "kd_rek='" + HPP_Persediaan_Radiologi_Rawat_Jalan + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Persediaan_BHP_Radiologi_Rawat_Jalan
                                                + "','Persediaan BHP Radiologi Rawat Jalan','" + ttlbhp + "','0'",
                                                "debet=debet+'" + (ttlbhp) + "'",
                                                "kd_rek='" + Persediaan_BHP_Radiologi_Rawat_Jalan + "'");
                                }
                                if(ttlkso>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Kso_Radiologi_Ralan
                                                + "','HPP Persediaan Radiologi Rawat Inap','0','" + ttlkso + "'",
                                                "kredit=kredit+'" + (ttlkso) + "'",
                                                "kd_rek='" + Beban_Kso_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Kso_Radiologi_Ralan
                                                + "','Persediaan BHP Radiologi Rawat Inap','" + ttlkso + "','0'",
                                                "debet=debet+'" + (ttlkso) + "'",
                                                "kd_rek='" + Utang_Kso_Radiologi_Ralan + "'");
                                }
                                if(ttljasasarana>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Jasa_Sarana_Radiologi_Ralan
                                                + "','Beban Jasa Sarana Radiologi Ralan','0','" + ttljasasarana + "'",
                                                "kredit=kredit+'" + (ttljasasarana) + "'",
                                                "kd_rek='" + Beban_Jasa_Sarana_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Jasa_Sarana_Radiologi_Ralan
                                                + "','Utang Jasa Sarana Radiologi Ralan','" + ttljasasarana + "','0'",
                                                "debet=debet+'" + (ttljasasarana) + "'",
                                                "kd_rek='" + Utang_Jasa_Sarana_Radiologi_Ralan + "'");
                                }
                                if(ttljmperujuk>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Jasa_Perujuk_Radiologi_Ralan
                                                + "','Beban Jasa Perujuk Radiologi Ralan','0','" + ttljmperujuk + "'",
                                                "kredit=kredit+'" + (ttljmperujuk) + "'",
                                                "kd_rek='" + Beban_Jasa_Perujuk_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Jasa_Perujuk_Radiologi_Ralan
                                                + "','Utang Jasa Perujuk Radiologi Ralan','" + ttljmperujuk + "','0'",
                                                "debet=debet+'" + (ttljmperujuk) + "'",
                                                "kd_rek='" + Utang_Jasa_Perujuk_Radiologi_Ralan + "'");
                                }
                                if(ttlmenejemen>0){
                                        Sequel.menyimpan("tampjurnal", "'" + Beban_Jasa_Menejemen_Radiologi_Ralan
                                                + "','Beban Jasa Menejemen Radiologi Ralan','0','" + ttlmenejemen + "'",
                                                "kredit=kredit+'" + (ttlmenejemen) + "'",
                                                "kd_rek='" + Beban_Jasa_Menejemen_Radiologi_Ralan + "'");
                                        Sequel.menyimpan("tampjurnal", "'" + Utang_Jasa_Menejemen_Radiologi_Ralan
                                                + "','Utang Jasa Menejemen Radiologi Ralan','" + ttlmenejemen + "','0'",
                                                "debet=debet+'" + (ttlmenejemen) + "'",
                                                "kd_rek='" + Utang_Jasa_Menejemen_Radiologi_Ralan + "'");
                                    }
                                    sukses = jur.simpanJurnal(
                                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(), "U",
                                            "PEMBATALAN PEMERIKSAAN RADIOLOGI RAWAT JALAN PASIEN "
                                            + tbDokter.getValueAt(tbDokter.getSelectedRow(), 1).toString()
                                            + " OLEH " + akses.getkode());
                            }
                        }

                        if(sukses==true){
                            Sequel.Commit();
                                tampil();
                        }else{
                                JOptionPane.showMessageDialog(null,
                                        "Terjadi kesalahan saat pemrosesan data, transaksi dibatalkan.\nPeriksa kembali data sebelum melanjutkan menyimpan..!!");
                            Sequel.RollBack();
                        }
                        Sequel.AutoComitTrue();
                    }catch(Exception e){
                        System.out.println("Notifikasi : "+e);
                            JOptionPane.showMessageDialog(null,
                                    "Maaf, Silahkan anda pilih terlebih dulu data yang mau anda hapus...\n Klik data pada table untuk memilih data...!!!!");
                    }
                }
            }
        }
    }
}//GEN-LAST:event_BtnHapusActionPerformed

private void BtnHapusKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnHapusKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnHapusActionPerformed(null);
        }else{
            Valid.pindah(evt, TCari,BtnAll);
        }
}//GEN-LAST:event_BtnHapusKeyPressed

private void tbDokterMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tbDokterMouseClicked
    if(tabMode.getRowCount()!=0){
        try {
            getData();
            isPhoto();
            panggilPhoto();
            tampilOrthanc();
        } catch (java.lang.NullPointerException e) {
        }
            peringatanHasilRadiologi();
    }
}//GEN-LAST:event_tbDokterMouseClicked

private void tbDokterKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_tbDokterKeyPressed
   if(tabMode.getRowCount()!=0){
            if ((evt.getKeyCode() == KeyEvent.VK_ENTER) || (evt.getKeyCode() == KeyEvent.VK_UP)
                    || (evt.getKeyCode() == KeyEvent.VK_DOWN)) {
                try {
                    getData();
                } catch (java.lang.NullPointerException e) {
                }
            }
        }
}//GEN-LAST:event_tbDokterKeyPressed

    private void formWindowOpened(java.awt.event.WindowEvent evt) {// GEN-FIRST:event_formWindowOpened
        tampil();
    }// GEN-LAST:event_formWindowOpened

    private void MnCetakNotaActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_MnCetakNotaActionPerformed
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
            TCari.requestFocus();
        }else if(tbDokter.getSelectedRow()<= -1){
            JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
        }else {
            if(Kd2.getText().equals("")||Petugas.getText().equals("")){
               JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                try {
                    ps4=koneksi.prepareStatement(
                            "select periksa_radiologi.no_rawat,reg_periksa.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.umur,petugas.nama,periksa_radiologi.tgl_periksa,periksa_radiologi.jam,"
                            + "periksa_radiologi.dokter_perujuk,periksa_radiologi.kd_dokter,periksa_radiologi.tgl_periksa,periksa_radiologi.jam,pasien.alamat,dokter.nm_dokter from periksa_radiologi inner join reg_periksa inner join pasien inner join petugas  inner join dokter "
                            + "on periksa_radiologi.no_rawat=reg_periksa.no_rawat and reg_periksa.no_rkm_medis=pasien.no_rkm_medis and periksa_radiologi.nip=petugas.nip and periksa_radiologi.kd_dokter=dokter.kd_dokter where "
                            + "periksa_radiologi.tgl_periksa=? and periksa_radiologi.jam=? and periksa_radiologi.no_rawat=? group by concat(periksa_radiologi.no_rawat,periksa_radiologi.tgl_periksa,periksa_radiologi.jam)");
                    try {
                        ps4.setString(1,tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString());
                        ps4.setString(2,tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());
                        ps4.setString(3,tbDokter.getValueAt(tbDokter.getSelectedRow(),0).toString());
                        rs=ps4.executeQuery();
                        while(rs.next()){
                            Sequel.queryu("delete from temporary_radiologi");
                            koneksi.setAutoCommit(false);
                            ps2=koneksi.prepareStatement(
                                    "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya from periksa_radiologi inner join jns_perawatan_radiologi "
                                    + "on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "
                                    + "and periksa_radiologi.jam=?");
                            try {
                                ps2.setString(1,rs.getString("no_rawat"));
                                ps2.setString(2,rs.getString("tgl_periksa"));
                                ps2.setString(3,rs.getString("jam"));
                                rs2=ps2.executeQuery();
                                ttl=0;
                                i=0;
                                while(rs2.next()){
                                    item=rs2.getDouble("biaya");
                                    ttl=ttl+item;
                                    Sequel.menyimpan("temporary_radiologi", "'" + i + "','"
                                            + rs2.getString("nm_perawatan") + "','" + item
                                            + "','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','',''",
                                            "Transaksi Biaya Lab");
                                    i++;
                                }
                            } catch (Exception e) {
                                System.out.println(
                                        "simrskhanza.DlgCariPeriksaRadiologi.MnCetakNotaActionPerformed() ps2 : " + e);
                            } finally{
                                if(rs2!=null){
                                    rs2.close();
                                }
                                if(ps2!=null){
                                    ps2.close();
                                }
                            }
                            i++;
                            Sequel.menyimpan("temporary_radiologi", "'" + i + "','Total Biaya Pemeriksaan Radiologi','"
                                    + ttl
                                    + "','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','','',''",
                                    "Transaksi Biaya Lab");
                            Valid.panggilUrl("billing/LaporanBiayaRadiologi.php?norm=" + rs.getString("no_rkm_medis")
                                    + "&pasien=" + rs.getString("nm_pasien").replaceAll(" ", "_")
                                    + "&tanggal=" + rs.getString("tgl_periksa") + "&jam=" + rs.getString("jam")
                                    + "&pjlab=" + rs.getString("nm_dokter").replaceAll(" ", "_")
                                    + "&petugas=" + rs.getString("nama").replaceAll(" ", "_") + "&kasir="
                                    + Sequel.cariIsi("select pegawai.nama from pegawai where pegawai.nik=?",
                                            akses.getkode())
                                    + "&usere=" + koneksiDB.USERHYBRIDWEB() + "&passwordte="
                                    + koneksiDB.PASHYBRIDWEB());
                            koneksi.setAutoCommit(true);
                        }
                    } catch (Exception e) {
                        System.out
                                .println("simrskhanza.DlgCariPeriksaRadiologi.MnCetakNotaActionPerformed() ps4 : " + e);
                    } finally{
                        if(rs!=null){
                            rs.close();
                        }
                        if(ps4!=null){
                            ps4.close();
                        }
                    }
                } catch (Exception ex) {
                    System.out.println(ex);
                }
            }
        }
        this.setCursor(Cursor.getDefaultCursor());
    }//GEN-LAST:event_MnCetakNotaActionPerformed

    private void BtnPrint1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnPrint1ActionPerformed
        pilihan = (String)JOptionPane.showInputDialog(null,"Silahkan pilih cetakan..!","Pilihan Cetak",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Laporan","Laporan PDF E-Sign","Laporan PDF Sertisign"},"Laporan");
        if(pilihan==null){
            pilihan="";
        }
        if(pilihan.equals("Laporan")){
            if(Kd2.getText().equals("")){
                JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                pemeriksaan="";
                    try {
                        ps2=koneksi.prepareStatement(
                                    "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya,"+
                                    "periksa_radiologi.kd_dokter,periksa_radiologi.nip,periksa_radiologi.proyeksi,periksa_radiologi.kV,periksa_radiologi.mAS,periksa_radiologi.FFD,"+
                                    "periksa_radiologi.BSF,periksa_radiologi.inak,periksa_radiologi.jml_penyinaran,periksa_radiologi.dosis from periksa_radiologi inner join jns_perawatan_radiologi "+
                                    "on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "+
                                    "and periksa_radiologi.jam=?");
                        try {
                            ps2.setString(1,NoRawatDicari.getText());
                            ps2.setString(2,TglDicari.getText());
                            ps2.setString(3,JamDicari.getText());
                            rs2=ps2.executeQuery();
                            while(rs2.next()){
                                pemeriksaan=rs2.getString("nm_perawatan")+", "+pemeriksaan;
                                kdpenjab=rs2.getString("kd_dokter");
                                kdpetugas=rs2.getString("nip");
                            }
                        } catch (Exception e) {
                            System.out.println("simrskhanza.DlgCariPeriksaRadiologi.BtnPrint1ActionPerformed() ps2 : "+e);
                        } finally{
                            if(rs2!=null){
                                rs2.close();
                            }
                            if(ps2!=null){
                                ps2.close();
                            }
                        }

                    } catch (Exception e) {
                        System.out.println("Notifikasi Pemeriksaan : "+e);
                    }
                    Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? ",NoRM,Kd2.getText());
                    Sequel.cariIsi("select pasien.jk from pasien where pasien.no_rkm_medis=? ",Jk,NoRM.getText());
                    Sequel.cariIsi("select pasien.umur from pasien where pasien.no_rkm_medis=?",Umur,NoRM.getText());
                    Sequel.cariIsi("select concat(pasien.alamat,', ',kelurahan.nm_kel,', ',kecamatan.nm_kec,', ',kabupaten.nm_kab) as alamat from pasien inner join kelurahan inner join kecamatan inner join kabupaten on pasien.kd_kel=kelurahan.kd_kel and pasien.kd_kec=kecamatan.kd_kec and pasien.kd_kab=kabupaten.kd_kab where no_rkm_medis=? ",Alamat,NoRM.getText());

                    kamar=Sequel.cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"+Kd2.getText()+"' order by kamar_inap.tgl_masuk desc limit 1");
                    if(!kamar.equals("")){
                        namakamar=kamar+", "+Sequel.cariIsi("select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "+
                                    " where kamar.kd_kamar='"+kamar+"' ");
                        kamar="Kamar";
                    }else if(kamar.equals("")){
                        kamar="Poli";
                        namakamar=Sequel.cariIsi("select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "+
                                    "where reg_periksa.no_rawat='"+Kd2.getText()+"'");
                    }
                    Map<String, Object> param = new HashMap<>();
                    param.put("noperiksa",Kd2.getText());
                    param.put("norm",NoRM.getText());
                    param.put("namapasien",Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=? ",NoRM.getText()));
                    param.put("jkel",Jk.getText());
                    param.put("umur",Umur.getText());
                    param.put("lahir",Sequel.cariIsi("select DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y') from pasien where pasien.no_rkm_medis=? ",NoRM.getText()));
                    param.put("pengirim",tbDokter.getValueAt(tbDokter.getSelectedRow(),5).toString());
                    param.put("tanggal",Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                    param.put("penjab",tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString());
                    param.put("petugas",tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString());
                    param.put("alamat",Alamat.getText());
                    param.put("kamar",kamar);
                    param.put("namakamar",namakamar);
                    param.put("pemeriksaan",pemeriksaan);
                    param.put("jam",tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());
                    param.put("namars",akses.getnamars());
                    param.put("alamatrs",akses.getalamatrs());
                    param.put("kotars",akses.getkabupatenrs());
                    param.put("propinsirs",akses.getpropinsirs());
                    param.put("kontakrs",akses.getkontakrs());
                    param.put("emailrs",akses.getemailrs());
                    param.put("hasil",HasilPeriksa.getText());
                    param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
                    finger=Sequel.cariIsi("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",kdpenjab);
                    param.put("finger","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString()+"\nID "+(finger.equals("")?kdpenjab:finger)+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                    finger=Sequel.cariIsi("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",kdpetugas);
                    param.put("finger2","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString()+"\nID "+(finger.equals("")?kdpetugas:finger)+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));

                    pilihan = (String)JOptionPane.showInputDialog(null,"Silahkan pilih hasil pemeriksaan..!","Hasil Pemeriksaan",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Model 1","Model 2", "Model 3","PDF Model 1","PDF Model 2","PDF Model 3"},"Model 1");
                    switch (pilihan) {
                        case "Model 1":
                            Valid.MyReport("rptPeriksaRadiologi.jasper","report","::[ Pemeriksaan Radiologi ]::",param);
                            break;
                        case "Model 2":
                            Valid.MyReport("rptPeriksaRadiologi2.jasper","report","::[ Pemeriksaan Radiologi ]::",param);
                            break;
                        case "Model 3":
                            Valid.MyReport("rptPeriksaRadiologi3.jasper","report","::[ Pemeriksaan Radiologi ]::",param);
                            break;
                        case "PDF Model 1":
                            Valid.MyReportPDF("rptPeriksaRadiologi.jasper","report","::[ Pemeriksaan Radiologi ]::",param);
                            break;
                        case "PDF Model 2":
                            Valid.MyReportPDF("rptPeriksaRadiologi2.jasper","report","::[ Pemeriksaan Radiologi ]::",param);
                            break;
                        case "PDF Model 3":
                            Valid.MyReportPDF("rptPeriksaRadiologi3.jasper","report","::[ Pemeriksaan Radiologi ]::",param);
                            break;
                    }

                    this.setCursor(Cursor.getDefaultCursor());
            }
        }else if(pilihan.equals("Laporan PDF E-Sign")){
            if(tabMode.getRowCount()==0){
                JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
                TCari.requestFocus();
            }else if(tbDokter.getSelectedRow()<= -1){
                JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
            }else {
                if(Kd2.getText().equals("")){
                    JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
                }else{
                    this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                    pemeriksaan="";
                    try {
                        ps2=koneksi.prepareStatement(
                                    "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya,"+
                                    "periksa_radiologi.kd_dokter,periksa_radiologi.nip,periksa_radiologi.proyeksi,periksa_radiologi.kV,periksa_radiologi.mAS,periksa_radiologi.FFD,"+
                                    "periksa_radiologi.BSF,periksa_radiologi.inak,periksa_radiologi.jml_penyinaran,periksa_radiologi.dosis from periksa_radiologi inner join jns_perawatan_radiologi "+
                                    "on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "+
                                    "and periksa_radiologi.jam=?");
                        try {
                            ps2.setString(1,NoRawatDicari.getText());
                            ps2.setString(2,TglDicari.getText());
                            ps2.setString(3,JamDicari.getText());
                            rs2=ps2.executeQuery();
                            while(rs2.next()){
                                pemeriksaan=rs2.getString("nm_perawatan")+", "+pemeriksaan;
                                kdpenjab=rs2.getString("kd_dokter");
                                kdpetugas=rs2.getString("nip");
                            }
                        } catch (Exception e) {
                            System.out.println("simrskhanza.DlgCariPeriksaRadiologi.BtnPrint1ActionPerformed() ps2 : "+e);
                        } finally{
                            if(rs2!=null){
                                rs2.close();
                            }
                            if(ps2!=null){
                                ps2.close();
                            }
                        }

                    } catch (Exception e) {
                        System.out.println("Notifikasi Pemeriksaan : "+e);
                    }
                    this.setCursor(Cursor.getDefaultCursor());
                    if(akses.getkode().equals(kdpenjab)||akses.getkode().equals(kdpetugas)){
                        WindowPhrase.setAlwaysOnTop(true);
                        WindowPhrase.setLocationRelativeTo(internalFrame1);
                        WindowPhrase.setVisible(true);
                    }else{
                        JOptionPane.showMessageDialog(null,"Hanya bisa ditandatangani oleh dokter atau petugas yang bersangkutan..!!");
                    }
                }
            }
        }else if(pilihan.equals("Laporan PDF Sertisign")){
            if(tabMode.getRowCount()==0){
                JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
                TCari.requestFocus();
            }else if(tbDokter.getSelectedRow()<= -1){
                JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
            }else {
                if(Kd2.getText().equals("")){
                    JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
                }else{
                    this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                    pemeriksaan="";
                    try {
                        ps2=koneksi.prepareStatement(
                                    "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya,"+
                                    "periksa_radiologi.kd_dokter,periksa_radiologi.nip,periksa_radiologi.proyeksi,periksa_radiologi.kV,periksa_radiologi.mAS,periksa_radiologi.FFD,"+
                                    "periksa_radiologi.BSF,periksa_radiologi.inak,periksa_radiologi.jml_penyinaran,periksa_radiologi.dosis from periksa_radiologi inner join jns_perawatan_radiologi "+
                                    "on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "+
                                    "and periksa_radiologi.jam=?");
                        try {
                            ps2.setString(1,NoRawatDicari.getText());
                            ps2.setString(2,TglDicari.getText());
                            ps2.setString(3,JamDicari.getText());
                            rs2=ps2.executeQuery();
                            while(rs2.next()){
                                pemeriksaan=rs2.getString("nm_perawatan")+", "+pemeriksaan;
                                kdpenjab=rs2.getString("kd_dokter");
                                kdpetugas=rs2.getString("nip");
                            }
                        } catch (Exception e) {
                            System.out.println("simrskhanza.DlgCariPeriksaRadiologi.BtnPrint1ActionPerformed() ps2 : "+e);
                        } finally{
                            if(rs2!=null){
                                rs2.close();
                            }
                            if(ps2!=null){
                                ps2.close();
                            }
                        }

                    } catch (Exception e) {
                        System.out.println("Notifikasi Pemeriksaan : "+e);
                    }
                    if(akses.getkode().equals(kdpenjab)){
                        String laporan="";
                        Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? ",NoRM,Kd2.getText());
                        Sequel.cariIsi("select pasien.jk from pasien where pasien.no_rkm_medis=? ",Jk,NoRM.getText());
                        Sequel.cariIsi("select pasien.umur from pasien where pasien.no_rkm_medis=?",Umur,NoRM.getText());
                        Sequel.cariIsi("select concat(pasien.alamat,', ',kelurahan.nm_kel,', ',kecamatan.nm_kec,', ',kabupaten.nm_kab) as alamat from pasien inner join kelurahan inner join kecamatan inner join kabupaten on pasien.kd_kel=kelurahan.kd_kel and pasien.kd_kec=kecamatan.kd_kec and pasien.kd_kab=kabupaten.kd_kab where no_rkm_medis=? ",Alamat,NoRM.getText());

                        kamar=Sequel.cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"+Kd2.getText()+"' order by kamar_inap.tgl_masuk desc limit 1");
                        if(!kamar.equals("")){
                            namakamar=kamar+", "+Sequel.cariIsi("select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "+
                                        " where kamar.kd_kamar='"+kamar+"' ");
                            kamar="Kamar";
                        }else if(kamar.equals("")){
                            kamar="Poli";
                            namakamar=Sequel.cariIsi("select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "+
                                        "where reg_periksa.no_rawat='"+Kd2.getText()+"'");
                        }
                        Map<String, Object> param = new HashMap<>();
                        param.put("noperiksa",Kd2.getText());
                        param.put("norm",NoRM.getText());
                        param.put("namapasien",Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=? ",NoRM.getText()));
                        param.put("jkel",Jk.getText());
                        param.put("umur",Umur.getText());
                        param.put("pengirim",tbDokter.getValueAt(tbDokter.getSelectedRow(),5).toString());
                        param.put("tanggal",Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                        param.put("penjab",tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString());
                        param.put("petugas",tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString());
                        param.put("alamat",Alamat.getText());
                        param.put("kamar",kamar);
                        param.put("namakamar",namakamar);
                        param.put("pemeriksaan",pemeriksaan);
                        param.put("jam",tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());
                        param.put("namars",akses.getnamars());
                        param.put("alamatrs",akses.getalamatrs());
                        param.put("kotars",akses.getkabupatenrs());
                        param.put("propinsirs",akses.getpropinsirs());
                        param.put("kontakrs",akses.getkontakrs());
                        param.put("emailrs",akses.getemailrs());
                        param.put("hasil",HasilPeriksa.getText());
                        param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
                        param.put("finger","#1A");
                        finger=Sequel.cariIsi("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",kdpetugas);
                        param.put("finger2","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString()+"\nID "+(finger.equals("")?kdpetugas:finger)+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));

                        pilihan = (String)JOptionPane.showInputDialog(null,"Silahkan pilih hasil pemeriksaan..!","Hasil Pemeriksaan",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Model 1","Model 2","Model 3"},"Model 1");
                        switch (pilihan) {
                            case "Model 1":
                                laporan="rptPeriksaRadiologi";
                                break;
                            case "Model 2":
                                laporan="rptPeriksaRadiologi2";
                                break;
                            case "Model 3":
                                laporan="rptPeriksaRadiologi3";
                                break;
                        }
                        if(Valid.MyReportPDF2(laporan+"TTE.jasper","report","::[ Pemeriksaan Radiologi ]::",param)){
                            File f = new File("./report/"+laporan+"TTE.pdf");
                            try {
                                HttpPost post = new HttpPost(koneksiDB.URLAPISERTISIGN());
                                post.addHeader("apikey",koneksiDB.APIKEYSERTISIGN());
                                post.addHeader("Accept","application/json");
                                MultipartEntityBuilder entityBuilder = MultipartEntityBuilder.create()
                                    .addBinaryBody("document", f, ContentType.APPLICATION_PDF, f.getName())
                                    .addTextBody("signer",Sequel.cariIsi("select dokter.email from dokter where dokter.kd_dokter=?", akses.getkode()))
                                    .addTextBody("keyword","#1A")
                                    .addTextBody("qrValue","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString()+"\nID "+Sequel.cariIsi("select pegawai.no_ktp from pegawai where pegawai.nik=?", akses.getkode())+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()))
                                    .addTextBody("w", "40")
                                    .addTextBody("h", "40");
                                HttpEntity entity = entityBuilder.build();
                                post.setEntity(entity);
                                System.out.println("URL Kirim File : "+koneksiDB.URLAPISERTISIGN());
                                try (CloseableHttpClient httpClient = HttpClients.createDefault(); CloseableHttpResponse response = httpClient.execute(post)) {
                                    if (response.getCode() == 200) {
                                        json=EntityUtils.toString(response.getEntity());
                                        System.out.println("Respon Kirim File : " + json);
                                        root = mapper.readTree(json);
                                        System.out.println("Id File : " +root.path("data").path("transaction_id").asText());
                                        System.out.println("URL Callback File : "+koneksiDB.URLDOKUMENSERTISIGN()+"/"+root.path("data").path("transaction_id").asText()+".pdf");
                                        URLSertisign.setText(koneksiDB.URLDOKUMENSERTISIGN()+"/"+root.path("data").path("transaction_id").asText()+".pdf");
                                        WindowURLSertisign.setAlwaysOnTop(true);
                                        WindowURLSertisign.setLocationRelativeTo(internalFrame1);
                                        WindowURLSertisign.setVisible(true);
                                    } else {
                                        json=EntityUtils.toString(response.getEntity());
                                        System.out.println("Notifikasi : " + json);
                                        JOptionPane.showMessageDialog(null,"Pengiriman ke Sertisign gagal, kode : "+response.getCode()+"\n"+json);
                                    }
                                } catch (Exception a) {
                                    System.out.println("Notifikasi : " + a);
                                    JOptionPane.showMessageDialog(null,"Pengiriman ke Sertisign gagal : "+a);
                                }
                            } catch (Exception e) {
                                System.out.println("Notifikasi : " + e);
                                JOptionPane.showMessageDialog(null,"Pengiriman ke Sertisign gagal : "+e);
                            }
                        }

                        this.setCursor(Cursor.getDefaultCursor());
                    }else if(akses.getkode().equals(kdpetugas)){
                        String laporan="";
                        Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? ",NoRM,Kd2.getText());
                        Sequel.cariIsi("select pasien.jk from pasien where pasien.no_rkm_medis=? ",Jk,NoRM.getText());
                        Sequel.cariIsi("select pasien.umur from pasien where pasien.no_rkm_medis=?",Umur,NoRM.getText());
                        Sequel.cariIsi("select concat(pasien.alamat,', ',kelurahan.nm_kel,', ',kecamatan.nm_kec,', ',kabupaten.nm_kab) as alamat from pasien inner join kelurahan inner join kecamatan inner join kabupaten on pasien.kd_kel=kelurahan.kd_kel and pasien.kd_kec=kecamatan.kd_kec and pasien.kd_kab=kabupaten.kd_kab where no_rkm_medis=? ",Alamat,NoRM.getText());

                        kamar=Sequel.cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"+Kd2.getText()+"' order by kamar_inap.tgl_masuk desc limit 1");
                        if(!kamar.equals("")){
                            namakamar=kamar+", "+Sequel.cariIsi("select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "+
                                        " where kamar.kd_kamar='"+kamar+"' ");
                            kamar="Kamar";
                        }else if(kamar.equals("")){
                            kamar="Poli";
                            namakamar=Sequel.cariIsi("select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "+
                                        "where reg_periksa.no_rawat='"+Kd2.getText()+"'");
                        }
                        Map<String, Object> param = new HashMap<>();
                        param.put("noperiksa",Kd2.getText());
                        param.put("norm",NoRM.getText());
                        param.put("namapasien",Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=? ",NoRM.getText()));
                        param.put("jkel",Jk.getText());
                        param.put("umur",Umur.getText());
                        param.put("pengirim",tbDokter.getValueAt(tbDokter.getSelectedRow(),5).toString());
                        param.put("tanggal",Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                        param.put("penjab",tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString());
                        param.put("petugas",tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString());
                        param.put("alamat",Alamat.getText());
                        param.put("kamar",kamar);
                        param.put("namakamar",namakamar);
                        param.put("pemeriksaan",pemeriksaan);
                        param.put("jam",tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());
                        param.put("namars",akses.getnamars());
                        param.put("alamatrs",akses.getalamatrs());
                        param.put("kotars",akses.getkabupatenrs());
                        param.put("propinsirs",akses.getpropinsirs());
                        param.put("kontakrs",akses.getkontakrs());
                        param.put("emailrs",akses.getemailrs());
                        param.put("hasil",HasilPeriksa.getText());
                        param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
                        finger=Sequel.cariIsi("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",kdpenjab);
                        param.put("finger","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString()+"\nID "+(finger.equals("")?kdpenjab:finger)+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                        param.put("finger2","#1A");

                        pilihan = (String)JOptionPane.showInputDialog(null,"Silahkan pilih hasil pemeriksaan..!","Hasil Pemeriksaan",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Model 1","Model 2","Model 3"},"Model 1");
                        switch (pilihan) {
                            case "Model 1":
                                laporan="rptPeriksaRadiologi";
                                break;
                            case "Model 2":
                                laporan="rptPeriksaRadiologi2";
                                break;
                            case "Model 3":
                                laporan="rptPeriksaRadiologi3";
                                break;
                        }
                        if(Valid.MyReportPDF2(laporan+"TTE.jasper","report","::[ Pemeriksaan Radiologi ]::",param)){
                            File f = new File("./report/"+laporan+"TTE.pdf");
                            try {
                                HttpPost post = new HttpPost(koneksiDB.URLAPISERTISIGN());
                                post.addHeader("apikey",koneksiDB.APIKEYSERTISIGN());
                                post.addHeader("Accept","application/json");
                                MultipartEntityBuilder entityBuilder = MultipartEntityBuilder.create()
                                    .addBinaryBody("document", f, ContentType.APPLICATION_PDF, f.getName())
                                    .addTextBody("signer",Sequel.cariIsi("select petugas.email from petugas where petugas.nip=?", akses.getkode()))
                                    .addTextBody("keyword","#1A")
                                    .addTextBody("qrValue","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString()+"\nID "+Sequel.cariIsi("select pegawai.no_ktp from pegawai where pegawai.nik=?", akses.getkode())+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()))
                                    .addTextBody("w", "40")
                                    .addTextBody("h", "40");
                                HttpEntity entity = entityBuilder.build();
                                post.setEntity(entity);
                                System.out.println("URL Kirim File : "+koneksiDB.URLAPISERTISIGN());
                                try (CloseableHttpClient httpClient = HttpClients.createDefault(); CloseableHttpResponse response = httpClient.execute(post)) {
                                    if (response.getCode() == 200) {
                                        json=EntityUtils.toString(response.getEntity());
                                        System.out.println("Respon Kirim File : " + json);
                                        root = mapper.readTree(json);
                                        System.out.println("Id File : " +root.path("data").path("transaction_id").asText());
                                        System.out.println("URL Callback File : "+koneksiDB.URLDOKUMENSERTISIGN()+"/"+root.path("data").path("transaction_id").asText()+".pdf");
                                        URLSertisign.setText(koneksiDB.URLDOKUMENSERTISIGN()+"/"+root.path("data").path("transaction_id").asText()+".pdf");
                                        WindowURLSertisign.setAlwaysOnTop(true);
                                        WindowURLSertisign.setLocationRelativeTo(internalFrame1);
                                        WindowURLSertisign.setVisible(true);
                                    } else {
                                        json=EntityUtils.toString(response.getEntity());
                                        System.out.println("Notifikasi : " + json);
                                        JOptionPane.showMessageDialog(null,"Pengiriman ke Sertisign gagal, kode : "+response.getCode()+"\n"+json);
                                    }
                                } catch (Exception a) {
                                    System.out.println("Notifikasi : " + a);
                                    JOptionPane.showMessageDialog(null,"Pengiriman ke Sertisign gagal : "+a);
                                }
                            } catch (Exception e) {
                                System.out.println("Notifikasi : " + e);
                                JOptionPane.showMessageDialog(null,"Pengiriman ke Sertisign gagal : "+e);
                            }
                        }

                        this.setCursor(Cursor.getDefaultCursor());
                    }else{
                        this.setCursor(Cursor.getDefaultCursor());
                        JOptionPane.showMessageDialog(null,"Hanya bisa ditandatangani oleh dokter atau petugas yang bersangkutan..!!");
                    }
                }
            }
        }
    }//GEN-LAST:event_BtnPrint1ActionPerformed

    private void BtnCloseUrlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCloseUrlActionPerformed
        URLSertisign.setText("");
        WindowURLSertisign.dispose();
    }//GEN-LAST:event_BtnCloseUrlActionPerformed

    private void BtnBukaURLActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnBukaURLActionPerformed
        try {
            Desktop.getDesktop().browse(new URI(URLSertisign.getText()));
        } catch (Exception e) {
            JOptionPane.showMessageDialog(rootPane,"File belum tersedia, silahkan tunggu beberapa saat lagi..!!");
            System.out.println("Notifikasi : " + e);
        }
    }//GEN-LAST:event_BtnBukaURLActionPerformed

    private void BtnDownloadFileActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnDownloadFileActionPerformed
        try {
            URL url = new URL(URLSertisign.getText());
            try (ReadableByteChannel readableByteChannel = Channels.newChannel(url.openStream()); FileOutputStream fileOutputStream = new FileOutputStream("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf")) {
                fileOutputStream.getChannel().transferFrom(readableByteChannel, 0, Long.MAX_VALUE);
            }
            System.out.println("Download Selesai : " + "DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf");
        } catch (IOException e) {
            JOptionPane.showMessageDialog(rootPane,"File belum tersedia, silahkan tunggu & ulangi beberapa saat lagi..!!");
            System.out.println("Notifikasi : " + e);
        }
    }//GEN-LAST:event_BtnDownloadFileActionPerformed

    private void BtnDownloadBukaFileActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnDownloadBukaFileActionPerformed
        try {
            URL url = new URL(URLSertisign.getText());
            try (ReadableByteChannel readableByteChannel = Channels.newChannel(url.openStream()); FileOutputStream fileOutputStream = new FileOutputStream("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf")) {
                fileOutputStream.getChannel().transferFrom(readableByteChannel, 0, Long.MAX_VALUE);
            }
            System.out.println("Download Selesai : " + "DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf");
            Desktop.getDesktop().browse(new File("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf").toURI());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(rootPane,"File belum tersedia, silahkan tunggu & ulangi beberapa saat lagi..!!");
            System.out.println("Notifikasi : " + e);
        }
    }//GEN-LAST:event_BtnDownloadBukaFileActionPerformed

    private void BtnClosePhraseActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnClosePhraseActionPerformed
        Phrase.setText("");
        WindowPhrase.dispose();
    }//GEN-LAST:event_BtnClosePhraseActionPerformed

    private void BtnSimpanTandaTanganActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpanTandaTanganActionPerformed
        if(Phrase.getText().equals("")){
            Valid.textKosong(Phrase,"Phrase");
        }else{
            if(tabMode.getRowCount()==0){
                JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
                TCari.requestFocus();
            }else if(tbDokter.getSelectedRow()<= -1){
                JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
            }else {
                if(Kd2.getText().equals("")){
                    JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
                }else{
                    this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                    pemeriksaan="";
                    try {
                        ps2=koneksi.prepareStatement(
                                    "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya,"+
                                    "periksa_radiologi.kd_dokter,periksa_radiologi.nip,periksa_radiologi.proyeksi,periksa_radiologi.kV,periksa_radiologi.mAS,periksa_radiologi.FFD,"+
                                    "periksa_radiologi.BSF,periksa_radiologi.inak,periksa_radiologi.jml_penyinaran,periksa_radiologi.dosis from periksa_radiologi inner join jns_perawatan_radiologi "+
                                    "on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "+
                                    "and periksa_radiologi.jam=?");
                        try {
                            ps2.setString(1,NoRawatDicari.getText());
                            ps2.setString(2,TglDicari.getText());
                            ps2.setString(3,JamDicari.getText());
                            rs2=ps2.executeQuery();
                            while(rs2.next()){
                                pemeriksaan=rs2.getString("nm_perawatan")+", "+pemeriksaan;
                                kdpenjab=rs2.getString("kd_dokter");
                                kdpetugas=rs2.getString("nip");
                            }
                        } catch (Exception e) {
                            System.out.println("simrskhanza.DlgCariPeriksaRadiologi.BtnPrint1ActionPerformed() ps2 : "+e);
                        } finally{
                            if(rs2!=null){
                                rs2.close();
                            }
                            if(ps2!=null){
                                ps2.close();
                            }
                        }

                    } catch (Exception e) {
                        System.out.println("Notifikasi Pemeriksaan : "+e);
                    }
                    if(akses.getkode().equals(kdpenjab)){
                        String laporan="";
                        Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? ",NoRM,Kd2.getText());
                        Sequel.cariIsi("select pasien.jk from pasien where pasien.no_rkm_medis=? ",Jk,NoRM.getText());
                        Sequel.cariIsi("select pasien.umur from pasien where pasien.no_rkm_medis=?",Umur,NoRM.getText());
                        Sequel.cariIsi("select concat(pasien.alamat,', ',kelurahan.nm_kel,', ',kecamatan.nm_kec,', ',kabupaten.nm_kab) as alamat from pasien inner join kelurahan inner join kecamatan inner join kabupaten on pasien.kd_kel=kelurahan.kd_kel and pasien.kd_kec=kecamatan.kd_kec and pasien.kd_kab=kabupaten.kd_kab where no_rkm_medis=? ",Alamat,NoRM.getText());

                        kamar=Sequel.cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"+Kd2.getText()+"' order by kamar_inap.tgl_masuk desc limit 1");
                        if(!kamar.equals("")){
                            namakamar=kamar+", "+Sequel.cariIsi("select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "+
                                        " where kamar.kd_kamar='"+kamar+"' ");
                            kamar="Kamar";
                        }else if(kamar.equals("")){
                            kamar="Poli";
                            namakamar=Sequel.cariIsi("select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "+
                                        "where reg_periksa.no_rawat='"+Kd2.getText()+"'");
                        }
                        Map<String, Object> param = new HashMap<>();
                        param.put("noperiksa",Kd2.getText());
                        param.put("norm",NoRM.getText());
                        param.put("namapasien",Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=? ",NoRM.getText()));
                        param.put("jkel",Jk.getText());
                        param.put("umur",Umur.getText());
                        param.put("pengirim",tbDokter.getValueAt(tbDokter.getSelectedRow(),5).toString());
                        param.put("tanggal",Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                        param.put("penjab",tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString());
                        param.put("petugas",tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString());
                        param.put("alamat",Alamat.getText());
                        param.put("kamar",kamar);
                        param.put("namakamar",namakamar);
                        param.put("pemeriksaan",pemeriksaan);
                        param.put("jam",tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());
                        param.put("namars",akses.getnamars());
                        param.put("alamatrs",akses.getalamatrs());
                        param.put("kotars",akses.getkabupatenrs());
                        param.put("propinsirs",akses.getpropinsirs());
                        param.put("kontakrs",akses.getkontakrs());
                        param.put("emailrs",akses.getemailrs());
                        param.put("hasil",HasilPeriksa.getText());
                        param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
                        param.put("finger","#");
                        finger=Sequel.cariIsi("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",kdpetugas);
                        param.put("finger2","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString()+"\nID "+(finger.equals("")?kdpetugas:finger)+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));

                        pilihan = (String)JOptionPane.showInputDialog(null,"Silahkan pilih hasil pemeriksaan..!","Hasil Pemeriksaan",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Model 1","Model 2","Model 3"},"Model 1");
                        switch (pilihan) {
                            case "Model 1":
                                laporan="rptPeriksaRadiologi";
                                break;
                            case "Model 2":
                                laporan="rptPeriksaRadiologi2";
                                break;
                            case "Model 3":
                                laporan="rptPeriksaRadiologi3";
                                break;
                        }
                        if(Valid.MyReportPDF2(laporan+"TTE.jasper","report","::[ Pemeriksaan Radiologi ]::",param)){
                            File f = new File("./report/"+laporan+"TTE.pdf");
                            try {
                                HttpPost post = new HttpPost(koneksiDB.URLAKSESFILEESIGN());
                                post.setHeader("Content-Type", "application/json");
                                post.addHeader("username", koneksiDB.USERNAMEAPIESIGN());
                                post.addHeader("password", koneksiDB.PASSAPIESIGN());
                                post.addHeader("url", koneksiDB.URLAPIESIGN());

                                byte[] fileContent = Files.readAllBytes(f.toPath());

                                json="{" +
                                         "\"file\":\""+Base64.getEncoder().encodeToString(fileContent)+"\"," +
                                         "\"nik\":\""+Sequel.cariIsi("select pegawai.no_ktp from pegawai where pegawai.nik=?", akses.getkode())+"\"," +
                                         "\"passphrase\":"+mapper.writeValueAsString(Phrase.getText())+"," +
                                         "\"tampilan\":\"visible\"," +
                                         "\"image\":\"false\"," +
                                         "\"linkQR\":"+mapper.writeValueAsString("Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+" dan ditandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString()+" ID "+kdpenjab+" Tanggal "+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()))+"," +
                                         "\"width\":\"55\"," +
                                         "\"height\":\"55\"," +
                                         "\"tag_koordinat\":\"#\"" +
                                      "}";

                                System.out.println("URL Akses file :"+koneksiDB.URLAKSESFILEESIGN());
                                post.setEntity(new StringEntity(json));
                                try (CloseableHttpClient httpClient = HttpClients.createDefault(); CloseableHttpResponse response = httpClient.execute(post)) {
                                    System.out.println("Response Status : " + response.getCode());
                                    json=EntityUtils.toString(response.getEntity());
                                    root = mapper.readTree(json);
                                    if (response.getCode() == 200) {
                                        try (FileOutputStream fos = new FileOutputStream(new File("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf"))) {
                                            byte[] fileBytes = Base64.getDecoder().decode(root.path("response").asText());
                                            fos.write(fileBytes);
                                            WindowPhrase.dispose();
                                            JOptionPane.showMessageDialog(null,"Proses tanda tangan berhasil...");
                                            Desktop.getDesktop().browse(new File("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf").toURI());
                                        } catch (Exception e) {
                                            WindowPhrase.dispose();
                                            JOptionPane.showMessageDialog(null,"Gagal mengkonversi base64 ke file...");
                                            System.out.println("Notif : " +e);
                                        }
                                    } else {
                                        WindowPhrase.dispose();
                                        JOptionPane.showMessageDialog(null,"Code : "+root.path("metadata").path("code").asText()+" Pesan : "+root.path("metadata").path("message").asText());
                                    }
                                } catch (IOException a) {
                                    System.out.println("Notifikasi : " + a);
                                    WindowPhrase.dispose();
                                    JOptionPane.showMessageDialog(null,""+a);
                                }
                            } catch (Exception e) {
                                System.out.println("Notifikasi : " + e);
                                WindowPhrase.dispose();
                                JOptionPane.showMessageDialog(null,""+e);
                            }
                        }

                        this.setCursor(Cursor.getDefaultCursor());
                    }else if(akses.getkode().equals(kdpetugas)){
                        String laporan="";
                        Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? ",NoRM,Kd2.getText());
                        Sequel.cariIsi("select pasien.jk from pasien where pasien.no_rkm_medis=? ",Jk,NoRM.getText());
                        Sequel.cariIsi("select pasien.umur from pasien where pasien.no_rkm_medis=?",Umur,NoRM.getText());
                        Sequel.cariIsi("select concat(pasien.alamat,', ',kelurahan.nm_kel,', ',kecamatan.nm_kec,', ',kabupaten.nm_kab) as alamat from pasien inner join kelurahan inner join kecamatan inner join kabupaten on pasien.kd_kel=kelurahan.kd_kel and pasien.kd_kec=kecamatan.kd_kec and pasien.kd_kab=kabupaten.kd_kab where no_rkm_medis=? ",Alamat,NoRM.getText());

                        kamar=Sequel.cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"+Kd2.getText()+"' order by kamar_inap.tgl_masuk desc limit 1");
                        if(!kamar.equals("")){
                            namakamar=kamar+", "+Sequel.cariIsi("select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "+
                                        " where kamar.kd_kamar='"+kamar+"' ");
                            kamar="Kamar";
                        }else if(kamar.equals("")){
                            kamar="Poli";
                            namakamar=Sequel.cariIsi("select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "+
                                        "where reg_periksa.no_rawat='"+Kd2.getText()+"'");
                        }
                        Map<String, Object> param = new HashMap<>();
                        param.put("noperiksa",Kd2.getText());
                        param.put("norm",NoRM.getText());
                        param.put("namapasien",Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=? ",NoRM.getText()));
                        param.put("jkel",Jk.getText());
                        param.put("umur",Umur.getText());
                        param.put("pengirim",tbDokter.getValueAt(tbDokter.getSelectedRow(),5).toString());
                        param.put("tanggal",Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                        param.put("penjab",tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString());
                        param.put("petugas",tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString());
                        param.put("alamat",Alamat.getText());
                        param.put("kamar",kamar);
                        param.put("namakamar",namakamar);
                        param.put("pemeriksaan",pemeriksaan);
                        param.put("jam",tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());
                        param.put("namars",akses.getnamars());
                        param.put("alamatrs",akses.getalamatrs());
                        param.put("kotars",akses.getkabupatenrs());
                        param.put("propinsirs",akses.getpropinsirs());
                        param.put("kontakrs",akses.getkontakrs());
                        param.put("emailrs",akses.getemailrs());
                        param.put("hasil",HasilPeriksa.getText());
                        param.put("logo",Sequel.cariGambar("select setting.logo from setting"));
                        finger=Sequel.cariIsi("select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",kdpenjab);
                        param.put("finger","Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+"\nDitandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString()+"\nID "+(finger.equals("")?kdpenjab:finger)+"\n"+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()));
                        param.put("finger2","#");

                        pilihan = (String)JOptionPane.showInputDialog(null,"Silahkan pilih hasil pemeriksaan..!","Hasil Pemeriksaan",JOptionPane.QUESTION_MESSAGE,null,new Object[]{"Model 1","Model 2","Model 3"},"Model 1");
                        switch (pilihan) {
                            case "Model 1":
                                laporan="rptPeriksaRadiologi";
                                break;
                            case "Model 2":
                                laporan="rptPeriksaRadiologi2";
                                break;
                            case "Model 3":
                                laporan="rptPeriksaRadiologi3";
                                break;
                        }
                        if(Valid.MyReportPDF2(laporan+"TTE.jasper","report","::[ Pemeriksaan Radiologi ]::",param)){
                            File f = new File("./report/"+laporan+"TTE.pdf");
                            try {
                                HttpPost post = new HttpPost(koneksiDB.URLAKSESFILEESIGN());
                                post.setHeader("Content-Type", "application/json");
                                post.addHeader("username", koneksiDB.USERNAMEAPIESIGN());
                                post.addHeader("password", koneksiDB.PASSAPIESIGN());
                                post.addHeader("url", koneksiDB.URLAPIESIGN());

                                byte[] fileContent = Files.readAllBytes(f.toPath());

                                json="{" +
                                         "\"file\":\""+Base64.getEncoder().encodeToString(fileContent)+"\"," +
                                         "\"nik\":\""+Sequel.cariIsi("select pegawai.no_ktp from pegawai where pegawai.nik=?", akses.getkode())+"\"," +
                                         "\"passphrase\":"+mapper.writeValueAsString(Phrase.getText())+"," +
                                         "\"tampilan\":\"visible\"," +
                                         "\"image\":\"false\"," +
                                         "\"linkQR\":"+mapper.writeValueAsString("Dikeluarkan di "+akses.getnamars()+", Kabupaten/Kota "+akses.getkabupatenrs()+" dan ditandatangani secara elektronik oleh "+tbDokter.getValueAt(tbDokter.getSelectedRow(),2).toString()+" ID "+kdpetugas+" Tanggal "+Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString()))+"," +
                                         "\"width\":\"55\"," +
                                         "\"height\":\"55\"," +
                                         "\"tag_koordinat\":\"#\"" +
                                      "}";

                                System.out.println("URL Akses file :"+koneksiDB.URLAKSESFILEESIGN());
                                post.setEntity(new StringEntity(json));
                                try (CloseableHttpClient httpClient = HttpClients.createDefault(); CloseableHttpResponse response = httpClient.execute(post)) {
                                    System.out.println("Response Status : " + response.getCode());
                                    json=EntityUtils.toString(response.getEntity());
                                    root = mapper.readTree(json);
                                    if (response.getCode() == 200) {
                                        try (FileOutputStream fos = new FileOutputStream(new File("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf"))) {
                                            byte[] fileBytes = Base64.getDecoder().decode(root.path("response").asText());
                                            fos.write(fileBytes);
                                            WindowPhrase.dispose();
                                            JOptionPane.showMessageDialog(null,"Proses tanda tangan berhasil...");
                                            Desktop.getDesktop().browse(new File("DlgCariPeriksaRadiologi"+Kd2.getText().trim().replaceAll("/","")+".pdf").toURI());
                                        } catch (Exception e) {
                                            WindowPhrase.dispose();
                                            JOptionPane.showMessageDialog(null,"Gagal mengkonversi base64 ke file...");
                                            System.out.println("Notif : " +e);
                                        }
                                    } else {
                                        WindowPhrase.dispose();
                                        JOptionPane.showMessageDialog(null,"Code : "+root.path("metadata").path("code").asText()+" Pesan : "+root.path("metadata").path("message").asText());
                                    }
                                } catch (IOException a) {
                                    System.out.println("Notifikasi : " + a);
                                    WindowPhrase.dispose();
                                    JOptionPane.showMessageDialog(null,""+a);
                                }
                            } catch (Exception e) {
                                System.out.println("Notifikasi : " + e);
                                WindowPhrase.dispose();
                                JOptionPane.showMessageDialog(null,""+e);
                            }
                        }

                        this.setCursor(Cursor.getDefaultCursor());
                    }else{
                        this.setCursor(Cursor.getDefaultCursor());
                    }
                }
            }
            Phrase.setText("");
            json="";
            root=null;
        }
    }//GEN-LAST:event_BtnSimpanTandaTanganActionPerformed

    private void BtnPrint1KeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnPrint1KeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnPrintActionPerformed(null);
        }else{
          //  Valid.pindah(evt, BtnBatal,BtnCari);
        }
    }//GEN-LAST:event_BtnPrint1KeyPressed

    private void BtnSimpanActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpanActionPerformed
            if(Kd2.getText().equals("")){
                JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                if(HasilPeriksa.getText().equals("")){
                Sequel.queryu2("delete from hasil_radiologi where no_rawat=? and tgl_periksa=? and jam=?", 3,
                        new String[]{
                        NoRawatDicari.getText(),TglDicari.getText(),JamDicari.getText()
                    });
                }else{
                Sequel.queryu2("delete from hasil_radiologi where no_rawat=? and tgl_periksa=? and jam=?", 3,
                        new String[]{
                        NoRawatDicari.getText(),TglDicari.getText(),JamDicari.getText()
                    });
                    Sequel.menyimpan("hasil_radiologi","?,?,?,?","Hasil Pemeriksaan", 4,new String[]{
                        NoRawatDicari.getText(),TglDicari.getText(),JamDicari.getText(),HasilPeriksa.getText()
                    });
                }

                JOptionPane.showMessageDialog(null,"Proses update selesai...!!!!");
            }
    }//GEN-LAST:event_BtnSimpanActionPerformed

    private void BtnSimpanKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_BtnSimpanKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_SPACE){
            BtnSimpanActionPerformed(null);
        }
    }//GEN-LAST:event_BtnSimpanKeyPressed

    private void PenjabKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_PenjabKeyPressed
        // TODO add your handling code here:
    }//GEN-LAST:event_PenjabKeyPressed

    private void BtnSimpan4ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnSimpan4ActionPerformed
        if(tbDokter.getSelectedRow()>-1){
            if(!tbDokter.getValueAt(tbDokter.getSelectedRow(),1).toString().equals("")){
                Sequel.queryu2(
                        "update periksa_radiologi set nip=?,dokter_perujuk=?,kd_dokter=? where no_rawat=? and tgl_periksa=? and jam=?",
                        6, new String[]{
                            KdPtgUbah.getText(), KodePerujuk.getText(), KodePj.getText(),
                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString(),
                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString(),
                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString()
                        });
                tampil();
                dokter.dispose();
                petugas.dispose();
                WindowGantiDokterParamedis.dispose();
            }
        }
    }//GEN-LAST:event_BtnSimpan4ActionPerformed

    private void BtnCloseIn4ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnCloseIn4ActionPerformed
        dokter.dispose();
        petugas.dispose();
        WindowGantiDokterParamedis.dispose();
    }//GEN-LAST:event_BtnCloseIn4ActionPerformed

    private void btnDokterPjActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDokterPjActionPerformed
        pilihan = "penjab";
        akses.setform("DlgCariPeriksaRadiologi");
        dokter.emptTeks();
        dokter.isCek();
            dokter.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            dokter.setLocationRelativeTo(internalFrame1);
        dokter.setVisible(true);
    }//GEN-LAST:event_btnDokterPjActionPerformed

    private void btnDokterActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDokterActionPerformed
        pilihan = "perujuk";
        akses.setform("DlgCariPeriksaRadiologi");
        dokter.emptTeks();
        dokter.isCek();
            dokter.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            dokter.setLocationRelativeTo(internalFrame1);
        dokter.setVisible(true);
    }//GEN-LAST:event_btnDokterActionPerformed

    private void KodePerujukKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_KodePerujukKeyPressed
        if (evt.getKeyCode() == KeyEvent.VK_PAGE_DOWN) {
            NmPerujuk.setText(dokter.tampil3(KodePerujuk.getText()));
        } else if (evt.getKeyCode() == KeyEvent.VK_UP) {
            btnDokterActionPerformed(null);
        }else{
            Valid.pindah(evt,KdPtgUbah,BtnSimpan4);
        }
    }//GEN-LAST:event_KodePerujukKeyPressed

    private void KdPtgUbahKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_KdPtgUbahKeyPressed
        if(evt.getKeyCode()==KeyEvent.VK_PAGE_DOWN){
            NmPtgUbah.setText(petugas.tampil3(KdPtgUbah.getText()));
        }else if(evt.getKeyCode()==KeyEvent.VK_UP){
            btnPetugasActionPerformed(null);
        }else{
            Valid.pindah(evt,KodePj,KodePerujuk);
        }
    }//GEN-LAST:event_KdPtgUbahKeyPressed

    private void btnPetugas1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnPetugas1ActionPerformed
        akses.setform("DlgCariPeriksaRadiologi");
        pilihan = "ubahpetugas";
        petugas.emptTeks();
        petugas.isCek();
            petugas.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            petugas.setLocationRelativeTo(internalFrame1);
        petugas.setAlwaysOnTop(false);
        petugas.setVisible(true);
    }//GEN-LAST:event_btnPetugas1ActionPerformed

    private void MnUbahDokterPetugasActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_MnUbahDokterPetugasActionPerformed
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
            TCari.requestFocus();
        }else if(tbDokter.getSelectedRow()<= -1){
            JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
        }else {
            if(Kd2.getText().equals("")||Petugas.getText().equals("")){
               JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                if(Sequel.cariRegistrasi(tbDokter.getValueAt(tbDokter.getSelectedRow(),1).toString())>0){
                    JOptionPane.showMessageDialog(rootPane,
                            "Data billing sudah terverifikasi, data tidak boleh diubah.\nSilahkan hubungi bagian kasir/keuangan ..!!");
                    TCari.requestFocus();
                }else{
                    panggilMedis();
                }
            }
        }
    }//GEN-LAST:event_MnUbahDokterPetugasActionPerformed

    private void ppBerkasDigitalBtnPrintActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ppBerkasDigitalBtnPrintActionPerformed
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
            TCari.requestFocus();
        }else if(tbDokter.getSelectedRow()<= -1){
            JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
        }else {
            if(Kd2.getText().equals("")||Petugas.getText().equals("")){
               JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                DlgBerkasRawat berkas=new DlgBerkasRawat(null,true);
                berkas.setJudul("::[ Berkas Digital Perawatan ]::","berkasrawat/pages");
                try {
                    if(akses.gethapus_berkas_digital_perawatan()==true){
                        berkas.loadURL("http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB() + "/"
                                + koneksiDB.HYBRIDWEB() + "/" + "berkasrawat/login2.php?act=login&usere="
                                + koneksiDB.USERHYBRIDWEB() + "&passwordte=" + koneksiDB.PASHYBRIDWEB() + "&no_rawat="
                                + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString());
                    } else {
                        berkas.loadURL("http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB() + "/"
                                + koneksiDB.HYBRIDWEB() + "/" + "berkasrawat/login2nonhapus.php?act=login&usere="
                                + koneksiDB.USERHYBRIDWEB() + "&passwordte=" + koneksiDB.PASHYBRIDWEB() + "&no_rawat="
                                + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString());
                    }
                } catch (Exception ex) {
                    System.out.println("Notifikasi : "+ex);
                }

                berkas.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
                berkas.setLocationRelativeTo(internalFrame1);
                berkas.setVisible(true);
            }
        }
        this.setCursor(Cursor.getDefaultCursor());
    }//GEN-LAST:event_ppBerkasDigitalBtnPrintActionPerformed

    private void ChkAccorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChkAccorActionPerformed
        if(tbDokter.getSelectedRow()!= -1){
            isPhoto();
            panggilPhoto();
        }else{
            ChkAccor.setSelected(false);
            JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data yang mau ditampilkan...!!!!");
        }
    }//GEN-LAST:event_ChkAccorActionPerformed

    private void btnAmbilPhotoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAmbilPhotoActionPerformed
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
            TCari.requestFocus();
        }else if(tbDokter.getSelectedRow()<= -1){
            JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
        }else {
            if(Kd2.getText().equals("")||Petugas.getText().equals("")){
               JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                Valid.panggilUrl("radiologi/login.php?act=login&usere=" + koneksiDB.USERHYBRIDWEB() + "&passwordte="
                        + koneksiDB.PASHYBRIDWEB() + "&no_rawat=" + NoRawatDicari.getText() + "&tanggal="
                        + TglDicari.getText() + "&jam=" + JamDicari.getText());
                this.setCursor(Cursor.getDefaultCursor());
            }
        }
        this.setCursor(Cursor.getDefaultCursor());
    }//GEN-LAST:event_btnAmbilPhotoActionPerformed

    private void BtnRefreshPhotoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnRefreshPhotoActionPerformed
        panggilPhoto();
    }//GEN-LAST:event_BtnRefreshPhotoActionPerformed

    private void BtnKirimOrthancActionPerformed(java.awt.event.ActionEvent evt) {
        if (tabMode.getRowCount() == 0) {
            JOptionPane.showMessageDialog(null, "Maaf, tidak ada data pemeriksaan di daftar.");
            return;
                    }

        // Kumpulkan semua kombinasi unik (no_rawat, tgl_periksa, jam) dari baris header di tabMode
        // Baris header = kolom 0 tidak kosong dan bukan ">>"
        List<String[]> daftarPemeriksaan = new ArrayList<>();
        for (int r = 0; r < tabMode.getRowCount(); r++) {
            Object col0 = tabMode.getValueAt(r, 0);
            if (col0 != null && !col0.toString().trim().isEmpty() && !col0.toString().equals(">>")) {
                Object col3 = tabMode.getValueAt(r, 3);
                Object col4 = tabMode.getValueAt(r, 4);
                if (col3 != null && col4 != null
                        && !col3.toString().trim().isEmpty()
                        && !col4.toString().trim().isEmpty()) {
                    daftarPemeriksaan.add(new String[]{
                        col0.toString(), col3.toString(), col4.toString()
                    });
                }
            }
        }

        if (daftarPemeriksaan.isEmpty()) {
            JOptionPane.showMessageDialog(null, "Tidak ada data pemeriksaan yang bisa dikirim.");
            return;
        }

        int konfirmasi = JOptionPane.showConfirmDialog(null,
                "Ditemukan " + daftarPemeriksaan.size() + " pemeriksaan di daftar.\n"
                + "Lanjut kirim semua gambar ke Orthanc?",
                "Konfirmasi Kirim Semua ke Orthanc",
                JOptionPane.YES_NO_OPTION);
        if (konfirmasi != JOptionPane.YES_OPTION) {
            return;
        }

        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));

        int totalGambarBerhasil = 0;
        int totalGambarGagal = 0;
        int totalPemeriksaanDiproses = 0;
        int totalPemeriksaanSkip = 0;

        try {
            for (String[] periksa : daftarPemeriksaan) {
                String noRawat = periksa[0];
                String tglPeriksa = periksa[1];
                String jamPeriksa = periksa[2];

                try {
                    // 1. Ambil No.RM dari no_rawat
                    String norm = "";
                    PreparedStatement psRM = koneksi.prepareStatement(
                            "select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?");
                    try {
                        psRM.setString(1, noRawat);
                        ResultSet rsRM = psRM.executeQuery();
                        if (rsRM.next()) {
                            norm = rsRM.getString("no_rkm_medis");
                        }
                    } finally {
                        if (psRM != null) {
                            psRM.close();
                        }
                    }

                    if (norm.isEmpty()) {
                        totalPemeriksaanSkip++;
                        continue;
                    }

                    // 2. Ambil data pasien (Nama, Tgl.Lahir, JK)
                    String nmpasien = "";
                    String tglLahir = "";
                    String jk = "";
                    PreparedStatement psPasien = koneksi.prepareStatement(
                            "select nm_pasien, tgl_lahir, jk from pasien where no_rkm_medis=?");
                    try {
                        psPasien.setString(1, norm);
                        ResultSet rsPasien = psPasien.executeQuery();
                        if (rsPasien.next()) {
                            nmpasien = rsPasien.getString("nm_pasien");
                            tglLahir = rsPasien.getString("tgl_lahir");
                            jk = rsPasien.getString("jk");
                        }
                    } finally {
                        if (psPasien != null) {
                            psPasien.close();
                        }
                    }

                    // 3. Ambil nama pemeriksaan
                    String nmPemeriksaan = "";
                    PreparedStatement psPeriksa = koneksi.prepareStatement(
                            "select jns_perawatan_radiologi.nm_perawatan from periksa_radiologi "
                            + "inner join jns_perawatan_radiologi on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw "
                            + "where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? and periksa_radiologi.jam=?");
                    try {
                        psPeriksa.setString(1, noRawat);
                        psPeriksa.setString(2, tglPeriksa);
                        psPeriksa.setString(3, jamPeriksa);
                        ResultSet rsPeriksa = psPeriksa.executeQuery();
                        if (rsPeriksa.next()) {
                            nmPemeriksaan = rsPeriksa.getString("nm_perawatan");
                        }
                    } finally {
                        if (psPeriksa != null) {
                            psPeriksa.close();
                        }
                    }

                    // 4. Tentukan Accession Number (format ACSN ServiceRequest SatuSehat)
                    String accession = acsnSatuSehat(noRawat, tglPeriksa, jamPeriksa);

                    if (accession.isEmpty()) {
                        // Lewati jika tidak ada no. order
                        totalPemeriksaanSkip++;
                        continue;
                    }

                    // 5. Ambil daftar gambar dan kirim ke Orthanc
                    PreparedStatement psGambar = koneksi.prepareStatement(
                            "select lokasi_gambar from gambar_radiologi where no_rawat=? and tgl_periksa=? and jam=?");
                    try {
                        psGambar.setString(1, noRawat);
                        psGambar.setString(2, tglPeriksa);
                        psGambar.setString(3, jamPeriksa);
                        ResultSet rsGambar = psGambar.executeQuery();
                        int urut = 0;
                        ApiOrthanc orthancSend = new ApiOrthanc();
                        while (rsGambar.next()) {
                            urut++;
                            String urlGambar = "http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB() + "/"
                                    + koneksiDB.HYBRIDWEB() + "/radiologi/" + rsGambar.getString("lokasi_gambar");
                            String instanceId = orthancSend.KirimKeOrthanc(noRawat, nmpasien, norm, tglLahir,
                                    jk, accession, urlGambar, tglPeriksa, nmPemeriksaan,
                                    "Radiology Image converted from SIMRS", orthancSend.getModality(nmPemeriksaan),
                                    String.valueOf(urut));
                            if (!instanceId.equals("")) {
                                totalGambarBerhasil++;
                            } else {
                                totalGambarGagal++;
                            }
                        }
                        if (urut > 0) {
                            totalPemeriksaanDiproses++;
                        } else {
                            // Ada order tapi tidak ada gambar
                            totalPemeriksaanSkip++;
                        }
                    } finally {
                        if (psGambar != null) {
                            psGambar.close();
                        }
                    }

                } catch (Exception ePemeriksaan) {
                    System.out.println("Notifikasi Kirim Orthanc [" + noRawat + "]: " + ePemeriksaan);
                    totalGambarGagal++;
                }
            }

            JOptionPane.showMessageDialog(null,
                    "Selesai mengirim ke Orthanc.\n"
                    + "Pemeriksaan diproses : " + totalPemeriksaanDiproses + "\n"
                    + "Pemeriksaan dilewati : " + totalPemeriksaanSkip + " (no order / no gambar)\n"
                    + "Gambar berhasil      : " + totalGambarBerhasil + "\n"
                    + "Gambar gagal         : " + totalGambarGagal);

        } catch (Exception e) {
            System.out.println("Notifikasi Kirim Semua Orthanc: " + e);
            JOptionPane.showMessageDialog(null, "Gagal mengirim ke Orthanc: " + e.getMessage());
        }
        this.setCursor(Cursor.getDefaultCursor());
    }

    private void btnAmbilPhoto1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnAmbilPhoto1ActionPerformed
        akses.setform("DlgCariPeriksaRadiologi");
        if (templatehasil == null || !templatehasil.isDisplayable()) {
            templatehasil=new MasterCariTemplateHasilRadiologi(null,false);
            templatehasil.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            templatehasil.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent e) {
                    if(akses.getform().equals("DlgCariPeriksaRadiologi")){
                        if(templatehasil.getTable().getSelectedRow()!= -1){
                            HasilPeriksa.setText(templatehasil.getTable().getValueAt(templatehasil.getTable().getSelectedRow(),2).toString());
                        }
                        HasilPeriksa.requestFocus();
                    }
                    templatehasil=null;
                }
            });

            templatehasil.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
            templatehasil.setLocationRelativeTo(internalFrame1);
        }
        if (templatehasil == null) return;
        if (!templatehasil.isVisible()) {
            templatehasil.emptTeks();
            templatehasil.isCek();
        }

        if (templatehasil.isVisible()) {
            templatehasil.toFront();
            return;
        }
        templatehasil.setVisible(true);
    }//GEN-LAST:event_btnAmbilPhoto1ActionPerformed

    private void BtnGenerateAIActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_BtnGenerateAIActionPerformed
        if (Kd2.getText().equals("") || NoRawatDicari.getText().equals("")) {
            JOptionPane.showMessageDialog(null, "Maaf, silahkan pilih data terlebih dahulu...!!!!");
            return;
        }
        final String teksAwal = HasilPeriksa.getText();
        if (!teksAwal.trim().equals("") && JOptionPane.showConfirmDialog(null,
                "Teks hasil bacaan saat ini dipakai sebagai catatan temuan untuk AI,\nlalu diganti dengan draf dari AI. Lanjutkan?",
                "Generate AI", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        final String pesan;
        try {
            pesan = dataGenerateAI(teksAwal.trim());
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "Gagal membaca data pemeriksaan : " + e.getMessage());
            return;
        }
        BtnGenerateAI.setEnabled(false);
        BtnSimpan.setEnabled(false);
        HasilPeriksa.setEditable(false);
        HasilPeriksa.setText("");
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<AsistenAI.Hasil, String>() {
            @Override
            protected AsistenAI.Hasil doInBackground() {
                return new AsistenAI(PROMPT_HASIL_RADIOLOGI).kirim(pesan, akses.getkode(), potongan -> publish(potongan));
            }

            @Override
            protected void process(List<String> potongan) {
                for (String p : potongan) {
                    HasilPeriksa.append(p);
                }
            }

            @Override
            protected void done() {
                AsistenAI.Hasil h;
                try {
                    h = get();
                } catch (Exception e) {
                    h = new AsistenAI.Hasil();
                    h.pesanGagal = "Gagal : " + e.getMessage();
                }
                if (h.pesanGagal != null) {
                    HasilPeriksa.setText(teksAwal);
                } else {
                    // hasil stream bisa tertinggal di process(), jadi pakai teks lengkap
                    HasilPeriksa.setText(h.teks.replace("**", "").trim());
                    HasilPeriksa.setCaretPosition(0);
                }
                HasilPeriksa.setEditable(true);
                BtnGenerateAI.setEnabled(true);
                BtnSimpan.setEnabled(true);
                setCursor(Cursor.getDefaultCursor());
                if (h.pesanGagal != null) {
                    JOptionPane.showMessageDialog(null, h.pesanGagal);
                } else {
                    JOptionPane.showMessageDialog(null, "Draf hasil bacaan dari AI selesai. Periksa dan koreksi sesuai gambar,\n"
                            + "lalu klik Update untuk menyimpan." + (h.terpotong ? "\n(Jawaban AI terpotong karena terlalu panjang)" : ""));
                }
            }
        }.execute();
    }// GEN-LAST:event_BtnGenerateAIActionPerformed

    /** Data pemeriksaan untuk AI tanpa identitas pasien (nama, no.RM, no.rawat tidak dikirim). */
    private String dataGenerateAI(String catatan) throws Exception {
        StringBuilder data = new StringBuilder();
        try (PreparedStatement psAI = koneksi.prepareStatement(
                "select pasien.jk,reg_periksa.umurdaftar,reg_periksa.sttsumur from reg_periksa "
                + "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis where reg_periksa.no_rawat=?")) {
            psAI.setString(1, NoRawatDicari.getText());
            try (ResultSet rsAI = psAI.executeQuery()) {
                if (rsAI.next()) {
                    data.append("Pasien : ").append(rsAI.getString(1).equals("L") ? "Laki-laki" : "Perempuan")
                            .append(", umur ").append(rsAI.getString(2)).append(" ").append(rsAI.getString(3)).append("\n");
                }
            }
        }
        data.append("Jenis pemeriksaan :\n");
        try (PreparedStatement psAI = koneksi.prepareStatement(
                "select jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.proyeksi from periksa_radiologi "
                + "inner join jns_perawatan_radiologi on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw "
                + "where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? and periksa_radiologi.jam=?")) {
            psAI.setString(1, NoRawatDicari.getText());
            psAI.setString(2, TglDicari.getText());
            psAI.setString(3, JamDicari.getText());
            try (ResultSet rsAI = psAI.executeQuery()) {
                while (rsAI.next()) {
                    data.append("- ").append(rsAI.getString(1));
                    if (rsAI.getString(2) != null && !rsAI.getString(2).equals("")) {
                        data.append(" (proyeksi ").append(rsAI.getString(2)).append(")");
                    }
                    data.append("\n");
                }
            }
        }
        try (PreparedStatement psAI = koneksi.prepareStatement(
                "select diagnosa_klinis,informasi_tambahan from permintaan_radiologi where no_rawat=? and tgl_hasil=? and jam_hasil=?")) {
            psAI.setString(1, NoRawatDicari.getText());
            psAI.setString(2, TglDicari.getText());
            psAI.setString(3, JamDicari.getText());
            try (ResultSet rsAI = psAI.executeQuery()) {
                if (rsAI.next()) {
                    data.append("Diagnosa klinis : ").append(rsAI.getString(1)).append("\n");
                    if (rsAI.getString(2) != null && !rsAI.getString(2).equals("")) {
                        data.append("Informasi tambahan : ").append(rsAI.getString(2)).append("\n");
                    }
                }
            }
        }
        data.append("Catatan temuan dokter radiologi :\n").append(catatan.equals("") ? "(tidak ada)" : catatan);
        return data.toString();
    }

    private void btnDicomActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDicomActionPerformed
        if(tabModeDicom.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
            TCari.requestFocus();
        }else {
            if(tbListDicom.getSelectedRow()!= -1){
                if (tbDokter.getSelectedRow() == -1) {
                    JOptionPane.showMessageDialog(null, "Maaf, silahkan pilih data pemeriksaan terlebih dahulu..!!");
                    return;
                }
                this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                OrthancDICOM orthan=new OrthancDICOM(null,false);
                orthan.setJudul(
                        "::[ DICOM Orthanc Pasien " + tbDokter.getValueAt(tbDokter.getSelectedRow(), 1).toString()
                        + ", Series " + tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 2).toString()
                        + " ]::",
                        tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString().replaceAll("/", ""),
                        tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 2).toString(),
                        tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 1).toString(),
                        tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString());
                try {
                    System.out.println("URL : " + koneksiDB.URLORTHANC() + ":" + koneksiDB.PORTORTHANC()
                            + "/web-viewer/app/viewer.html?series="
                            + tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 2).toString());
                    orthan.loadURL(koneksiDB.URLORTHANC() + ":" + koneksiDB.PORTORTHANC()
                            + "/web-viewer/app/viewer.html?series="
                            + tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 2).toString());
                } catch (Exception ex) {
                    System.out.println("Notifikasi : "+ex);
                }
                orthan.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
                orthan.setLocationRelativeTo(internalFrame1);
                orthan.setVisible(true);
                this.setCursor(Cursor.getDefaultCursor());
            }else{
                JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
            }
        }
    }//GEN-LAST:event_btnDicomActionPerformed

    private void TabDataMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_TabDataMouseClicked
        tampilOrthanc();
    }//GEN-LAST:event_TabDataMouseClicked

    private void tbListDicomMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_tbListDicomMouseClicked
        if(tabModeDicom.getRowCount()!=0){
            if(evt.getClickCount()==2){
                btnDicomActionPerformed(null);
            }
        }
    }//GEN-LAST:event_tbListDicomMouseClicked

    private void tbListDicomKeyPressed(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_tbListDicomKeyPressed
        if(tabModeDicom.getRowCount()!=0){
            if(evt.getKeyCode()==KeyEvent.VK_SPACE){
                btnDicomActionPerformed(null);
            }
        }
    }//GEN-LAST:event_tbListDicomKeyPressed

    private void ppRiwayatBtnPrintActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ppRiwayatBtnPrintActionPerformed
        if(tabMode.getRowCount()==0){
            JOptionPane.showMessageDialog(null,"Maaf, data sudah habis...!!!!");
            TCari.requestFocus();
        }else if(tbDokter.getSelectedRow()<= -1){
            JOptionPane.showMessageDialog(null,"Maaf, Silahkan pilih data..!!");
        }else {
            if(Kd2.getText().equals("")||Petugas.getText().equals("")){
               JOptionPane.showMessageDialog(null,"Maaf, silahkan pilih data terlebih dahulu...!!!!");
            }else{
                this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
                RMRiwayatPerawatan resume=new RMRiwayatPerawatan(null,true);
                pilihan = Sequel.cariIsi(
                        "select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?", Kd2.getText());
                resume.setNoRm(pilihan,
                        tbDokter.getValueAt(tbDokter.getSelectedRow(), 1).toString().replaceAll(pilihan + " ", ""));
                resume.setSize(internalFrame1.getWidth()-20,internalFrame1.getHeight()-20);
                resume.setLocationRelativeTo(internalFrame1);
                resume.setVisible(true);
                this.setCursor(Cursor.getDefaultCursor());
            }
        }
    }//GEN-LAST:event_ppRiwayatBtnPrintActionPerformed

    private void UploadPDFActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_UploadPDFActionPerformed
        // No.Rawat","Pasien","Petugas","Tgl.Periksa","Jam Periksa","Dokter
        // Perujuk","Penanggung Jawab
        FileName = "Radiologi_" + tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString().replaceAll("/", "") + "_"
                + tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString()
                + tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString().replaceAll(":", "");
        CreatePDF(FileName);
        String filePath = "tmpPDF/" + FileName;
        UploadPDF(FileName, "berkasrawat/pages/upload/");
        HapusPDF();
        ppBerkasDigitalBtnPrintActionPerformed(evt);
    }// GEN-LAST:event_UploadPDFActionPerformed

    private void btnDicomRouterActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_btnDicomRouterActionPerformed
        // RSPK: kirim massal ke DICOM Router untuk semua pemeriksaan di daftar (sesuai filter tanggal), seperti Kirim ORTHANC
        if (tabMode.getRowCount() == 0) {
            JOptionPane.showMessageDialog(null, "Maaf, tidak ada data pemeriksaan di daftar.");
            return;
        }
        final List<String[]> daftarPemeriksaan = new ArrayList<>();
        for (int r = 0; r < tabMode.getRowCount(); r++) {
            Object col0 = tabMode.getValueAt(r, 0), col3 = tabMode.getValueAt(r, 3), col4 = tabMode.getValueAt(r, 4);
            if (col0 != null && !col0.toString().trim().isEmpty() && !col0.toString().equals(">>")
                    && col3 != null && col4 != null && !col3.toString().trim().isEmpty() && !col4.toString().trim().isEmpty()) {
                daftarPemeriksaan.add(new String[]{col0.toString(), col3.toString(), col4.toString()});
                    }
                }
        if (daftarPemeriksaan.isEmpty()) {
            JOptionPane.showMessageDialog(null, "Tidak ada data pemeriksaan yang bisa dikirim.");
            return;
        }
        if (JOptionPane.showConfirmDialog(null,
                "Ditemukan " + daftarPemeriksaan.size() + " pemeriksaan di daftar.\n"
                + "Lanjut kirim semua study di Orthanc ke DICOM Router (SatuSehat)?",
                "Konfirmasi Kirim Semua ke DICOMROUTER", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        btnDicomRouter.setEnabled(false);
        new javax.swing.SwingWorker<String, Void>() {
                @Override
            protected String doInBackground() {
                int tanpaOrder = 0, belumDiOrthanc = 0, berhasil = 0, gagal = 0;
                String errorPertama = "";
                java.util.Set<String> sudahDikirim = new java.util.HashSet<>();
                ApiOrthanc api = new ApiOrthanc();
                for (String[] periksa : daftarPemeriksaan) {
                    try {
                        String norm = Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?", periksa[0]);
                        String noorder = "";
                        try (PreparedStatement psOrder = koneksi.prepareStatement("select permintaan_radiologi.noorder from permintaan_radiologi "
                                + "where permintaan_radiologi.no_rawat=? and permintaan_radiologi.tgl_hasil=? and permintaan_radiologi.jam_hasil=?")) {
                            psOrder.setString(1, periksa[0]);
                            psOrder.setString(2, periksa[1]);
                            psOrder.setString(3, periksa[2]);
                            try (ResultSet rsOrder = psOrder.executeQuery()) {
                                if (rsOrder.next()) {
                                    noorder = rsOrder.getString(1);
                                }
                            }
                        }
                        // ACSN format ServiceRequest SatuSehat (lihat acsnSatuSehat)
                        String accession = acsnSatuSehat(periksa[0], periksa[1], periksa[2]);
                        if (norm.equals("") || accession.equals("")) {
                            tanpaOrder++;
                            continue;
                        }
                        String tglStudy = periksa[1].replaceAll("-", "");
                        List<String> daftarStudy = api.cariStudyId(norm, tglStudy, accession);
                        if (daftarStudy.isEmpty() && !noorder.equals("")) {
                            // Study lama masih ber-ACSN noorder penuh: ganti dulu ke format SatuSehat
                            for (String lama : api.cariStudyId(norm, tglStudy, noorder)) {
                                String baru = api.UbahAccession(lama, accession);
                                if (!baru.equals("")) {
                                    daftarStudy.add(baru);
                    }
                }
                        }
                        if (daftarStudy.isEmpty()) {
                            belumDiOrthanc++;
                            continue;
                        }
                        for (String studyId : daftarStudy) {
                            if (!sudahDikirim.add(studyId)) {
                                continue;
                            }
                            try {
                                api.kirimKeModalityTanpaPesan(studyId);
                                berhasil++;
                            } catch (Exception e) {
                                gagal++;
                                System.out.println("Notifikasi Kirim DICOMROUTER [" + periksa[0] + "] : " + e.getMessage());
                                if (errorPertama.equals("")) {
                                    errorPertama = periksa[0] + " : " + e.getMessage();
                                }
                            }
                        }
                    } catch (Exception e) {
                        gagal++;
                        System.out.println("Notifikasi Kirim DICOMROUTER [" + periksa[0] + "] : " + e);
                        if (errorPertama.equals("")) {
                            errorPertama = periksa[0] + " : " + e.getMessage();
                        }
                    }
                }
                String pesan = "Selesai mengirim ke DICOMROUTER.\n"
                        + "Pemeriksaan di daftar          : " + daftarPemeriksaan.size() + "\n"
                        + "Dilewati (tanpa no. order)     : " + tanpaOrder + "\n"
                        + "Belum ada di Orthanc           : " + belumDiOrthanc + "\n"
                        + "Study berhasil dikirim         : " + berhasil + "\n"
                        + "Study gagal                    : " + gagal;
                if (!errorPertama.equals("")) {
                    pesan += "\n\nError pertama:\n" + (errorPertama.length() > 300 ? errorPertama.substring(0, 300) + "..." : errorPertama);
                }
                if (belumDiOrthanc > 0) {
                    pesan += "\n\nPemeriksaan yang belum ada di Orthanc: klik Kirim ORTHANC terlebih dahulu.";
                }
                return pesan;
            }

                @Override
            protected void done() {
                setCursor(Cursor.getDefaultCursor());
                btnDicomRouter.setEnabled(true);
                try {
                    JOptionPane.showMessageDialog(null, get());
                } catch (Exception e) {
                    JOptionPane.showMessageDialog(null, "Gagal kirim ke DICOMROUTER : " + e.getMessage());
                    }
                }
        }.execute();
    }//GEN-LAST:event_btnDicomRouterActionPerformed

    private void BtnWAPasienActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnWAPasienActionPerformed
        if (tbDokter.getSelectedRow() == -1) {
            JOptionPane.showMessageDialog(null, "Maaf, silahkan pilih data terlebih dahulu...!!!!");
            return;
        }

        String noRawat = NoRawatDicari.getText();
        String tgl = TglDicari.getText();
        String jam = JamDicari.getText();

        String noRM = Sequel.cariIsi(
                "select no_rkm_medis from reg_periksa where no_rawat=?",
                noRawat
        );

        String kdPj = Sequel.cariIsi(
                "select kd_pj from reg_periksa where no_rawat=?",
                noRawat
        );

        String namaPasien = Sequel.cariIsi(
                "select nm_pasien from pasien where no_rkm_medis=?",
                noRM
        );

        String caption
                = "*HASIL PEMERIKSAAN RADIOLOGI*\n\n"
                + "🏥 " + akses.getnamars() + "\n\n"
                + "Nama Pasien : " + namaPasien + "\n"
                + "Tanggal Periksa : " + tgl + "\n\n"
                + "Berikut hasil gambar radiologi Anda.";

        PreparedStatement ps = null;
        ResultSet rs = null;

        try {
            File tmpFolder = new File("tmpWA");

            if (!tmpFolder.exists()) {
                tmpFolder.mkdirs();
        }else {
                File[] oldFiles = tmpFolder.listFiles();

                if (oldFiles != null) {
                    for (File f : oldFiles) {
                        if (f.isFile()) {
                            f.delete();
                        }
                    }
                }
            }

            ps = koneksi.prepareStatement(
                    "select lokasi_gambar from gambar_radiologi "
                    + "where no_rawat=? and tgl_periksa=? and jam=? "
                    + "order by lokasi_gambar"
            );

            ps.setString(1, noRawat);
            ps.setString(2, tgl);
            ps.setString(3, jam);

            rs = ps.executeQuery();

            while (rs.next()) {
                String lokasi = rs.getString("lokasi_gambar");

                String url
                        = "http://" + koneksiDB.HOSTHYBRIDWEB() + ":"
                        + koneksiDB.PORTWEB() + "/"
                        + koneksiDB.HYBRIDWEB() + "/radiologi/"
                        + lokasi;

                File fileTmp = new File(tmpFolder, new File(lokasi).getName());

                try (InputStream in = new URL(url).openStream()) {
                    Files.copy(in, fileTmp.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }

            File[] files = tmpFolder.listFiles();

            if (files == null || files.length == 0) {
                JOptionPane.showMessageDialog(null, "Tidak ada gambar radiologi.");
                return;
            }

            int terkirim = 0;
            int gagal = 0;
            boolean first = true;

            for (File img : files) {
                try {
                    if (img == null || !img.exists() || img.length() == 0) {
                        gagal++;
                        continue;
                    }

                    String pesan = first ? caption : "";
                    first = false;

                    System.out.println("Kirim gambar WA pasien: "
                            + img.getName()
                            + " size="
                            + img.length());

                    boolean sukses = GoWAService.kirimGambar("", img, pesan, noRM, kdPj);

                    if (sukses) {
                        terkirim++;
            }else{
                        gagal++;
                        System.out.println("Gagal kirim gambar: " + img.getName());
                    }

                    Thread.sleep(5000);

                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    gagal++;
                    break;

                } catch (Exception ex) {
                    gagal++;
                    ex.printStackTrace();
                    System.out.println("Error kirim gambar "
                            + img.getName()
                            + " : "
                            + ex.getMessage());

                } finally {
                    try {
                        if (img != null && img.exists()) {
                            img.delete();
                        }
                    } catch (Exception ex) {
                        System.out.println("Gagal hapus file tmp: " + img.getName());
                    }
            }
        }

            JOptionPane.showMessageDialog(null,
                    "Selesai kirim gambar."
                    + "\nBerhasil : " + terkirim
                    + "\nGagal : " + gagal
                    + "\nTotal : " + files.length);

        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error : " + e.getMessage());

        } finally {
            try {
                if (rs != null) {
                    rs.close();
                }
            } catch (Exception e) {
            }

            try {
                if (ps != null) {
                    ps.close();
                }
            } catch (Exception e) {
            }

            GoWAService.resetNoHPTerakhir();
        }
    }//GEN-LAST:event_BtnWAPasienActionPerformed

    private void BtnWAPTActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_BtnWAPTActionPerformed
        if (tbDokter.getSelectedRow() == -1) {
            JOptionPane.showMessageDialog(null, "Pilih data dulu!");
            return;
        }

        String noRawatDipilih = NoRawatDicari.getText();
        String tanggalDipilih = TglDicari.getText();

        if (noRawatDipilih == null || noRawatDipilih.trim().equals("")) {
            JOptionPane.showMessageDialog(null, "No. Rawat tidak ditemukan!");
            return;
        }

        if (tanggalDipilih == null || tanggalDipilih.trim().equals("")) {
            JOptionPane.showMessageDialog(null, "Tanggal pemeriksaan tidak ditemukan!");
            return;
        }

        String kdPj = Sequel.cariIsi(
                "SELECT kd_pj FROM reg_periksa WHERE no_rawat=?",
                noRawatDipilih
        );

        if (kdPj == null || kdPj.trim().equals("")) {
            JOptionPane.showMessageDialog(null, "Penjamin tidak ditemukan!");
            return;
        }

        String namaPerusahaan = Sequel.cariIsi(
                "SELECT IFNULL(png_jawab,'') FROM penjab WHERE kd_pj=?",
                kdPj
        );

        // =====================================================
        // HITUNG JUMLAH PASIEN SESUAI PJ + TANGGAL
        // =====================================================
        int jumlahPasienPJ = 0;

        PreparedStatement psCount = null;
        ResultSet rsCount = null;

        try {
            psCount = koneksi.prepareStatement(
                    "SELECT COUNT(*) AS total FROM ( "
                    + "SELECT gr.no_rawat, gr.tgl_periksa, gr.jam "
                    + "FROM gambar_radiologi gr "
                    + "INNER JOIN reg_periksa rp ON gr.no_rawat = rp.no_rawat "
                    + "WHERE rp.kd_pj = ? "
                    + "AND gr.tgl_periksa = ? "
                    + "GROUP BY gr.no_rawat, gr.tgl_periksa, gr.jam "
                    + ") x"
            );

            psCount.setString(1, kdPj);
            psCount.setString(2, tanggalDipilih);

            rsCount = psCount.executeQuery();

            if (rsCount.next()) {
                jumlahPasienPJ = rsCount.getInt("total");
            }

        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error hitung pasien : " + e.getMessage());
            return;

        } finally {
            try {
                if (rsCount != null) {
                    rsCount.close();
                }
            } catch (Exception e) {
            }

            try {
                if (psCount != null) {
                    psCount.close();
                }
            } catch (Exception e) {
            }
        }

        if (jumlahPasienPJ == 0) {
            JOptionPane.showMessageDialog(null,
                    "Tidak ada pasien radiologi untuk:"
                    + "\nPerusahaan : " + namaPerusahaan
                    + "\nKode PJ : " + kdPj
                    + "\nTanggal : " + tanggalDipilih);
            return;
        }

        int konfirmasi = JOptionPane.showConfirmDialog(
                null,
                "Ditemukan " + jumlahPasienPJ + " pasien radiologi."
                + "\nPerusahaan : " + namaPerusahaan
                + "\nKode PJ : " + kdPj
                + "\nTanggal : " + tanggalDipilih
                + "\n\nLanjut kirim WhatsApp secara grup ke perusahaan?",
                "Konfirmasi Kirim WA Perusahaan",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );

        if (konfirmasi != JOptionPane.YES_OPTION) {
            return;
        }

        PreparedStatement psGroup = null;
        ResultSet rsGroup = null;

        int totalPasien = 0;
        int totalGambar = 0;
        int totalGagalKirim = 0;
        int totalGagalDownload = 0;
        int nomorUrutPasien = 0;

        try {
            // =====================================================
            // GROUP PASIEN BERDASARKAN PJ + TANGGAL
            // =====================================================
            psGroup = koneksi.prepareStatement(
                    "SELECT gr.no_rawat, gr.tgl_periksa, gr.jam, "
                    + "rp.no_rkm_medis, ps.nm_pasien "
                    + "FROM gambar_radiologi gr "
                    + "INNER JOIN reg_periksa rp ON gr.no_rawat = rp.no_rawat "
                    + "INNER JOIN pasien ps ON rp.no_rkm_medis = ps.no_rkm_medis "
                    + "WHERE rp.kd_pj = ? "
                    + "AND gr.tgl_periksa = ? "
                    + "GROUP BY gr.no_rawat, gr.tgl_periksa, gr.jam, "
                    + "rp.no_rkm_medis, ps.nm_pasien "
                    + "ORDER BY ps.nm_pasien, gr.tgl_periksa, gr.jam"
            );

            psGroup.setString(1, kdPj);
            psGroup.setString(2, tanggalDipilih);

            rsGroup = psGroup.executeQuery();

            while (rsGroup.next()) {
                nomorUrutPasien++;

                String noRawat = rsGroup.getString("no_rawat");
                String tgl = rsGroup.getString("tgl_periksa");
                String jam = rsGroup.getString("jam");
                String noRM = rsGroup.getString("no_rkm_medis");
                String namaPasien = rsGroup.getString("nm_pasien");

                File tmpFolder = new File(
                        "tmpWA_perusahaan/"
                        + noRawat.replace("/", "_")
                        + "_"
                        + tgl.replace("-", "")
                        + "_"
                        + jam.replace(":", "")
                );

                if (!tmpFolder.exists()) {
                    tmpFolder.mkdirs();
        }else {
                    File[] oldFiles = tmpFolder.listFiles();

                    if (oldFiles != null) {
                        for (File f : oldFiles) {
                            if (f.isFile()) {
                                f.delete();
                            }
                        }
                    }
                }

                PreparedStatement psGambar = null;
                ResultSet rsGambar = null;

                try {
                    psGambar = koneksi.prepareStatement(
                            "SELECT lokasi_gambar FROM gambar_radiologi "
                            + "WHERE no_rawat = ? "
                            + "AND tgl_periksa = ? "
                            + "AND jam = ? "
                            + "ORDER BY lokasi_gambar"
                    );

                    psGambar.setString(1, noRawat);
                    psGambar.setString(2, tgl);
                    psGambar.setString(3, jam);

                    rsGambar = psGambar.executeQuery();

                    while (rsGambar.next()) {
                        String lokasi = rsGambar.getString("lokasi_gambar");
                        String url = buildUrlGambarRadiologi(lokasi);

                        File fileTmp = new File(
                                tmpFolder,
                                new File(lokasi.replace("\\", "/")).getName()
                        );

                        System.out.println("Download gambar radiologi:");
                        System.out.println("Pasien    : " + namaPasien);
                        System.out.println("Lokasi DB : " + lokasi);
                        System.out.println("URL       : " + url);
                        System.out.println("Simpan ke : " + fileTmp.getAbsolutePath());

                        try (InputStream in = new URL(url).openStream()) {
                            Files.copy(
                                    in,
                                    fileTmp.toPath(),
                                    StandardCopyOption.REPLACE_EXISTING
                            );
                        } catch (Exception exDownload) {
                            totalGagalDownload++;
                            System.out.println("Gagal download gambar: " + url);
                            exDownload.printStackTrace();
                        }
                    }

                } finally {
                    try {
                        if (rsGambar != null) {
                            rsGambar.close();
                    }
                } catch (Exception e) {
                }

                    try {
                        if (psGambar != null) {
                            psGambar.close();
                        }
                    } catch (Exception e) {
                    }
                }

                File[] files = tmpFolder.listFiles();

                if (files == null || files.length == 0) {
                    System.out.println("Tidak ada gambar valid untuk pasien: " + namaPasien);
                    continue;
                }

                // =====================================================
                // CAPTION GRUP PER PASIEN
                // Caption hanya muncul pada gambar pertama pasien.
                // Gambar kedua dan seterusnya dikirim tanpa caption.
                // =====================================================
                String captionPasien;

                if (nomorUrutPasien == 1) {
                    captionPasien
                            = "*HASIL RADIOLOGI PASIEN:" + namaPerusahaan + "\n\n"
                            + "Kode PJ : " + kdPj + "\n"
                            + "Tanggal : " + tanggalDipilih + "\n"
                            + "Jumlah Pasien : " + jumlahPasienPJ + "\n\n"
                            + nomorUrutPasien + ". " + namaPasien + "\n"
                            + "No. RM : " + noRM + "\n"
                            + "No. Rawat : " + noRawat + "\n"
                            + "Jam : " + jam + "\n"
                            + "Jumlah Gambar : " + files.length;
                } else {
                    captionPasien
                            = nomorUrutPasien + ". " + namaPasien + "\n"
                            + "No. RM : " + noRM + "\n"
                            + "No. Rawat : " + noRawat + "\n"
                            + "Tanggal : " + tgl + "\n"
                            + "Jam : " + jam + "\n"
                            + "Jumlah Gambar : " + files.length;
                }

                boolean firstImagePasien = true;
                boolean adaTerkirimPasienIni = false;
                int nomorGambar = 0;

                for (File img : files) {
                    try {
                        if (img == null || !img.exists() || img.length() == 0) {
                            totalGagalKirim++;
                            continue;
                        }

                        nomorGambar++;

                        String pesan;

                        if (firstImagePasien) {
                            pesan = captionPasien + "\n\nGambar " + nomorGambar + " dari " + files.length;
            }else{
                            pesan = "Gambar " + nomorGambar + " dari " + files.length
                                    + "\n" + nomorUrutPasien + ". " + namaPasien;
                        }

                        firstImagePasien = false;

                        System.out.println("Kirim gambar WA perusahaan:");
                        System.out.println("Pasien : " + namaPasien);
                        System.out.println("File   : " + img.getName());
                        System.out.println("Size   : " + img.length());
                        System.out.println("Caption: " + pesan);

                        boolean sukses = GoWAService.kirimGambar("", img, pesan, noRM, kdPj);

                        if (sukses) {
                            totalGambar++;
                            adaTerkirimPasienIni = true;
                        } else {
                            totalGagalKirim++;
                            System.out.println("Gagal kirim gambar: " + img.getName());
                        }

                        Thread.sleep(5000);

                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        totalGagalKirim++;
                        break;

                    } catch (Exception ex) {
                        totalGagalKirim++;
                        ex.printStackTrace();
                        System.out.println("Error kirim gambar "
                                + img.getName()
                                + " : "
                                + ex.getMessage());

                    } finally {
                        try {
                            if (img != null && img.exists()) {
                                img.delete();
            }
                        } catch (Exception ex) {
                            System.out.println("Gagal hapus file tmp: " + img.getName());
                        }
                    }
                }

                if (adaTerkirimPasienIni) {
                    totalPasien++;
        }
            }

            JOptionPane.showMessageDialog(null,
                    "Selesai kirim grup radiologi ke perusahaan"
                    + "\nPerusahaan : " + namaPerusahaan
                    + "\nKode PJ : " + kdPj
                    + "\nTanggal : " + tanggalDipilih
                    + "\n\nJumlah pasien ditemukan : " + jumlahPasienPJ
                    + "\nTotal pasien terkirim : " + totalPasien
                    + "\nTotal gambar berhasil : " + totalGambar
                    + "\nTotal gagal kirim : " + totalGagalKirim
                    + "\nTotal gagal download : " + totalGagalDownload);

        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error : " + e.getMessage());

        } finally {
            try {
                if (rsGroup != null) {
                    rsGroup.close();
                }
            } catch (Exception e) {
            }

            try {
                if (psGroup != null) {
                    psGroup.close();
                }
            } catch (Exception e) {
            }

            GoWAService.resetNoHPTerakhir();
        }
    }//GEN-LAST:event_BtnWAPTActionPerformed

    /**
    * @param args the command line arguments
    */
    public static void main(String args[]) {
        java.awt.EventQueue.invokeLater(() -> {
            DlgCariPeriksaRadiologi dialog = new DlgCariPeriksaRadiologi(new javax.swing.JFrame(), true);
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
    private widget.TextBox Alamat;
    private widget.Button BtnAll;
    private widget.Button BtnBukaURL;
    private widget.Button BtnCari;
    private widget.Button BtnCloseIn4;
    private widget.Button BtnGenerateAI;
    private widget.Button BtnClosePhrase;
    private widget.Button BtnCloseUrl;
    private widget.Button BtnDownloadBukaFile;
    private widget.Button BtnDownloadFile;
    private widget.Button BtnHapus;
    private widget.Button BtnKeluar;
    private widget.Button BtnKirimOrthanc;
    private widget.Button BtnPrint;
    private widget.Button BtnPrint1;
    private widget.Button BtnRefreshPhoto;
    private widget.Button BtnSimpan;
    private widget.Button BtnSimpan4;
    private widget.Button BtnWAPT;
    private widget.Button BtnWAPasien;
    private widget.Button BtnSimpanTandaTangan;
    private widget.CekBox ChkAccor;
    private widget.PanelBiasa FormHasilRadiologi;
    private widget.panelisi FormInput;
    private widget.PanelBiasa FormOrthan;
    private widget.PanelBiasa FormPass2;
    private widget.PanelBiasa FormPhoto;
    private widget.TextArea HasilPeriksa;
    private widget.Label JamDicari;
    private widget.TextBox Jk;
    private widget.TextBox Kd2;
    private widget.TextBox KdPtgUbah;
    private widget.TextBox KodePerujuk;
    private widget.TextBox KodePj;
    private widget.editorpane LoadHTML;
    private widget.MenuItem MnCetakNota;
    private widget.MenuItem MnUbahDokterPetugas;
    private widget.TextBox NmDokterPj;
    private widget.TextBox NmPerujuk;
    private widget.TextBox NmPtgUbah;
    private widget.TextBox NoRM;
    private widget.TextBox NoRawat;
    private widget.Label NoRawatDicari;
    private widget.PanelBiasa PanelAccor;
    private widget.panelisi PanelDataDicari;
    private widget.Label PasienDicari;
    private widget.TextBox Penjab;
    private widget.TextBox Petugas;
    private widget.PasswordBox Phrase;
    private widget.ScrollPane Scroll3;
    private widget.ScrollPane Scroll4;
    private widget.ScrollPane Scroll5;
    private widget.TextBox TCari;
    private widget.TabPane TabData;
    private widget.Tanggal Tgl1;
    private widget.Tanggal Tgl2;
    private widget.Label TglDicari;
    private widget.TextBox URLSertisign;
    private widget.TextBox Umur;
    private widget.MenuItem UploadPDF;
    private javax.swing.JDialog WindowGantiDokterParamedis;
    private javax.swing.JDialog WindowPhrase;
    private javax.swing.JDialog WindowURLSertisign;
    private widget.Button btnAmbilPhoto;
    private widget.Button btnAmbilPhoto1;
    private widget.Button btnDicom;
    private widget.Button btnDicomRouter;
    private widget.Button btnDokter;
    private widget.Button btnDokterPj;
    private widget.Button btnPasien;
    private widget.Button btnPetugas;
    private widget.Button btnPetugas1;
    private widget.InternalFrame internalFrame1;
    private widget.InternalFrame internalFrame5;
    private widget.InternalFrame internalFrame8;
    private widget.InternalFrame internalFrame9;
    private widget.Label jLabel12;
    private widget.Label jLabel43;
    private widget.Label jLabel44;
    private widget.Label jLabel45;
    private widget.Label jLabel46;
    private widget.Label jLabel7;
    private widget.Label jLabel9;
    private widget.PopupMenu jPopupMenu1;
    private widget.TextBox kdmem;
    private widget.TextBox kdptg;
    private widget.Label label10;
    private widget.Label label11;
    private widget.Label label13;
    private widget.Label label15;
    private widget.Label label16;
    private widget.Label label17;
    private widget.Label label18;
    private widget.Label label19;
    private widget.Label label20;
    private widget.Label label9;
    private widget.TextBox nmmem;
    private widget.TextBox nmptg;
    private widget.panelisi panelGlass6;
    private widget.panelisi panelGlass7;
    private widget.panelisi panelisi1;
    private widget.panelisi panelisi3;
    private widget.panelisi panelisi5;
    private widget.panelisi panelisi6;
    private widget.MenuItem ppBerkasDigital;
    private widget.MenuItem ppRiwayat;
    private widget.ScrollPane scrollPane1;
    private widget.Table tbDokter;
    private widget.Table tbListDicom;
    // End of variables declaration//GEN-END:variables

    private void tampil() {
        try {
            Valid.tabelKosong(tabMode);
            if (NoRawat.getText().equals("") && kdmem.getText().equals("") && kdptg.getText().equals("")
                    && TCari.getText().equals("")) {
                ps=koneksi.prepareStatement(
                        "select periksa_radiologi.no_rawat,reg_periksa.no_rkm_medis,pasien.nm_pasien,petugas.nama,periksa_radiologi.tgl_periksa,"
                        + "periksa_radiologi.jam,periksa_radiologi.dokter_perujuk,periksa_radiologi.kd_dokter,penjab.png_jawab,dokter.nm_dokter "
                        + "from periksa_radiologi inner join reg_periksa on periksa_radiologi.no_rawat=reg_periksa.no_rawat "
                        + "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis "
                        + "inner join petugas on periksa_radiologi.nip=petugas.nip "
                        + "inner join penjab on reg_periksa.kd_pj=penjab.kd_pj "
                        + "inner join dokter on periksa_radiologi.kd_dokter=dokter.kd_dokter where "
                        + "periksa_radiologi.tgl_periksa between ? and ? group by concat(periksa_radiologi.no_rawat,periksa_radiologi.tgl_periksa,periksa_radiologi.jam) "
                        + "order by periksa_radiologi.tgl_periksa desc,periksa_radiologi.jam desc");
            }else{
                ps=koneksi.prepareStatement(
                        "select periksa_radiologi.no_rawat,reg_periksa.no_rkm_medis,pasien.nm_pasien,petugas.nama,periksa_radiologi.tgl_periksa,"
                        + "periksa_radiologi.jam,periksa_radiologi.dokter_perujuk,periksa_radiologi.kd_dokter,penjab.png_jawab,dokter.nm_dokter "
                        + "from periksa_radiologi inner join reg_periksa on periksa_radiologi.no_rawat=reg_periksa.no_rawat "
                        + "inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis "
                        + "inner join petugas on periksa_radiologi.nip=petugas.nip "
                        + "inner join penjab on reg_periksa.kd_pj=penjab.kd_pj "
                        + "inner join dokter on periksa_radiologi.kd_dokter=dokter.kd_dokter where "
                        + "periksa_radiologi.tgl_periksa between ? and ? and periksa_radiologi.no_rawat like ? and reg_periksa.no_rkm_medis like ? "
                        + "and petugas.nip like ? and (pasien.nm_pasien like ? or petugas.nama like ? or reg_periksa.no_rkm_medis like ? or penjab.png_jawab like ? ) "
                        + "group by concat(periksa_radiologi.no_rawat,periksa_radiologi.tgl_periksa,periksa_radiologi.jam) "
                        + "order by periksa_radiologi.tgl_periksa desc,periksa_radiologi.jam desc");
            }

            try {
                if (NoRawat.getText().equals("") && kdmem.getText().equals("") && kdptg.getText().equals("")
                        && TCari.getText().equals("")) {
                    ps.setString(1,Valid.SetTgl(Tgl1.getSelectedItem()+""));
                    ps.setString(2,Valid.SetTgl(Tgl2.getSelectedItem()+""));
                }else{
                    ps.setString(1,Valid.SetTgl(Tgl1.getSelectedItem()+""));
                    ps.setString(2,Valid.SetTgl(Tgl2.getSelectedItem()+""));
                    ps.setString(3, "%" + NoRawat.getText() + "%");
                    ps.setString(4, "%" + kdmem.getText() + "%");
                    ps.setString(5, "%" + kdptg.getText() + "%");
                    ps.setString(6, "%" + TCari.getText().trim() + "%");
                    ps.setString(7, "%" + TCari.getText().trim() + "%");
                    ps.setString(8, "%" + TCari.getText().trim() + "%");
                    ps.setString(9, "%" + TCari.getText().trim() + "%");
                }

                rs=ps.executeQuery();
                ttl=0;
                while(rs.next()){
                    kamar = Sequel
                            .cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"
                                    + rs.getString("no_rawat") + "' order by kamar_inap.tgl_masuk desc limit 1");
                    if(!kamar.equals("")){
                        namakamar = kamar + ", " + Sequel.cariIsi(
                                "select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "
                                + " where kamar.kd_kamar='" + kamar + "' ");
                        kamar="Kamar";
                    }else if(kamar.equals("")){
                        kamar="Poli";
                        namakamar = Sequel.cariIsi(
                                "select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "
                                + "where reg_periksa.no_rawat='" + rs.getString("no_rawat") + "'");
                    }
                    tabMode.addRow(new Object[]{
                        rs.getString("no_rawat"),
                        rs.getString("no_rkm_medis") + " " + rs.getString("nm_pasien") + " (" + kamar + " : "
                        + namakamar + ")",
                        rs.getString("nama"),
                        rs.getString("tgl_periksa"), rs.getString("jam"),
                        dokter.tampil3(rs.getString("dokter_perujuk")), rs.getString("nm_dokter")
                    });
                    tabMode.addRow(new Object[]{"", "Proyeksi & Dosis Radiasi", "Kode Periksa", "Nama Pemeriksaan",
                        "Biaya", "Cara Bayar : " + rs.getString("png_jawab"), ""});
                    ps2=koneksi.prepareStatement(
                            "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya,"
                            + "concat("
                            + "if(periksa_radiologi.proyeksi<>'',concat('Proyeksi : ',periksa_radiologi.proyeksi,', '),''),"
                            + "if(periksa_radiologi.kV<>'',concat('kV : ',periksa_radiologi.kV,', '),''),"
                            + "if(periksa_radiologi.mAS<>'',concat('mAS : ',periksa_radiologi.mAS,', '),''),"
                            + "if(periksa_radiologi.FFD<>'',concat('FFD : ',periksa_radiologi.FFD,', '),''),"
                            + "if(periksa_radiologi.BSF<>'',concat('BSF : ',periksa_radiologi.BSF,', '),''),"
                            + "if(periksa_radiologi.inak<>'',concat('Inak : ',periksa_radiologi.inak,', '),''),"
                            + "if(periksa_radiologi.jml_penyinaran<>'',concat('Jml Penyinaran : ',periksa_radiologi.jml_penyinaran,', '),''),"
                            + "if(periksa_radiologi.dosis<>'',concat('Dosis Radiasi : ',periksa_radiologi.dosis),'')) as proyeksi from periksa_radiologi "
                            + "inner join jns_perawatan_radiologi on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "
                            + "and periksa_radiologi.jam=?");
                    try {
                        ps2.setString(1,rs.getString("no_rawat"));
                        ps2.setString(2,rs.getString("tgl_periksa"));
                        ps2.setString(3,rs.getString("jam"));
                        rs2=ps2.executeQuery();
                        while(rs2.next()){
                            ttl=ttl+rs2.getDouble("biaya");
                            tabMode.addRow(new Object[]{"", rs2.getString("proyeksi"), rs2.getString("kd_jenis_prw"),
                                rs2.getString("nm_perawatan"), Valid.SetAngka(rs2.getDouble("biaya")), "", ""});
                        }
                    } catch (Exception e) {
                        System.out.println("simrskhanza.DlgCariPeriksaRadiologi.tampil() ps2 : "+e);
                    } finally{
                        if(rs2!=null){
                            rs2.close();
                        }
                        if(ps2!=null){
                            ps2.close();
                        }
                    }

                    ps3=koneksi.prepareStatement(
                            "select beri_bhp_radiologi.kode_brng,ipsrsbarang.nama_brng,beri_bhp_radiologi.kode_sat,beri_bhp_radiologi.jumlah, "
                            + "beri_bhp_radiologi.total from beri_bhp_radiologi inner join ipsrsbarang on ipsrsbarang.kode_brng=beri_bhp_radiologi.kode_brng "
                            + "where beri_bhp_radiologi.no_rawat=? and beri_bhp_radiologi.tgl_periksa=? and beri_bhp_radiologi.jam=?");
                    try {
                        ps3.setString(1,rs.getString("no_rawat"));
                        ps3.setString(2,rs.getString("tgl_periksa"));
                        ps3.setString(3,rs.getString("jam"));
                        rs3=ps3.executeQuery();
                        rs3.last();
                        if(rs3.getRow()>0){
                            tabMode.addRow(new Object[]{"","","Kode BHP","Nama BHP","Satuan","Jumlah",""});
                            rs3.beforeFirst();
                            while(rs3.next()){
                                tabMode.addRow(
                                        new Object[]{"", "", rs3.getString("kode_brng"), rs3.getString("nama_brng"),
                                            rs3.getString("kode_sat"), rs3.getString("jumlah"), ""});
                            }
                        }
                    } catch (Exception e) {
                        System.out.println("Notif ps3 : "+e);
                    } finally{
                        if(rs3!=null){
                            rs3.close();
                        }
                        if(ps3!=null){
                            ps3.close();
                        }
                    }
                }
            } catch (Exception e) {
                System.out.println("simrskhanza.DlgCariPeriksaRadiologi.tampil() PS : "+e);
            } finally{
                if(rs!=null){
                    rs.close();
                }
                if(ps!=null){
                    ps.close();
                }
            }
            if(ttl>0){
                tabMode.addRow(new Object[]{">>","Total : "+Valid.SetAngka(ttl),"","","","",""});
            }

        } catch (Exception ex) {
            System.out.println(ex);
        }

    }

    public void SetNoRw(String norw){
        NoRawat.setText(norw);
        tampil();
        Sequel.cariIsi("select reg_periksa.tgl_registrasi from reg_periksa where reg_periksa.no_rawat='" + norw + "'",
                Tgl1);
        tampil();
    }

    private void getData() {
        Kd2.setText("");
        if(tbDokter.getSelectedRow()!= -1){
            Kd2.setText(tbDokter.getValueAt(tbDokter.getSelectedRow(),0).toString());
            Petugas.setText(tbDokter.getValueAt(tbDokter.getSelectedRow(),6).toString());
        }
    }

    public void isCek(){
        MnCetakNota.setEnabled(akses.getperiksa_radiologi());
        BtnHapus.setEnabled(akses.getperiksa_radiologi());
        MnUbahDokterPetugas.setEnabled(akses.getperiksa_radiologi());
        btnAmbilPhoto.setEnabled(akses.getperiksa_radiologi());
        BtnSimpan.setEnabled(akses.getperiksa_radiologi());
        BtnPrint.setEnabled(akses.getperiksa_radiologi());
        ppRiwayat.setEnabled(akses.getresume_pasien());
        ppBerkasDigital.setEnabled(akses.getberkas_digital_perawatan());
    }

    public void setPasien(String pasien){
        NoRawat.setText(pasien);
    }

    /** Tampilkan pemeriksaan satu no.rawat mulai tanggal tgl (dari notifikasi hasil). Panggil setelah setVisible. */
    public void tampilHasil(String pasien, java.util.Date tgl) {
        NoRawat.setText(pasien);
        Tgl1.setDate(tgl);
        tampil();
    }

    private void panggilMedis() {
        try {
            ps5 = koneksi.prepareStatement(
                    "select periksa_radiologi.nip,petugas.nama,periksa_radiologi.dokter_perujuk,"
                    + "periksa_radiologi.kd_dokter,dokter.nm_dokter from periksa_radiologi "
                    + "inner join petugas on periksa_radiologi.nip=petugas.nip "
                    + "inner join dokter on periksa_radiologi.kd_dokter=dokter.kd_dokter "
                    + "where periksa_radiologi.no_rawat=? "
                    + "and periksa_radiologi.tgl_periksa=? and periksa_radiologi.jam=?");
            try {
                ps5.setString(1, tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString());
                ps5.setString(2, tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString());
                ps5.setString(3, tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString());
                rs5 = ps5.executeQuery();
                if (rs5.next()) {
                    KodePerujuk.setText(rs5.getString("dokter_perujuk"));
                    NmPerujuk.setText(dokter.tampil3(rs5.getString("dokter_perujuk")));
                    KodePj.setText(rs5.getString("kd_dokter"));
                    NmDokterPj.setText(rs5.getString("nm_dokter"));
                    KdPtgUbah.setText(rs5.getString("nip"));
                    NmPtgUbah.setText(rs5.getString("nama"));
                    WindowGantiDokterParamedis.setSize(600, 130);
                    WindowGantiDokterParamedis.setLocationRelativeTo(internalFrame1);
                    WindowGantiDokterParamedis.setVisible(true);
                }
            } catch (Exception e) {
                System.out.println("Notif : " + e);
            } finally {
                if (rs5 != null) {
                    rs5.close();
                }
                if (ps5 != null) {
                    ps5.close();
                }
            }
        } catch (Exception e) {
            System.out.println("Notif : " + e);
        }
    }

    // RSPK: peringatan bila foto / hasil bacaan radiologi belum ada (sekali per pemeriksaan per buka form)
    private final java.util.Set<String> sudahDiperingatkan = new java.util.HashSet<>();

    private void peringatanHasilRadiologi() {
        int r = tbDokter.getSelectedRow();
        if (r < 0) {
            return;
        }
        // baris rincian (kolom 0 kosong) ikut pemeriksaan di atasnya
        while (r > 0 && tbDokter.getValueAt(r, 0).toString().equals("")) {
            r--;
        }
        String norawat = tbDokter.getValueAt(r, 0).toString();
        String tgl = tbDokter.getValueAt(r, 3).toString();
        String jam = tbDokter.getValueAt(r, 4).toString();
        if (norawat.equals("") || norawat.equals(">>") || !tgl.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return;
        }
        String kunci = norawat + "|" + tgl + "|" + jam;
        if (!sudahDiperingatkan.add(kunci)) {
            return;
        }
        int foto = 0, hasil = 0;
        try (PreparedStatement pscek = koneksi.prepareStatement(
                "select (select count(*) from gambar_radiologi where no_rawat=? and tgl_periksa=? and jam=?),"
                + "(select count(*) from hasil_radiologi where no_rawat=? and tgl_periksa=? and jam=? and trim(hasil)<>'')")) {
            for (int k = 0; k < 2; k++) {
                pscek.setString(k * 3 + 1, norawat);
                pscek.setString(k * 3 + 2, tgl);
                pscek.setString(k * 3 + 3, jam);
            }
            try (ResultSet rscek = pscek.executeQuery()) {
                if (rscek.next()) {
                    foto = rscek.getInt(1);
                    hasil = rscek.getInt(2);
                }
            }
        } catch (Exception e) {
            System.out.println("Notif cek hasil radiologi : " + e);
            return;
        }
        if (foto > 0 && hasil > 0) {
            return;
        }
        // nama pemeriksaan (tanpa kode) dari baris rincian, berhenti di daftar BHP / pemeriksaan berikutnya
        StringBuilder namaPeriksa = new StringBuilder();
        for (int b = r + 1; b < tbDokter.getRowCount(); b++) {
            String k0 = tbDokter.getValueAt(b, 0).toString();
            String k2 = tbDokter.getValueAt(b, 2).toString();
            if (!k0.equals("") || k2.equals("Kode BHP")) {
                break;
            }
            String k3 = tbDokter.getValueAt(b, 3).toString().trim();
            if (!k2.equals("Kode Periksa") && !k3.equals("")) {
                namaPeriksa.append(namaPeriksa.length() > 0 ? ", " : "").append(k3);
            }
        }
        StringBuilder pesan = new StringBuilder("Pasien : " + tbDokter.getValueAt(r, 1).toString() + "\n"
                + "No.Rawat : " + norawat + ", tanggal " + tgl + " " + jam + "\n"
                + (namaPeriksa.length() > 0 ? "Pemeriksaan : " + namaPeriksa + "\n" : "") + "\n");
        if (foto == 0) {
            pesan.append("- Foto/gambar radiologi belum ada\n");
        }
        if (hasil == 0) {
            pesan.append("- Hasil bacaan radiologi belum diisi\n");
        }
        JOptionPane.showMessageDialog(null, pesan.toString(), "Hasil Radiologi Belum Lengkap", JOptionPane.WARNING_MESSAGE);
    }

    private void isPhoto(){
        if(ChkAccor.isSelected()==true){
            PanelDataDicari.setVisible(true);
            ChkAccor.setVisible(false);
            PanelAccor.setPreferredSize(new Dimension(internalFrame1.getWidth()-300,HEIGHT));
            TabData.setVisible(true);
            ChkAccor.setVisible(true);
        }else if(ChkAccor.isSelected()==false){
            ChkAccor.setVisible(false);
            PanelAccor.setPreferredSize(new Dimension(15,HEIGHT));
            TabData.setVisible(false);
            PanelDataDicari.setVisible(false);
            ChkAccor.setVisible(true);
        }
    }

    private void panggilPhoto() {
        if(TabData.isVisible()==true){
            if(tbDokter.getSelectedRow()!= -1){
                if((!Kd2.getText().equals(""))&&(!Petugas.getText().equals(""))){
                    String noRawat = tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString();
                    NoRawatDicari.setText(noRawat);
                     PasienDicari.setText(tbDokter.getValueAt(tbDokter.getSelectedRow(),1).toString());
                     TglDicari.setText(tbDokter.getValueAt(tbDokter.getSelectedRow(),3).toString());
                     JamDicari.setText(tbDokter.getValueAt(tbDokter.getSelectedRow(),4).toString());

                     try {
                        ps = koneksi.prepareStatement(
                                "SELECT lokasi_gambar FROM gambar_radiologi WHERE no_rawat=?");
                        ps.setString(1, noRawat);
                            rs=ps.executeQuery();

                        List<String> listGambar = new ArrayList<>();
                            while(rs.next()){
                            String lokasiGambar = rs.getString("lokasi_gambar");
                            if (!lokasiGambar.toLowerCase().startsWith("radiologi/")) {
                                lokasiGambar = "radiologi/" + lokasiGambar;
                            }
                            listGambar.add("http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB()
                                    + "/" + koneksiDB.HYBRIDWEB() + "/" + lokasiGambar);
                            }

                        htmlContent = new StringBuilder();
                        int jml = listGambar.size();
                        if (jml == 1) {
                            String urlGambar = listGambar.get(0);
                            htmlContent.append("<tr><td border='0' align='center'><a href='" + urlGambar + "'>"
                                    + "<img src='" + urlGambar + "' alt='photo' width='"
                                    + (internalFrame1.getWidth() - 370) + "' /></a></td></tr>");
                        } else if (jml > 1) {
                            for (int i = 0; i < jml; i++) {
                                String urlGambar = listGambar.get(i);
                                if (i % 2 == 0) {
                                    htmlContent.append("<tr>");
                                }
                                htmlContent.append("<td border='0' align='center'><a href='" + urlGambar + "'>"
                                        + "<img src='" + urlGambar + "' alt='photo' width='"
                                        + ((internalFrame1.getWidth() - 410) / 2) + "' /></a></td>");
                                if (i % 2 == 1 || i == jml - 1) {
                                    htmlContent.append("</tr>");
                                }
                            }
                        }

                            LoadHTML.setText(
                                "<html>"
                                + "<table width='100%' border='0' align='center' cellpadding='1px' cellspacing='1px' class='tbl_form'>"
                                + htmlContent.toString()
                                + "</table>"
                                + "</html>");
                            htmlContent=null;

                            if(rs!=null){
                                rs.close();
                            }
                            if(ps!=null){
                                ps.close();
                            }

                        try {
                            ps5 = koneksi.prepareStatement(
                                    "SELECT hasil FROM hasil_radiologi WHERE no_rawat=?");
                            ps5.setString(1, noRawat);
                            rs5=ps5.executeQuery();
                            if(rs5.next()){
                                HasilPeriksa.setText(rs5.getString("hasil"));
                            }else{
                                HasilPeriksa.setText("");
                            }
                        } catch (Exception e) {
                            System.out.println("Error hasil_radiologi: " + e.getMessage());
                        } finally{
                            if(rs5!=null){
                                rs5.close();
                            }
                            if(ps5!=null){
                                ps5.close();
                            }
                        }

                    } catch (Exception e) {
                        System.out.println("Error panggilPhoto: " + e.getMessage());
                        e.printStackTrace();
                    }
                }else{
                    NoRawatDicari.setText("");
                    PasienDicari.setText("");
                    TglDicari.setText("");
                    JamDicari.setText("");
                    LoadHTML.setText(
                            "<html><body><center><br><br><font face='Arial' size='2' color='#434343'></font></center></body></html>");
                    HasilPeriksa.setText("");
                }
            }
        }
    }

    private void tampilOrthanc() {
        loadURLDicom("");
        if(TabData.isVisible()==true){
            if(tbDokter.getSelectedRow()!= -1){
                if((!Kd2.getText().equals(""))&&(!Petugas.getText().equals(""))){
                     if(TabData.getSelectedIndex()==2){
                         try {
                             Valid.tabelKosong(tabModeDicom);
                             ApiOrthanc orthanc=new ApiOrthanc();
                            String tglPemeriksa = tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString()
                                    .replaceAll("-", "");
                            root = orthanc.AmbilSeries(Sequel.cariIsi(
                                    "select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=?",
                                    tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString()),
                                    tglPemeriksa, tglPemeriksa);
                             for(JsonNode list:root){
                                 for(JsonNode sublist:list.path("Series")){
                                      tabModeDicom.addRow(new Object[]{
                                        list.path("PatientMainDicomTags").path("PatientID").asText(),
                                        list.path("ID").asText(), sublist.asText()
                                      });
                                 }
                             }
                         } catch (Exception e) {
                             System.out.println("Notif : "+e);
                         }
                     }
                }
            }
        }
    }

    private void CreatePDF(String FileName) {
        if (Kd2.getText().equals("")) {
            JOptionPane.showMessageDialog(null, "Maaf, silahkan pilih data terlebih dahulu...!!!!");
        } else {
            this.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            pemeriksaan = "";
            try {
                ps2 = koneksi.prepareStatement(
                        "select jns_perawatan_radiologi.kd_jenis_prw,jns_perawatan_radiologi.nm_perawatan,periksa_radiologi.biaya,"
                        + "periksa_radiologi.kd_dokter,periksa_radiologi.nip,periksa_radiologi.proyeksi,periksa_radiologi.kV,periksa_radiologi.mAS,periksa_radiologi.FFD,"
                        + "periksa_radiologi.BSF,periksa_radiologi.inak,periksa_radiologi.jml_penyinaran,periksa_radiologi.dosis from periksa_radiologi inner join jns_perawatan_radiologi "
                        + "on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw where periksa_radiologi.no_rawat=? and periksa_radiologi.tgl_periksa=? "
                        + "and periksa_radiologi.jam=?");
                try {
                    ps2.setString(1, NoRawatDicari.getText());
                    ps2.setString(2, TglDicari.getText());
                    ps2.setString(3, JamDicari.getText());
                    rs2 = ps2.executeQuery();
                    while (rs2.next()) {
                        pemeriksaan = rs2.getString("nm_perawatan") + ", " + pemeriksaan;
                        kdpenjab = rs2.getString("kd_dokter");
                        kdpetugas = rs2.getString("nip");
                    }
                } catch (Exception e) {
                    System.out.println("simrskhanza.DlgCariPeriksaRadiologi.BtnPrint1ActionPerformed() ps2 : " + e);
                } finally {
                    if (rs2 != null) {
                        rs2.close();
                    }
                    if (ps2 != null) {
                        ps2.close();
                    }
                }

            } catch (Exception e) {
                System.out.println("Notifikasi Pemeriksaan : " + e);
            }
            Sequel.cariIsi("select reg_periksa.no_rkm_medis from reg_periksa where reg_periksa.no_rawat=? ", NoRM,
                    Kd2.getText());
            Sequel.cariIsi("select pasien.jk from pasien where pasien.no_rkm_medis=? ", Jk, NoRM.getText());
            Sequel.cariIsi("select pasien.umur from pasien where pasien.no_rkm_medis=?", Umur, NoRM.getText());
            Sequel.cariIsi(
                    "select concat(pasien.alamat,', ',kelurahan.nm_kel,', ',kecamatan.nm_kec,', ',kabupaten.nm_kab) as alamat from pasien inner join kelurahan inner join kecamatan inner join kabupaten on pasien.kd_kel=kelurahan.kd_kel and pasien.kd_kec=kecamatan.kd_kec and pasien.kd_kab=kabupaten.kd_kab where no_rkm_medis=? ",
                    Alamat, NoRM.getText());

            kamar = Sequel.cariIsi("select ifnull(kamar_inap.kd_kamar,'') from kamar_inap where kamar_inap.no_rawat='"
                    + Kd2.getText() + "' order by kamar_inap.tgl_masuk desc limit 1");
            if (!kamar.equals("")) {
                namakamar = kamar + ", " + Sequel.cariIsi(
                        "select bangsal.nm_bangsal from bangsal inner join kamar on bangsal.kd_bangsal=kamar.kd_bangsal "
                        + " where kamar.kd_kamar='" + kamar + "' ");
                kamar = "Kamar";
            } else if (kamar.equals("")) {
                kamar = "Poli";
                namakamar = Sequel.cariIsi(
                        "select poliklinik.nm_poli from poliklinik inner join reg_periksa on poliklinik.kd_poli=reg_periksa.kd_poli "
                        + "where reg_periksa.no_rawat='" + Kd2.getText() + "'");
            }
            Map<String, Object> param = new HashMap<>();
            param.put("noperiksa", Kd2.getText());
            param.put("norm", NoRM.getText());
            param.put("namapasien",
                    Sequel.cariIsi("select pasien.nm_pasien from pasien where pasien.no_rkm_medis=? ", NoRM.getText()));
            param.put("jkel", Jk.getText());
            param.put("umur", Umur.getText());
            param.put("lahir",
                    Sequel.cariIsi(
                            "select DATE_FORMAT(pasien.tgl_lahir,'%d-%m-%Y') from pasien where pasien.no_rkm_medis=? ",
                            NoRM.getText()));
            param.put("pengirim", tbDokter.getValueAt(tbDokter.getSelectedRow(), 5).toString());
            param.put("tanggal", Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString()));
            param.put("penjab", tbDokter.getValueAt(tbDokter.getSelectedRow(), 6).toString());
            param.put("petugas", tbDokter.getValueAt(tbDokter.getSelectedRow(), 2).toString());
            param.put("alamat", Alamat.getText());
            param.put("kamar", kamar);
            param.put("namakamar", namakamar);
            param.put("pemeriksaan", pemeriksaan);
            param.put("jam", tbDokter.getValueAt(tbDokter.getSelectedRow(), 4).toString());
            param.put("namars", akses.getnamars());
            param.put("alamatrs", akses.getalamatrs());
            param.put("kotars", akses.getkabupatenrs());
            param.put("propinsirs", akses.getpropinsirs());
            param.put("kontakrs", akses.getkontakrs());
            param.put("emailrs", akses.getemailrs());
            param.put("hasil", HasilPeriksa.getText());
            param.put("logo", Sequel.cariGambar("select setting.logo from setting"));
            finger = Sequel.cariIsi(
                    "select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",
                    kdpenjab);
            param.put("finger",
                    "Dikeluarkan di " + akses.getnamars() + ", Kabupaten/Kota " + akses.getkabupatenrs()
                    + "\nDitandatangani secara elektronik oleh "
                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 6).toString() + "\nID "
                    + (finger.equals("") ? kdpenjab : finger) + "\n"
                    + Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString()));
            finger = Sequel.cariIsi(
                    "select sha1(sidikjari.sidikjari) from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik=?",
                    kdpetugas);
            param.put("finger2",
                    "Dikeluarkan di " + akses.getnamars() + ", Kabupaten/Kota " + akses.getkabupatenrs()
                    + "\nDitandatangani secara elektronik oleh "
                    + tbDokter.getValueAt(tbDokter.getSelectedRow(), 2).toString() + "\nID "
                    + (finger.equals("") ? kdpetugas : finger) + "\n"
                    + Valid.SetTgl3(tbDokter.getValueAt(tbDokter.getSelectedRow(), 3).toString()));
            Valid.MyReportPDFUpload("rptPeriksaRadiologi.jasper", "report", "::[ Hasil Radiologi ]::", FileName, param);
        }
    }

    private void UploadPDF(String FileName, String docpath) {
        try {
            File file = new File("tmpPDF/" + FileName + ".pdf");
            byte[] data = FileUtils.readFileToByteArray(file);
            HttpClient httpClient = new DefaultHttpClient();
            org.apache.http.client.methods.HttpPost postRequest = new org.apache.http.client.methods.HttpPost("http://" + koneksiDB.HOSTHYBRIDWEB() + ":" + koneksiDB.PORTWEB() + "/"
                    + koneksiDB.HYBRIDWEB() + "/upload.php?doc=" + docpath);
            ByteArrayBody fileData = new ByteArrayBody(data, FileName + ".pdf");
            MultipartEntity reqEntity = new MultipartEntity(HttpMultipartMode.BROWSER_COMPATIBLE);
            reqEntity.addPart("file", fileData);
            postRequest.setEntity(reqEntity);
            httpClient.execute(postRequest);

            // Menyimpan ke database
            boolean uploadSuccess = false;
            kodeberkas = Sequel.cariIsi("SELECT kode FROM master_berkas_digital WHERE nama LIKE '%Radiologi%'");
            if (Sequel.cariInteger(
                    "SELECT COUNT(no_rawat) AS jumlah FROM berkas_digital_perawatan WHERE lokasi_file='pages/upload/"
                    + FileName + ".pdf'") > 0) {
                uploadSuccess = Sequel.mengedittf("berkas_digital_perawatan", "lokasi_file=?",
                        "no_rawat=?,kode=?, lokasi_file=?", 4, new String[]{
                            tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString().trim(), kodeberkas,
                            "pages/upload/" + FileName + ".pdf", "pages/upload/" + FileName + ".pdf"
                        });
            } else {
                uploadSuccess = Sequel.menyimpantf("berkas_digital_perawatan", "?,?,?", "No.Rawat", 3, new String[]{
                    tbDokter.getValueAt(tbDokter.getSelectedRow(), 0).toString().trim(), kodeberkas,
                    "pages/upload/" + FileName + ".pdf"
                });
            }

            // Menampilkan notifikasi
            if (uploadSuccess) {
                JOptionPane.showMessageDialog(null, "Upload berhasil!", "Informasi", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(null, "Upload gagal disimpan ke database.", "Peringatan",
                        JOptionPane.WARNING_MESSAGE);
            }
        } catch (Exception e) {
            System.out.println("Upload error: " + e);
            JOptionPane.showMessageDialog(null, "Terjadi kesalahan saat upload: " + e.getMessage(), "Kesalahan",
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void HapusPDF() {
        File file = new File("tmpPDF");
        String[] myFiles;
        if (file.isDirectory()) {
            myFiles = file.list();
            for (int i = 0; i < myFiles.length; i++) {
                File myFile = new File(file, myFiles[i]);
                myFile.delete();
            }
        }
    }

    private void initLayoutDicom() {
        PanelMenuDicom = new widget.panelisi();
        BtnJpgDicom = new widget.Button();
        BtnACSNDicom = new widget.Button();
        jfxPanelDicom = new JFXPanel();

        PanelMenuDicom.setName("PanelMenuDicom");
        PanelMenuDicom.setPreferredSize(new java.awt.Dimension(44, 44));
        PanelMenuDicom.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 5, 5));

        BtnJpgDicom.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/2276087_document_extension_format_jpg_paper_icon.png")));
        BtnJpgDicom.setText("Download JPG");
        BtnJpgDicom.setPreferredSize(new java.awt.Dimension(130, 30));
        BtnJpgDicom.addActionListener(evt -> {
            if (tbListDicom.getSelectedRow() != -1) {
                String norawatslash = NoRawatDicari.getText();
                String seriesId = tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 2).toString();
                orthanc.AmbilJpg(norawatslash.replaceAll("/", ""), seriesId, norawatslash, TglDicari.getText(), JamDicari.getText());
            }
        });
        PanelMenuDicom.add(BtnJpgDicom);

        BtnACSNDicom.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/inventaris.png")));
        BtnACSNDicom.setText("Update ACSN");
        BtnACSNDicom.setPreferredSize(new java.awt.Dimension(120, 30));
        BtnACSNDicom.addActionListener(evt -> {
            if (tbListDicom.getSelectedRow() != -1) {
                try {
                    String accession = acsnSatuSehat(NoRawatDicari.getText(), TglDicari.getText(), JamDicari.getText());

                    AccessionNumber.setText(accession);
                    WindowGantiACSN.setLocationRelativeTo(internalFrame1);
                    WindowGantiACSN.setVisible(true);
                } catch (Exception e) {
                    System.out.println("Notifikasi ACSN: " + e);
                }
                        }
                    });
        PanelMenuDicom.add(BtnACSNDicom);

        widget.PanelBiasa panelPreview = new widget.PanelBiasa();
        panelPreview.setLayout(new java.awt.BorderLayout());
        panelPreview.add(PanelMenuDicom, java.awt.BorderLayout.PAGE_START);
        panelPreview.add(jfxPanelDicom, java.awt.BorderLayout.CENTER);

        splitDicom = new javax.swing.JSplitPane(javax.swing.JSplitPane.HORIZONTAL_SPLIT, Scroll5, panelPreview);
        splitDicom.setDividerLocation(550);
        splitDicom.setOneTouchExpandable(true);

        FormOrthan.add(splitDicom, java.awt.BorderLayout.CENTER);

        Platform.runLater(() -> {
            WebView view = new WebView();
            engineDicom = view.getEngine();
            engineDicom.setJavaScriptEnabled(true);
            jfxPanelDicom.setScene(new Scene(view));
        });
    }

    private void loadURLDicom(String seriesId) {
        Platform.runLater(() -> {
            try {
                if (seriesId.equals("")) {
                    engineDicom.loadContent("<html><body style='background-color:black;'></body></html>");
                } else {
                    String url = koneksiDB.URLORTHANC() + ":" + koneksiDB.PORTORTHANC() + "/web-viewer/app/viewer.html?series=" + seriesId;
                    engineDicom.setUserAgent("foo\nAuthorization: Basic " + orthanc.Auth());
                    engineDicom.load(url);
                }
            } catch (Exception e) {
                if (!seriesId.equals("")) {
                    String url = koneksiDB.URLORTHANC() + ":" + koneksiDB.PORTORTHANC() + "/web-viewer/app/viewer.html?series=" + seriesId;
                    engineDicom.load(url);
                }
                }
            });
    }

    private void initACSN() {
        WindowGantiACSN = new javax.swing.JDialog();
        internalFrameACSN = new widget.InternalFrame();
        BtnCloseACSN = new widget.Button();
        BtnSimpanACSN = new widget.Button();
        jLabelACSN = new widget.Label();
        AccessionNumber = new widget.TextBox();
        BtnCariACSN = new widget.Button();

        WindowGantiACSN.setName("WindowGantiACSN");
        WindowGantiACSN.setUndecorated(true);
        WindowGantiACSN.setResizable(false);

        internalFrameACSN.setBorder(javax.swing.BorderFactory.createTitledBorder(javax.swing.BorderFactory.createLineBorder(new java.awt.Color(240, 245, 235)), "::[ Ganti Accession Number ]::", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Tahoma", 0, 12), new java.awt.Color(50, 50, 50)));
        internalFrameACSN.setName("internalFrameACSN");
        internalFrameACSN.setLayout(null);

        BtnCloseACSN.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/cross.png")));
        BtnCloseACSN.setText("Tutup");
        BtnCloseACSN.setName("BtnCloseACSN");
        BtnCloseACSN.addActionListener(evt -> WindowGantiACSN.dispose());
        internalFrameACSN.add(BtnCloseACSN);
        BtnCloseACSN.setBounds(370, 20, 100, 30);

        BtnSimpanACSN.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/save-16x16.png")));
        BtnSimpanACSN.setText("Simpan");
        BtnSimpanACSN.setName("BtnSimpanACSN");
        BtnSimpanACSN.addActionListener(evt -> {
            if (AccessionNumber.getText().trim().equals("")) {
                Valid.textKosong(AccessionNumber, "Accession Number");
            } else {
                if (tbListDicom.getSelectedRow() != -1) {
                    String studyId = tbListDicom.getValueAt(tbListDicom.getSelectedRow(), 1).toString();
                    if (!orthanc.UbahAccession(studyId, AccessionNumber.getText()).equals("")) {
                        JOptionPane.showMessageDialog(null, "Update accession number selesai..!!");
                        WindowGantiACSN.dispose();
                        tampilOrthanc();
                    }
        }
    }
        });
        internalFrameACSN.add(BtnSimpanACSN);
        BtnSimpanACSN.setBounds(265, 20, 100, 30);

        jLabelACSN.setText("ACSN :");
        jLabelACSN.setName("jLabelACSN");
        internalFrameACSN.add(jLabelACSN);
        jLabelACSN.setBounds(0, 22, 50, 23);

        AccessionNumber.setName("AccessionNumber");
        internalFrameACSN.add(AccessionNumber);
        AccessionNumber.setBounds(54, 22, 170, 23);

        BtnCariACSN.setIcon(new javax.swing.ImageIcon(getClass().getResource("/picture/190.png")));
        BtnCariACSN.setName("BtnCariACSN");
        BtnCariACSN.addActionListener(evt -> {
            bridging.OrthancDataACSN dataacsn = new bridging.OrthancDataACSN(null, false);
            dataacsn.setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
            dataacsn.addWindowListener(new java.awt.event.WindowAdapter() {
    @Override
                public void windowClosed(java.awt.event.WindowEvent e) {
                    if (dataacsn.getTable().getSelectedRow() != -1) {
                        AccessionNumber.setText(dataacsn.getTable().getValueAt(dataacsn.getTable().getSelectedRow(), 0).toString());
                    }
                    AccessionNumber.requestFocus();
                }
            });
            dataacsn.setNoRawat(NoRawatDicari.getText());
            dataacsn.tampil("");
            dataacsn.setSize(800, 400);
            dataacsn.setLocationRelativeTo(WindowGantiACSN);
            dataacsn.setVisible(true);
        });
        internalFrameACSN.add(BtnCariACSN);
        BtnCariACSN.setBounds(226, 22, 28, 23);

        WindowGantiACSN.getContentPane().add(internalFrameACSN, java.awt.BorderLayout.CENTER);
        WindowGantiACSN.setSize(482, 90);
    }

    /**
     * RSPK: Accession Number gambar harus sama dengan identifier ACSN ServiceRequest
     * yang dikirim SatuSehatKirimServiceRequestRadiologi, yaitu noorder tanpa "PR"
     * + kd_jenis_prw (satu ACSN per item). Agar DICOM Router SatuSehat bisa menautkan
     * ImagingStudy, dipilih item yang ServiceRequest-nya sudah terkirim, lalu item yang
     * diperiksa pada jam hasil tsb, lalu item pertama. Kosong bila tidak ada permintaan.
     */
    private String acsnSatuSehat(String noRawat, String tgl, String jam) {
        String hasil = "";
        try (PreparedStatement ps = koneksi.prepareStatement(
                "select pr.noorder,ppr.kd_jenis_prw from permintaan_radiologi pr "
                + "inner join permintaan_pemeriksaan_radiologi ppr on ppr.noorder=pr.noorder "
                + "left join satu_sehat_servicerequest_radiologi ss on ss.noorder=ppr.noorder and ss.kd_jenis_prw=ppr.kd_jenis_prw "
                + "left join periksa_radiologi p on p.no_rawat=pr.no_rawat and p.tgl_periksa=pr.tgl_hasil and p.jam=pr.jam_hasil and p.kd_jenis_prw=ppr.kd_jenis_prw "
                + "where pr.no_rawat=? and pr.tgl_hasil=? and pr.jam_hasil=? "
                + "order by (ifnull(ss.id_servicerequest,'')=''),(p.kd_jenis_prw is null),pr.noorder,ppr.kd_jenis_prw limit 1")) {
            ps.setString(1, noRawat);
            ps.setString(2, tgl);
            ps.setString(3, jam);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    hasil = rs.getString("noorder").replaceAll("PR", "") + rs.getString("kd_jenis_prw");
                }
            }
        } catch (Exception e) {
            System.out.println("Notifikasi ACSN : " + e);
        }
        return hasil;
    }
}
