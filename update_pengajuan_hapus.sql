-- Pengajuan Hapus Data (src/simrskhanza/DlgPengajuanHapus.java, src/fungsi/PengajuanHapus.java).
-- Petugas memilih obat/tindakan/lab/radiologi (obat juga bisa diubah jumlahnya), mengajukan, mencetak surat kronologi;
-- data terhapus otomatis (stok & jurnal ikut dikembalikan) saat pengajuan disetujui.
-- Jalankan terhadap DATABASE UTAMA SIMRS. Aman diulang.

-- 1) WAJIB dijalankan manual: hak akses "[U]Setujui Pengajuan Hapus Data" (diatur di Role Hak Akses User).
--    Tanpa kolom ini, hanya Admin Utama yang bisa menyetujui.
SET @s=IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='user' AND column_name='setuju_hapus_data')=0,
  'ALTER TABLE `user` ADD COLUMN `setuju_hapus_data` enum(''true'',''false'') DEFAULT NULL','DO 0');
PREPARE q FROM @s; EXECUTE q; DEALLOCATE PREPARE q;

-- 2) Tabel di bawah juga dibuat otomatis oleh aplikasi saat form dibuka.
--    Sengaja tanpa foreign key ke data pasien/obat, supaya arsip pengajuan tidak ikut terhapus.
CREATE TABLE IF NOT EXISTS `pengajuan_hapus` (
  `no_pengajuan` varchar(15) NOT NULL,
  `tgl_pengajuan` datetime NOT NULL,
  `no_rawat` varchar(17) NOT NULL,
  `no_rkm_medis` varchar(15) NOT NULL,
  `nm_pasien` varchar(60) NOT NULL,
  `kd_pemohon` varchar(30) NOT NULL,
  `nm_pemohon` varchar(60) NOT NULL,
  `alasan` varchar(100) NOT NULL,
  `kronologi` varchar(1000) NOT NULL,
  `status` enum('Menunggu','Disetujui','Ditolak','Dibatalkan') NOT NULL DEFAULT 'Menunggu',
  `tgl_keputusan` datetime DEFAULT NULL,
  `kd_penyetuju` varchar(30) DEFAULT NULL,
  `nm_penyetuju` varchar(60) DEFAULT NULL,
  `catatan` varchar(200) DEFAULT NULL,
  PRIMARY KEY (`no_pengajuan`),
  KEY `tgl_pengajuan` (`tgl_pengajuan`),
  KEY `no_rawat` (`no_rawat`),
  KEY `status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=latin1;

CREATE TABLE IF NOT EXISTS `pengajuan_hapus_detail` (
  `no_pengajuan` varchar(15) NOT NULL,
  `no_urut` int(11) NOT NULL,
  `tabel` varchar(30) NOT NULL,
  `jenis` varchar(40) NOT NULL,
  `kode` varchar(15) NOT NULL,
  `nama` varchar(150) NOT NULL,
  `tgl_perawatan` date NOT NULL,
  `jam` time NOT NULL,
  `kd_dokter` varchar(20) NOT NULL DEFAULT '',
  `nip` varchar(20) NOT NULL DEFAULT '',
  `pelaksana` varchar(120) NOT NULL DEFAULT '',
  `no_batch` varchar(20) NOT NULL DEFAULT '',
  `no_faktur` varchar(20) NOT NULL DEFAULT '',
  `jml` double NOT NULL,
  `total` double NOT NULL,
  `hasil` varchar(100) DEFAULT NULL,
  `jml_baru` double DEFAULT NULL COMMENT 'jumlah obat yang diminta; NULL = dihapus',
  `selisih` double NOT NULL DEFAULT 0 COMMENT 'perubahan tagihan, negatif = berkurang',
  PRIMARY KEY (`no_pengajuan`,`no_urut`),
  CONSTRAINT `pengajuan_hapus_detail_ibfk_1` FOREIGN KEY (`no_pengajuan`) REFERENCES `pengajuan_hapus` (`no_pengajuan`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=latin1;

-- 3) Untuk database yang tabelnya sudah terbentuk dari versi awal (aman diulang).
ALTER TABLE `pengajuan_hapus` MODIFY `alasan` varchar(100) NOT NULL;
ALTER TABLE `pengajuan_hapus_detail` ADD COLUMN IF NOT EXISTS `jml_baru` double DEFAULT NULL, ADD COLUMN IF NOT EXISTS `selisih` double NOT NULL DEFAULT 0;
UPDATE `pengajuan_hapus_detail` SET `selisih`=-`total` WHERE `jml_baru` IS NULL AND `selisih`=0;
