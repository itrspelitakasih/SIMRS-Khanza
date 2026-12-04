-- RSPK: nomor telepon keluarga (penanggung jawab) & wali per pasien (DlgPasien), tampil di billing ralan/ranap.
-- Aplikasi juga membuat tabel ini otomatis bila belum ada (fungsi.KontakKeluarga).
CREATE TABLE IF NOT EXISTS pasien_kontak (
  no_rkm_medis varchar(15) NOT NULL,
  telp_keluarga varchar(30) NOT NULL DEFAULT '',
  telp_wali varchar(30) NOT NULL DEFAULT '',
  PRIMARY KEY (no_rkm_medis),
  CONSTRAINT pasien_kontak_ibfk_1 FOREIGN KEY (no_rkm_medis) REFERENCES pasien (no_rkm_medis) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci;
