-- RSPK: pasien tanggungan perusahaan (anak ke-) + pengaturan di Set RM (tab Pengaturan Perusahaan)
-- Tabel juga dibuat otomatis oleh aplikasi (fungsi.PasienPerusahaan) bila belum ada.
CREATE TABLE IF NOT EXISTS set_pasien_perusahaan (
  tampilkan_perusahaan enum('Yes','No') NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci;

CREATE TABLE IF NOT EXISTS pasien_perusahaan (
  no_rkm_medis varchar(15) NOT NULL,
  anak_ke varchar(3) NOT NULL DEFAULT '',
  PRIMARY KEY (no_rkm_medis),
  CONSTRAINT pasien_perusahaan_ibfk_1 FOREIGN KEY (no_rkm_medis) REFERENCES pasien (no_rkm_medis) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=latin1 COLLATE=latin1_swedish_ci;
