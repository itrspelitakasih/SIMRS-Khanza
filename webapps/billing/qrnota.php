<?php
// RSPK: QR tanda tangan petugas di nota/kwitansi billing ranap.
// Khanza (fungsi/TokenVerifikasi) mengirim parameter qr = token v2 berisi no_rawat|tanggal|kode petugas|nomor,
// dikunci QRVERIFYKEY sehingga tidak bisa dipalsukan. Bila ada, QR berisi alamat verifikasi (verifyPDF, jenis 'kw')
// yang menampilkan nomor, tanggal, pasien (disamarkan) dan nama petugas penandatangan; bila tidak ada (Khanza tanpa kunci / dibuka
// manual), QR tetap berisi teks lama seperti sebelumnya.
if (!defined('URL_VERIFIKASI_QR_NOTA')) define('URL_VERIFIKASI_QR_NOTA', 'https://apps.rspelitakasih.id/verifyPDF/?id=');
if (!defined('UKURAN_QR_NOTA')) define('UKURAN_QR_NOTA', 65); // lebar tampil (px) QR verifikasi

function tokenQRNota() {
    $qr = isset($_GET['qr']) && is_string($_GET['qr']) ? trim($_GET['qr']) : '';
    return preg_match('/^2\.[A-Za-z0-9_-]{20,400}$/', $qr) ? $qr : '';
}

// Isi QR verifikasi = alamat verifikasi saja, supaya kamera HP langsung membukanya. Teks + link membuat sebagian HP
// membuka alamat tanpa ?id=... (halaman utama saja). Nama penandatangan tampil di halaman hasil verifikasi.
function isiQRNota($teksLama, $qr) {
    return URL_VERIFIKASI_QR_NOTA . $qr;
}

// Pengganti QRcode::png untuk QR petugas: $filename ikut diganti (nama unik per token) agar gambar tidak tertukar cache
function qrNotaPng($teksLama, &$filename, $level = 'L', $size = 4, $margin = 2) {
    $qr = tokenQRNota();
    if ($qr !== '') {
        $isi = isiQRNota($teksLama, $qr);
        $filename = dirname($filename) . DIRECTORY_SEPARATOR . 'kw_' . md5($isi) . '.png';
        QRcode::png($isi, $filename, 'L', max(3, (int) $size), 1);
    } else {
        QRcode::png($teksLama, $filename, $level, $size, $margin);
    }
}
