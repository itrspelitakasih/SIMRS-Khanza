<?php
 include '../conf/conf.php';
 include '../phpqrcode/qrlib.php'; include_once 'qrnota.php';

 // ===================== PENGATURAN NOTA (ASURANSI) =====================
 // Tampilkan blok tanda tangan (Pasien/Keluarga & Kasir) di bawah TOTAL TAGIHAN
 $TAMPILKAN_TTD = false;

 // Pemetaan tindakan (dicocokkan dengan nama tindakan) ke kelompok nota.
 // Kelompok: EKG, USG, OBAT (masuk Obat-obatan & Alkes), AWAL (baris paling atas Pelayanan Medis, tanpa tanggal),
 //           AKHIR (masuk bagian Total Biaya-Biaya, di bawah "Total Biaya-Biaya")
 // Label null = pakai nama tindakan apa adanya. Tindakan yang tidak cocok masuk Pelayanan Medis per tanggal.
 $PETA_TINDAKAN = array(
     array('/\b(EKG|ECG)\b/i',        'EKG',       null),
     array('/USG/i',                  'USG',       null),
     array('/SP\s*O2/i',              'MEDIS',     'SPO2'), // RSPK 20261209: SPO2 = tindakan
     array('/^BHP\b/i',               'OBAT',      null),
     array('/Biaya Pendaftaran/i',    'AWAL',      'Pendaftaran UGD'),
     array('/Penggunaan Ruang UGD/i', 'AWAL',      'Biaya Penggunaan UGD'),
     array('/Biaya Administrasi/i',   'AKHIR',     null), // RSPK 20261209: ke bawah Total Biaya-Biaya
 );
 // Kode kategori_perawatan yang selalu masuk bagian Total Biaya-Biaya (mis. KP026 = Administrasi)
 $KATEGORI_AKHIR = array('KP026');
 // Kwitansi dicetak sebagai halaman pertama sebelum nota perincian
 $TAMPILKAN_KWITANSI = true;
 $KOTA_KWITANSI      = 'Sangatta';      // kota pada "Sangatta, 01 Oktober 2026"
 $KODE_KWITANSI      = 'RSPK/INV';      // No. Kwitansi: urut/RSPK/INV/bulan romawi/tahun
 $JABATAN_KWITANSI   = 'Administrasi';  // jabatan di bawah nama petugas
 $AN_KWITANSI        = 'a/n ';          // awalan nama pada "Pembayaran Biaya Rawat Inap Pasien ..."
 $TTD_KANAN_KWITANSI = '';              // kosong = tanpa tanda tangan pasien/keluarga
 $UANG_MUKA_KWITANSI = false;           // tampilkan Uang Muka (deposit) & Total Yang Dibayar
 // Bagian kamar pada Rincian kwitansi (bagian kamar di nota tidak berjudul)
 $LABEL_KAMAR_KWITANSI = 'Biaya Kamar & Pelayanan Gizi';
 // Potongan bernama materai (mis. "Materai", "Biaya Materai", "Selisih Materai") = penyesuaian harga item MATERAI di obat
 // (mis. 13.277 dipotong 3.277 jadi 10.000). Potongan ini tidak dicetak; nilainya langsung mengurangi baris MATERAI di obat.
 $POLA_MATERAI = '/m[ae]t[ae]rai/i';
 // RSPK 20261219: Biaya Tambahan berisi obat operasi (Sevoflurane) masuk BHP Operasi pada tanggalnya
 $TAMBAHAN_OBAT_OK = '/sev\w*rane/i';
 // RSPK 20261219: Biaya Tambahan Pemeriksaan PA (Patologi Anatomi) masuk PELAYANAN MEDIS (tindakan medis), pada tanggal
 // yang diisi di form Tambah Biaya, bila kosong tanggal operasi
 $TAMBAHAN_PA = '/pemeriksaan\s+P\.?\s?A\b/i';
 // ======================================================================

 function angkaNota($teks){
     // Ubah teks angka hasil Valid.SetAngka (mis. "1.800.000", "-25.000", "<b>8.134.906</b>") jadi float
     $s = trim(strip_tags((string)$teks));
     if($s===''){
         return 0;
     }
     $negatif = (strpos($s,'-')!==false);
     $s = preg_replace('/[^0-9.,]/','',$s);
     $titik = strrpos($s,'.');
     $koma  = strrpos($s,',');
     if(($titik!==false)&&($koma!==false)){
         $desimal = max($titik,$koma);
         $s = preg_replace('/[^0-9]/','',substr($s,0,$desimal)).'.'.preg_replace('/[^0-9]/','',substr($s,$desimal+1));
     }else if(($titik!==false)||($koma!==false)){
         $pemisah = ($titik!==false)?'.':',';
         $bagian  = explode($pemisah,$s);
         if((count($bagian)>2)||(strlen(end($bagian))==3)){
             $s = str_replace($pemisah,'',$s);
         }else{
             $s = str_replace($pemisah,'.',$s);
         }
     }
     $nilai = (float)$s;
     return $negatif?-$nilai:$nilai;
 }

 function rpNota($nilai){
     return number_format(round($nilai),0,",",".");
 }

 function tglNota($tgl){
     if(empty($tgl)||($tgl=='0000-00-00')||($tgl=='9999-12-31')){
         return '';
     }
     return date('d/m/Y',strtotime($tgl));
 }

 function qtyNota($nilai){
     $nilai = (float)$nilai;
     return ($nilai==floor($nilai))?number_format($nilai,0,",","."):number_format($nilai,2,",",".");
 }

 function isiNota($teks){
     // Database latin1 bisa berisi karakter Windows-1252 (mis. petik ’ = 0x92); ubah ke UTF-8 agar tidak tampil "�"
     $teks = trim((string)$teks);
     if(!preg_match('//u',$teks)){
         if(function_exists('mb_convert_encoding')){
             $teks = mb_convert_encoding($teks,'UTF-8','Windows-1252');
         }else if(function_exists('iconv')){
             $teks = iconv('Windows-1252','UTF-8//IGNORE',$teks);
         }else{
             $teks = utf8_encode($teks);
         }
     }
     // Khanza menyimpan tanda ' sebagai ` ; tampilkan sebagai petik ’
     $teks = str_replace("`","\xE2\x80\x99",$teks);
     return htmlspecialchars($teks,ENT_QUOTES,'UTF-8');
 }

 function dokterTindakan($nama,$dokter){
     // Operasi: Jasa Tim Bedah = operator, Jasa Tim Anestesi = dokter anestesi
     if(preg_match('/^Jasa Tim /i',$nama)){
         return $dokter;
     }
     // Visite/konsul yang menyebut nama dokter (mis. "Konsultasi dr. Frederik Wilson, Sp.PD"): tampilkan dokter yang menangani
     // itu, bukan dokter yang tercatat menginput (DPJP / dokter jaga). Nama lengkap diambil dari tabel dokter bila cocok.
     // Tindakan selain visite/konsul tidak menampilkan nama dokter.
     static $cache = array();
     if(!preg_match('/(visit|konsul)/i',$nama)){
         return "";
     }
     if(!preg_match('/\b(dr\.?\s*.+)$/i',$nama,$m)){
         return $dokter;
     }
     $sebut = trim($m[1]);
     if(!isset($cache[$sebut])){
         // Cocokkan bagian nama sebelum gelar (sebelum koma), mis. "dr. Frederik Wilson"
         $inti  = trim(preg_replace('/^dr\.?\s*/i','',explode(',',$sebut)[0]));
         $hasil = ($inti!="")?getOne("select nm_dokter from dokter where nm_dokter like '%".addslashes($inti)."%' order by status desc limit 1"):"";
         $cache[$sebut] = ($hasil!="")?$hasil:$sebut;
     }
     return $cache[$sebut];
 }

 function petaTindakan($nama,$kdkategori){
     // Hasil: array(kelompok, label, urutan aturan) -- urutan dipakai untuk mengurutkan baris rekap
     global $PETA_TINDAKAN,$KATEGORI_AKHIR;
     foreach($PETA_TINDAKAN as $i=>$peta){
         if(preg_match($peta[0],$nama)){
             return array($peta[1],($peta[2]===null)?$nama:$peta[2],$i);
         }
     }
     if(in_array($kdkategori,$KATEGORI_AKHIR)){
         return array('AKHIR',$nama,100);
     }
     return array('MEDIS',$nama,999);
 }

 function keluarkanMaterai(&$daftar,&$materai){
     // RSPK 20261208: materai bukan obat -> dikeluarkan dari Obat/Alkes dan dicetak di bawah biaya-biaya
     // (setelah Administrasi). Dipanggil sebelum diskon obat dihitung, jadi potongan diskon tidak mengenai materai.
     global $POLA_MATERAI;
     foreach($daftar as $i=>$b){
         if(!preg_match($POLA_MATERAI,$b[1])) continue;
         $nama  = ucwords(strtolower(trim(preg_replace('/^\s*Retur\s+/i','',$b[1])))); // RSPK: MATERAI -> Materai
         $kunci = strtoupper($nama);
         if(!isset($materai[$kunci])) $materai[$kunci] = array($nama,0);
         $materai[$kunci][1] += (float)$b[4];
         unset($daftar[$i]);
     }
     $daftar = array_values($daftar);
 }

 function urutkanTanggal($baris){
     // Urut stabil berdasarkan tanggal lalu urutan sumber (index 5) dan urutan asli
     foreach($baris as $i=>$b){
         $baris[$i][6] = $i;
     }
     usort($baris,function($a,$b){
         if($a[0]!=$b[0]) return strcmp($a[0],$b[0]);
         if($a[5]!=$b[5]) return $a[5]-$b[5];
         // RSPK 20261208: di tanggal & sumber yang sama urut nama (A-Z)
         $n = strcasecmp(trim($a[1]),trim($b[1]));
         if($n!=0) return $n;
         return $a[6]-$b[6];
     });
     return $baris;
 }

 function tanggalOperasi($inrawat){
     // RSPK 20261219: Biaya Tambahan tidak punya tanggal. Item operasi yang diketik di sana (Jasa Tim, Sevoflurane) diberi
     // tanggal operasi = tanggal paling awal dari jadwal operasi, paket obat/BHP operasi, obat depo OK01, atau tindakan
     // ranap bernama "operasi" (mis. BHP Operasi). Bila tidak ada sama sekali: tanpa tanggal (di akhir).
     static $cache = array();
     if(!isset($cache[$inrawat])){
         $tgl = getOne("select ifnull(min(tgl),'') from (".
             "select date(tgl_operasi) as tgl from operasi where no_rawat in ($inrawat) union all ".
             "select date(tanggal) from beri_obat_operasi where no_rawat in ($inrawat) union all ".
             "select tgl_perawatan from detail_pemberian_obat where kd_bangsal='OK01' and no_rawat in ($inrawat) union all ".
             "select r.tgl_perawatan from rawat_inap_dr r inner join jns_perawatan_inap j on r.kd_jenis_prw=j.kd_jenis_prw where r.no_rawat in ($inrawat) and j.nm_perawatan like '%operasi%' union all ".
             "select r.tgl_perawatan from rawat_inap_drpr r inner join jns_perawatan_inap j on r.kd_jenis_prw=j.kd_jenis_prw where r.no_rawat in ($inrawat) and j.nm_perawatan like '%operasi%' union all ".
             "select r.tgl_perawatan from rawat_inap_pr r inner join jns_perawatan_inap j on r.kd_jenis_prw=j.kd_jenis_prw where r.no_rawat in ($inrawat) and j.nm_perawatan like '%operasi%') x");
         $cache[$inrawat] = ($tgl!="")?$tgl:"9999-12-31";
     }
     return $cache[$inrawat];
 }

 function tanggalIsian($inrawat,$nama){
     // RSPK 20261219: tanggal Biaya Tambahan yang diisi petugas di form Tambah Biaya (tabel tambahan_biaya_tgl), "" bila tidak diisi
     static $peta = null;
     if($peta===null){
         $peta = array();
         if(getOne("show tables like 'tambahan_biaya_tgl'")!=""){
             $h = bukaquery("select nama_biaya,tanggal from tambahan_biaya_tgl where no_rawat in ($inrawat)");
             while($t = mysqli_fetch_array($h)){
                 $peta[strtolower(rtrim($t['nama_biaya']))] = $t['tanggal'];
             }
         }
     }
     $k = strtolower(rtrim($nama));
     return isset($peta[$k])?$peta[$k]:"";
 }

 function tanggalTambahan($inrawat,$nama){
     $t = tanggalIsian($inrawat,$nama);
     return ($t!="")?$t:tanggalOperasi($inrawat);
 }

 function grupTambahan($inrawat,$nama){
     // RSPK 20261228: Biaya Tambahan yang tanggalnya diisi petugas dicetak pada tanggal itu: "OBAT", "ALKES", atau "MEDIS"
     // (Pelayanan Medis). "" = tetap di tempat lama: tanggal tidak diisi, atau biaya administrasi, PPN, ekses, dan materai.
     // Aturan yang sama ada di keuangan/NotaPAMAExcel.java (grupTambahan).
     if((tanggalIsian($inrawat,$nama)=="")||preg_match('/\badmin|\bmat[ae]?rai|\bmet[ae]rai|\bppn\b|\bpajak|\be[xk][cs]*es+|selisih|pembulatan|\bdiskon/i',$nama)) return "";
     if(preg_match('/jasa|biaya|racik|oksigen|oxygen|pemeriksaan/i',$nama)) return "MEDIS";
     if(preg_match('/hand\s*s?c?o+n|han?sa\s*pla|plester|sarung\s+tangan|\bgloves?\b/i',$nama)) return "ALKES";
     if(preg_match('/^\s*tambahan\s/i',$nama)) return "OBAT";
     $n = addcslashes(addslashes(trim($nama)),"%_");
     $jns = (strlen($n)>=4)?getOne("select kode_kategori from databarang where nama_brng like '$n%' order by nama_brng limit 1"):"";
     if($jns=="") return "MEDIS";
     return ($jns=="K13")?"ALKES":"OBAT";
 }

 // RSPK 20261209: urutan Obat-obatan & Alkes per tanggal: Infus, Alkes/BHP, Injeksi, lalu Obat (dari jenis barang)
 function golonganObat($nama){
     static $peta = null;
     if($peta===null){
         $peta = array();
         $h = bukaquery("select nama_brng,kdjns from databarang");
         while($r = mysqli_fetch_array($h)) $peta[kunciNama($r['nama_brng'])] = $r['kdjns'];
     }
     $n = trim(preg_replace('/^Retur\s+/i','',trim($nama)));
     $j = isset($peta[kunciNama($n)])?$peta[kunciNama($n)]:"";
     if($j=="J013") return 1;
     if(($j=="J027")||($j=="J028")) return 2;
     if(($j=="J011")||($j=="J012")) return 3;
     if($j==""){
         if(preg_match('/\binfus\b|\bRL\b|NaCl|Ringer|Dextrose|\bD5|\bD10/i',$n)) return 1;
         if(preg_match('/^BHP\b|Alkes|Spuit|Spuit|Kassa|Handscoen|Infus Set|Abocath|IV Cath|Kateter|Catheter|Plester/i',$n)) return 2;
         if(preg_match('/\binj(eksi)?\b|\bamp(ul)?\b|\bvial\b/i',$n)) return 3;
     }
     return 4;
 }
// RSPK 20261219: nama barang dari databarang ditulis HURUF BESAR SEMUA; di nota dirapikan jadi kapital awal tiap kata,
// satuan sesudah angka ditulis kecil (500 ml, 8 mg, 10 cc, 50mg/ml), singkatan tetap kapital (RL, NS, BD, IV, D5, NaCl).
// Nama yang sudah memakai huruf kecil (tindakan "BHP Kecil", "Sevoflurane") dibiarkan apa adanya.
function rapiNamaObat($nama)
{
    static $khusus = array('NACL' => 'NaCl', 'KCL' => 'KCl', 'HCL' => 'HCl', 'CACL' => 'CaCl', 'MGSO' => 'MgSO');
    // satuan sesudah angka; G = ukuran jarum (23G) bila nama barang jarum/kateter, selain itu gram (189 g)
    static $satuan = array('ML' => 'ml', 'MG' => 'mg', 'MCG' => 'mcg', 'CC' => 'cc', 'GR' => 'gr', 'GRAM' => 'gram', 'KG' => 'kg',
                           'IU' => 'IU', 'UI' => 'UI', 'MEQ' => 'mEq', 'MMOL' => 'mmol', 'CM' => 'cm', 'MM' => 'mm', 'MTR' => 'mtr',
                           'M' => 'm', 'G' => 'g', 'L' => 'L', 'GTT' => 'gtt', 'FR' => 'Fr', 'S' => "'s", 'TAB' => 'tab', 'CAPS' => 'caps');
    static $tetap  = array('IV', 'IM', 'LMA', 'OK', 'ETT', 'ORS', 'DHA', 'EDTA', 'USP', 'UV', 'IUD', 'EKG', 'ECG', 'PE', 'OTC', 'ASI',
                           'AA', 'EO', 'ICU', 'USG', 'IPV', 'UDV', 'OM', 'BCG', 'DPT', 'OPV', 'TT', 'HB', 'MR', 'XR', 'SR', 'CR', 'DS', 'DD');
    $teks  = (string)$nama;
    $awal  = '';
    if (preg_match('/^(\s*Retur\s+)(.*)$/s', $teks, $m)) {
        $awal = $m[1];
        $teks = $m[2];
    }
    $teks = preg_replace('/(\d\s*[A-Z]*\s*)x(\s*\d)/', '$1X$2', $teks); // 4M x 10CM
    $jarum = preg_match('/NEEDLE|JARUM|CATH|SPINAL|NOVOFINE|IV ?CAT/', $teks);
    if ((trim($teks) === '') || preg_match('/[a-z]/', $teks) || !preg_match('/[A-Z]{2}/', $teks)) return $nama;
    $bag = preg_split('/([A-Z]+)/', $teks, -1, PREG_SPLIT_DELIM_CAPTURE);
    $ukuran = false; // kata sebelumnya angka/satuan (untuk "10 CM X 4,5 M")
    for ($i = 1; $i < count($bag); $i += 2) {
        $w = $bag[$i];
        $sebelum = $bag[$i - 1];
        $sesudah = isset($bag[$i + 1]) ? $bag[$i + 1] : '';
        $angkaSesudah = preg_match('/^\s*\d/', $sesudah);
        $angkaRapat   = preg_match('/\d$/', $sebelum);
        $angkaDekat   = preg_match('/\d\s*$/', $sebelum) || preg_match('/\d\s*[A-Za-z]*\/$/', $sebelum);
        $ukuranLalu   = $ukuran && preg_match('/^\s*$/', $sebelum);
        $ukuran = false;
        if (($w === 'X') && ($angkaDekat || $ukuranLalu) && $angkaSesudah) {
            $bag[$i] = 'x';                                  // 5X6 CM, 10 CM X 4,5 M
        } else if (preg_match('/^(CM|MM|M|G)X$/', $w, $u) && $angkaDekat && $angkaSesudah) {
            $bag[$i] = (($u[1] === 'G') && $jarum ? 'G' : $satuan[$u[1]]) . 'x'; // 3CMX5CM, 31GX5MM
        } else if (($w === 'G') && $angkaDekat && $jarum) {
            $bag[$i] = 'G';                                  // ukuran jarum 23G, 32 G
            $ukuran = true;
        } else if (isset($satuan[$w]) && $angkaDekat && !preg_match('/^\d/', $sesudah)) {
            $bag[$i] = $satuan[$w];                          // 500 ML, 50MG/ML, 14 FR, 10S
            if ($w === 'S') $bag[$i - 1] = rtrim($sebelum);  // 100 S -> 100's
            $ukuran = true;
        } else if (isset($khusus[$w])) {
            $bag[$i] = $khusus[$w];
        } else if (preg_match('/^\d/', $sesudah) || $angkaRapat) {
            // menempel angka (D5, B12, 3TC, 2WAY): biarkan kapital
        } else if (in_array($w, $tetap) || !preg_match('/[AEIOUY]/', $w)) {
            // singkatan tanpa huruf hidup (RL, NS, BD) atau daftar tetap: biarkan kapital
        } else {
            $bag[$i] = ucfirst(strtolower($w));
        }
    }
    return $awal . implode('', $bag);
}
function rapiDaftarObat($daftar)
{
    foreach ($daftar as $i => $b) {
        if (isset($b[1])) $daftar[$i][1] = rapiNamaObat($b[1]);
    }
    return $daftar;
}
 function urutkanObat($baris){
     foreach($baris as $i=>$b){
         $baris[$i][6] = $i;
     }
     usort($baris,function($a,$b){
         if($a[0]!=$b[0]) return strcmp($a[0],$b[0]);
         $ga = golonganObat($a[1]); $gb = golonganObat($b[1]);
         if($ga!=$gb) return $ga-$gb;
         if($a[5]!=$b[5]) return $a[5]-$b[5];
         $n = strcasecmp(trim($a[1]),trim($b[1]));
         if($n!=0) return $n;
         return $a[6]-$b[6];
     });
     return $baris;
 }
 // RSPK 20261209: urutan Pelayanan Medis per tanggal: Visit/Konsul, Jasa Perawatan, Observasi, Injeksi, Aff/Pasang Infus,
 // Nebulizer, Ganti Verban, WT, lalu tindakan lain
 function urutanMedis($nama){
     $pola = array('/visit|konsul/i','/^\s*Jasa\s+Perawatan/i','/^\s*Observasi/i','/^\s*Injeksi/i','/\binfus/i',
                   '/nebul/i','/Ganti\s*Verban/i','/^\s*WT\b|Wound/i');
     foreach($pola as $i=>$p){
         if(preg_match($p,$nama)) return $i;
     }
     return count($pola);
 }
 function urutkanMedis($baris){
     foreach($baris as $i=>$b){
         $baris[$i][6] = $i;
     }
     usort($baris,function($a,$b){
         if($a[0]!=$b[0]) return strcmp($a[0],$b[0]);
         if($a[5]!=$b[5]) return $a[5]-$b[5]; // nota AS: grup ralan/ranap dipisah (tanggal ditulis ulang per grup)
         $ua = urutanMedis($a[1]); $ub = urutanMedis($b[1]);
         if($ua!=$ub) return $ua-$ub;
         $n = strcasecmp(trim($a[1]),trim($b[1]));
         if($n!=0) return $n;
         return $a[6]-$b[6];
     });
     return $baris;
 }

 // Kumpulkan baris "nama, jumlah, total" lintas tanggal
 // Index 3 menyimpan nama tindakan asli, untuk dicocokkan dengan tabel billing
 function tambahRekap(&$rekap,$nama,$jml,$total,$urut,$namaasli){
     if(!isset($rekap[$nama])){
         $rekap[$nama] = array(0,0,$urut,array());
     }
     $rekap[$nama][0] += $jml;
     $rekap[$nama][1] += $total;
     $rekap[$nama][3][kunciNama($namaasli)] = true;
 }
 function buangNamaDokter($nama){
     // Billing menyimpan tindakan dokter sebagai "Nama Tindakan (nama dokter)" (bisa terpotong 100 karakter):
     // buang nama dokternya agar cocok dengan nama tindakan asli
     static $cache = array();
     if(!preg_match('/^(.*) \(([^()]*)\)?$/',$nama,$m)||(trim($m[2])=="")){
         return $nama;
     }
     if(!isset($cache[$m[2]])){
         $cache[$m[2]] = (getOne("select count(kd_dokter) from dokter where nm_dokter like '".addslashes($m[2])."%'")>0);
     }
     return $cache[$m[2]]?$m[1]:$nama;
 }


 function kunciNama($nama){
     // Billing menyimpan tanda ' sebagai `
     return strtolower(trim(str_replace("`","'",$nama)));
 }

 // Ganti jumlah & total rekap dengan nilai di billing tersimpan; item yang tidak ada di billing dibuang
 function rekapDariBilling(&$rekap,$billingtindakan){
     foreach($rekap as $label=>$v){
         $jml = 0; $total = 0; $ada = false;
         foreach($v[3] as $kunci=>$x){
             if(isset($billingtindakan[$kunci])){
                 $jml   += $billingtindakan[$kunci][0];
                 $total += $billingtindakan[$kunci][1];
                 $ada    = true;
             }
         }
         if($ada&&($total!=0)){
             $rekap[$label][0] = $jml;
             $rekap[$label][1] = $total;
         }else{
             unset($rekap[$label]);
         }
     }
 }

 function terbilangNota($x){
     $x    = (int)round(abs($x));
     $abil = array("","Satu","Dua","Tiga","Empat","Lima","Enam","Tujuh","Delapan","Sembilan","Sepuluh","Sebelas");
     if($x<12)          return $abil[$x];
     if($x<20)          return terbilangNota($x-10)." Belas";
     if($x<100)         return trim(terbilangNota(intdiv($x,10))." Puluh ".terbilangNota($x%10));
     if($x<200)         return trim("Seratus ".terbilangNota($x-100));
     if($x<1000)        return trim(terbilangNota(intdiv($x,100))." Ratus ".terbilangNota($x%100));
     if($x<2000)        return trim("Seribu ".terbilangNota($x-1000));
     if($x<1000000)     return trim(terbilangNota(intdiv($x,1000))." Ribu ".terbilangNota($x%1000));
     if($x<1000000000)  return trim(terbilangNota(intdiv($x,1000000))." Juta ".terbilangNota($x%1000000));
     return trim(terbilangNota(intdiv($x,1000000000))." Milyar ".terbilangNota($x%1000000000));
 }

 function namaKwitansi($p){
     // Nama Title Case + sapaan: An. (< 17 th), Tn. (laki-laki), Ny. (perempuan menikah/janda), Nn. (perempuan lainnya)
     $nama = preg_replace_callback('/\S+/',function($m){
         // singkatan pendek bertitik (mis. "TB.") tetap huruf besar
         return preg_match('/^[A-Za-z]{1,3}\.$/',$m[0])?strtoupper($m[0]):ucfirst(strtolower($m[0]));
     },trim($p['nm_pasien']));
     if(preg_match('/^(An|Tn|Ny|Nn|By|Sdr|Sdri)\.?\s/i',$nama)){
         return $nama;
     }
     if(($p['sttsumur']!='Th')||((int)$p['umurdaftar']<17)){
         $sapaan = "An.";
     }else if($p['jk']=='L'){
         $sapaan = "Tn.";
     }else{
         $sapaan = in_array(strtoupper($p['stts_nikah']),array('MENIKAH','JANDA'))?"Ny.":"Nn.";
     }
     return $sapaan." ".$nama;
 }

 function tglPanjangNota($tgl){
     $bulan = array(1=>"Januari","Februari","Maret","April","Mei","Juni","Juli","Agustus","September","Oktober","November","Desember");
     $t = strtotime($tgl);
     return date('d',$t)." ".$bulan[(int)date('n',$t)]." ".date('Y',$t);
 }

 function leburPotonganMaterai(&$obat,&$penutup){
     // Potongan materai dipindah ke baris MATERAI di Obat-obatan & Alkes agar penyesuaian harganya tidak terlihat.
     // Sisa potongan yang melebihi nilai materai di obat tetap dicetak sebagai potongan.
     global $POLA_MATERAI;
     $diubah = array();
     foreach($penutup as $ip=>$p){
         if(($p[1]>=0)||!preg_match($POLA_MATERAI,$p[0])){
             continue;
         }
         $sisa = -1*$p[1];
         foreach($obat as $io=>$o){
             if($sisa<=0) break;
             if(($o[4]<=0)||!preg_match($POLA_MATERAI,$o[1])){
                 continue;
             }
             $kurang = min($sisa,$o[4]);
             $obat[$io][4] -= $kurang;
             $sisa -= $kurang;
             $diubah[$io] = true;
         }
         if(round($sisa)>0){
             $penutup[$ip][1] = -1*$sisa;
         }else{
             unset($penutup[$ip]);
         }
     }
     // Materai di obat yang habis terpotong (mis. salah input) tidak dicetak
     foreach($diubah as $io=>$x){
         if(round($obat[$io][4])==0) unset($obat[$io]);
     }
     $obat    = array_values($obat);
     $penutup = array_values($penutup);
 }

 function urutkanRekap(&$rekap){
     uasort($rekap,function($a,$b){
         return $a[2]-$b[2];
     });
 }

 function labelKamar($masuk,$keluar,$bangsal){
     $label = "Biaya Kamar & Pelayanan Gizi";
     if($bangsal!="") $label .= " (".$bangsal.")";
     if($masuk!="")   $label .= " Tgl ".tglNota($masuk)." - ".tglNota($keluar);
     return $label;
 }

 function kepalaTabel(){
     return "<tr class='kepala'><td>Tanggal</td><td class='tengah'>Keterangan</td><td colspan='2'></td><td class='tengah'>Harga</td></tr>";
 }

 // Cetak satu bagian rincian. Tiap baris: array(tanggal|"span"|"indent"|"judul", keterangan, qty, info/dokter, harga, grup)
 // $pergrup = true: tanggal ditulis ulang bila grup (ralan/ranap) berganti walau tanggalnya sama
 function cetakBagian($judul,$baris,$pergrup){
     $html = "";
     if($judul!==""){
         $html .= "<tr class='judul-bagian'><td colspan='5'>".isiNota($judul)."</td></tr>";
     }
     $html .= kepalaTabel();
     $total = 0; $sebelum = null;
     foreach($baris as $b){
         $total += (float)$b[4];
         if($b[0]==="span"){
             $html .= "<tr><td colspan='2'>".isiNota($b[1])."</td><td>".isiNota($b[2])."</td><td>".isiNota($b[3])."</td><td class='kanan'>".rpNota($b[4])."</td></tr>";
             $sebelum = null;
         }else{
             $kunci   = $b[0].($pergrup?"|".$b[5]:"");
             $tampil  = ($kunci!==$sebelum)?tglNota($b[0]):"";
             $sebelum = $kunci;
             $html .= "<tr><td>".$tampil."</td><td".(!empty($b[9])?" style='padding-left:14px'":"").">".(!empty($b[8])?"<b>".isiNota($b[1])."</b>":isiNota($b[1]))."</td><td>".isiNota($b[2])."</td><td>".isiNota($b[3])."</td><td class='kanan'>".(($b[4]===null)?"":rpNota($b[4]))."</td></tr>";
         }
     }
     $html .= "<tr class='spasi'><td colspan='5'></td></tr>
               <tr class='baris-total'><td colspan='2'></td><td colspan='2' class='tebal'>Total</td><td class='tebal kanan'>".rpNota($total)."</td></tr>";
     return array($html,$total);
 }
?>
<!DOCTYPE html>
<html>
    <head>
        <meta charset="utf-8">
        <title>Perincian Biaya Rawat Inap</title>
        <style type="text/css">
            @page { size: A4; margin: 12mm; }
            body { font-family: 'Arial Narrow', Arial, Helvetica, sans-serif; font-size: 11pt; color: #000; background: #fff; margin: 0; }
            table { border-collapse: collapse; font-size: 11pt; }
            .kop td { vertical-align: top; padding: 0 2px; }
            .kop .rs { font-size: 13px; font-weight: bold; padding-top: 4px; }
            .kop .alamat { font-size: 10px; line-height: 15px; }
            .kop .identitas td { font-size: 11pt; padding: 1px 2px; vertical-align: top; }
            .garis-kop { border-top: 3px solid #000; border-bottom: 1px solid #000; height: 2px; margin: 18px 0 22px 0; }
            .rincian { width: 100%; }
            .rincian td { padding: 1px 2px; line-height: 1.25; vertical-align: top; white-space: nowrap; }
            .judul-bagian td { padding-top: 18px; }
            .kepala td { border-top: 1.5px solid #000; border-bottom: 1px solid #000; }
            .baris-total td { border-top: 1.5px solid #000; padding-top: 2px; }
            .kanan { text-align: right; }
            .tengah { text-align: center; }
            .tebal { font-weight: bold; }
            .spasi td { height: 12px; }
            .ttd td { font-size: 11pt; text-align: center; padding-top: 2px; }
            tr { page-break-inside: avoid; }
            .halaman-kwitansi { page-break-after: always; break-after: page; }
            .kwitansi { width: 100%; font-size: 11pt; }
            .kwitansi td { padding: 3px 2px; vertical-align: top; }
            .kwitansi .rincian-nilai { text-align: right; }
            .kwitansi .total .rincian-nilai { font-weight: bold; border-top: 1px solid #000; border-bottom: 3px double #000; }
            /* Garis menempel pada angka (di elemen dalam), tidak ikut turun bila nama pasien panjang dan barisnya jadi 2 */
            .kwitansi .bayar { text-align: right; vertical-align: top; }
            .kwitansi .bayar span { display: block; border-bottom: 1px solid #000; padding: 0 2px; }
            .kwitansi .garis-bawah { border-bottom: 1px solid #000; }
            .kwitansi .ttd-nama { text-decoration: underline; }
        </style>
    </head>
    <body>
        <script type="text/javascript">
            window.onload = function() { window.print(); }
        </script>

    <?php
        $usere      = trim(isset($_GET['usere']))?trim($_GET['usere']):NULL;
        $passwordte = trim(isset($_GET['passwordte']))?trim($_GET['passwordte']):NULL;
        if((USERHYBRIDWEB==$usere)&&(PASHYBRIDWEB==$passwordte)){
            $petugas        = validTeks4(str_replace("_"," ",$_GET['petugas']),20);
            $tanggal        = validTeks4(str_replace("_"," ",$_GET['tanggal']),20);
            $norawat        = isset($_GET['norawat'])?validTeks4($_GET['norawat'],20):"";
            if($norawat==""){
                $nonota     = str_replace(": ","",getOne("select temp2 from temporary_bayar_ranap where temp1='No.Nota'"));
                $norawat    = getOne("select no_rawat from nota_inap where no_nota='".addslashes($nonota)."'");
            }
            $PNG_TEMP_DIR   = dirname(__FILE__).DIRECTORY_SEPARATOR.'temp'.DIRECTORY_SEPARATOR;
            $PNG_WEB_DIR    = 'temp/';
            if (!file_exists($PNG_TEMP_DIR)) mkdir($PNG_TEMP_DIR);

            if(($norawat!="")&&(getOne("select count(no_rawat) from reg_periksa where no_rawat='".addslashes($norawat)."'")>0)){
                $nr          = addslashes($norawat);
                // Rawat gabung ibu & bayi: tagihan bayi ikut dihitung seperti di billing
                $daftarrawat = array($nr);
                $hasilbayi   = bukaquery("select no_rawat2 from ranap_gabung where no_rawat='$nr'");
                while($bayi = mysqli_fetch_array($hasilbayi)){
                    $daftarrawat[] = addslashes($bayi['no_rawat2']);
                }
                $inrawat     = "'".implode("','",$daftarrawat)."'";

                $setting     = mysqli_fetch_array(bukaquery("select setting.nama_instansi,setting.alamat_instansi,setting.kabupaten,setting.propinsi,setting.kontak,setting.email,setting.logo from setting"));
                $setnota     = mysqli_fetch_array(bukaquery("select tampilkan_administrasi_di_billingranap,tampilkan_ppnobat_ranap from set_nota"));
                $pasien      = mysqli_fetch_array(bukaquery("select pasien.no_rkm_medis,pasien.nm_pasien,pasien.jk,pasien.stts_nikah,reg_periksa.umurdaftar,reg_periksa.sttsumur,reg_periksa.biaya_reg from reg_periksa inner join pasien on reg_periksa.no_rkm_medis=pasien.no_rkm_medis where reg_periksa.no_rawat='$nr'"));
                $kamarakhir  = mysqli_fetch_array(bukaquery("select kamar.kelas,kamar.kd_kamar from kamar_inap inner join kamar on kamar_inap.kd_kamar=kamar.kd_kamar where kamar_inap.no_rawat='$nr' order by kamar_inap.tgl_masuk desc,kamar_inap.jam_masuk desc limit 1"));
                $kelas       = "-";
                if($kamarakhir){
                    $nokamar = preg_replace('/^[A-Za-z]+/','',$kamarakhir['kd_kamar']);
                    $kelas   = preg_replace(array('/\b1$/','/\b2$/','/\b3$/'),array('I','II','III'),trim($kamarakhir['kelas']))." / ".(($nokamar!="")?$nokamar:$kamarakhir['kd_kamar']);
                }

                // Isi temporary_bayar_ranap hanya dipakai bila memang milik pasien ini (No.R.M. sama)
                $rmtemp      = trim(str_replace(":","",getOne("select temp2 from temporary_bayar_ranap where temp1 in ('No.R.M.','No.R.M. Ibu') limit 1")));
                $pakaitemp   = ($rmtemp==$pasien['no_rkm_medis']);

                // Tiap baris: array(tanggal, keterangan, qty, info/dokter, harga, urutan sumber/grup)
                $lab = array(); $ekg = array(); $usg = array(); $radiologi = array(); $obat = array(); $obatok = array(); $medis = array(); $kamar = array();

                // ---------- LABORATORIUM (biaya pemeriksaan + biaya item detail, sama dengan billing) ----------
                $hasil = bukaquery(
                    "select periksa_lab.tgl_periksa as tgl,jns_perawatan_lab.nm_perawatan as nama,count(periksa_lab.kd_jenis_prw) as jml,".
                    "sum(periksa_lab.biaya)+ifnull((select sum(detail_periksa_lab.biaya_item) from detail_periksa_lab where detail_periksa_lab.no_rawat=periksa_lab.no_rawat ".
                    "and detail_periksa_lab.kd_jenis_prw=periksa_lab.kd_jenis_prw and detail_periksa_lab.tgl_periksa=periksa_lab.tgl_periksa),0) as total ".
                    "from periksa_lab inner join jns_perawatan_lab on periksa_lab.kd_jenis_prw=jns_perawatan_lab.kd_jenis_prw ".
                    "where periksa_lab.no_rawat in ($inrawat) group by periksa_lab.no_rawat,periksa_lab.tgl_periksa,periksa_lab.kd_jenis_prw ".
                    "order by periksa_lab.tgl_periksa,min(periksa_lab.jam),jns_perawatan_lab.nm_perawatan");
                while($r = mysqli_fetch_array($hasil)){
                    $lab[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],0);
                }

                // ---------- RADIOLOGI (pemeriksaan EKG & USG dipisah ke kelompok masing-masing) ----------
                $hasil = bukaquery(
                    "select periksa_radiologi.tgl_periksa as tgl,jns_perawatan_radiologi.nm_perawatan as nama,count(periksa_radiologi.kd_jenis_prw) as jml,".
                    "sum(periksa_radiologi.biaya) as total from periksa_radiologi inner join jns_perawatan_radiologi on periksa_radiologi.kd_jenis_prw=jns_perawatan_radiologi.kd_jenis_prw ".
                    "where periksa_radiologi.no_rawat in ($inrawat) group by periksa_radiologi.no_rawat,periksa_radiologi.tgl_periksa,periksa_radiologi.kd_jenis_prw ".
                    "order by periksa_radiologi.tgl_periksa,min(periksa_radiologi.jam),jns_perawatan_radiologi.nm_perawatan");
                while($r = mysqli_fetch_array($hasil)){
                    if(preg_match('/\b(EKG|ECG)\b/i',$r['nama'])){
                        $ekg[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],0);
                    }else if(stripos($r['nama'],'USG')!==false){
                        $usg[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],0);
                    }else{
                        $radiologi[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],0);
                    }
                }

                // ---------- OBAT & BHP ----------
                $ttlobat = 0;
                $hasil = bukaquery(
                    "select detail_pemberian_obat.tgl_perawatan as tgl,databarang.nama_brng as nama,sum(detail_pemberian_obat.jml) as jml,sum(detail_pemberian_obat.total) as total,if(detail_pemberian_obat.kd_bangsal='OK01',1,0) as depook ".
                    "from detail_pemberian_obat inner join databarang on detail_pemberian_obat.kode_brng=databarang.kode_brng where detail_pemberian_obat.no_rawat in ($inrawat) ".
                    "group by detail_pemberian_obat.tgl_perawatan,depook,detail_pemberian_obat.kode_brng order by detail_pemberian_obat.tgl_perawatan,min(detail_pemberian_obat.jam),databarang.nama_brng");
                while($r = mysqli_fetch_array($hasil)){
                    if($r['depook']==1){
                        // input dari depo OK01 -> kelompok Obat, Alkes & BHP Operasi
                        $obatok[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],2);
                    }else{
                        $obat[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],2);
                    }
                    $ttlobat += $r['total'];
                }
                $hasil = bukaquery(
                    "select date(beri_obat_operasi.tanggal) as tgl,obatbhp_ok.nm_obat as nama,sum(beri_obat_operasi.jumlah) as jml,sum(beri_obat_operasi.hargasatuan*beri_obat_operasi.jumlah) as total ".
                    "from beri_obat_operasi inner join obatbhp_ok on beri_obat_operasi.kd_obat=obatbhp_ok.kd_obat where beri_obat_operasi.no_rawat in ($inrawat) ".
                    "group by date(beri_obat_operasi.tanggal),beri_obat_operasi.kd_obat order by tgl,nama");
                while($r = mysqli_fetch_array($hasil)){
                    $obatok[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],3);
                }
                $hasil = bukaquery(
                    "select resep_pulang.tanggal as tgl,databarang.nama_brng as nama,sum(resep_pulang.jml_barang) as jml,sum(resep_pulang.total) as total ".
                    "from resep_pulang inner join databarang on resep_pulang.kode_brng=databarang.kode_brng where resep_pulang.no_rawat in ($inrawat) ".
                    "group by resep_pulang.tanggal,resep_pulang.kode_brng order by resep_pulang.tanggal,min(resep_pulang.jam),databarang.nama_brng");
                while($r = mysqli_fetch_array($hasil)){
                    $obat[] = array($r['tgl'],$r['nama'],qtyNota($r['jml']),"",$r['total'],4);
                }
                $ttlretur = 0;
                foreach($daftarrawat as $rw){
                    $hasil = bukaquery(
                        "select returjual.tgl_retur as tgl,databarang.nama_brng as nama,sum(detreturjual.jml_retur) as jml,sum(detreturjual.subtotal) as total,if(returjual.kd_bangsal='OK01',1,0) as depook ".
                        "from detreturjual inner join databarang on detreturjual.kode_brng=databarang.kode_brng inner join returjual on returjual.no_retur_jual=detreturjual.no_retur_jual ".
                        "where returjual.no_retur_jual like '%".$rw."%' group by returjual.tgl_retur,depook,databarang.kode_brng order by returjual.tgl_retur,databarang.nama_brng");
                    while($r = mysqli_fetch_array($hasil)){
                        if($r['depook']==1){
                            $obatok[] = array($r['tgl'],"Retur ".$r['nama'],qtyNota(-1*$r['jml']),"",-1*$r['total'],5);
                        }else{
                            $obat[] = array($r['tgl'],"Retur ".$r['nama'],qtyNota(-1*$r['jml']),"",-1*$r['total'],5);
                        }
                        $ttlretur -= $r['total'];
                    }
                }
                $obatlangsung = getOne("select ifnull(sum(besar_tagihan),0) from tagihan_obat_langsung where no_rawat in ($inrawat)");
                if($obatlangsung>0){
                    $obat[] = array("9999-12-31","Obat & BHP Langsung","1","",$obatlangsung,6);
                }
                if(($setnota['tampilkan_ppnobat_ranap']=="Yes")&&(($ttlobat+$ttlretur)>0)){
                    $obat[] = array("9999-12-31","PPN Obat","","",round(($ttlobat+$ttlretur)*0.11),7);
                }

                // ---------- TINDAKAN (ralan & ranap, dokter/perawat) + OPERASI ----------
                // Diurutkan tanggal lalu grup (1 ralan/UGD, 2 ranap, 3 operasi) agar tindakan UGD & ranap di hari yang sama tidak bercampur
                $hasil = bukaquery(
                    "select * from (".
                    "select rawat_jl_dr.tgl_perawatan as tgl,min(rawat_jl_dr.jam_rawat) as jam,1 as urut,jns_perawatan.nm_perawatan as nama,jns_perawatan.kd_kategori as kategori,dokter.nm_dokter as dokter,count(*) as jml,sum(rawat_jl_dr.biaya_rawat) as total ".
                    "from rawat_jl_dr inner join jns_perawatan on rawat_jl_dr.kd_jenis_prw=jns_perawatan.kd_jenis_prw inner join dokter on rawat_jl_dr.kd_dokter=dokter.kd_dokter ".
                    "where rawat_jl_dr.no_rawat in ($inrawat) group by rawat_jl_dr.tgl_perawatan,rawat_jl_dr.kd_jenis_prw,rawat_jl_dr.kd_dokter ".
                    "union all ".
                    "select rawat_jl_drpr.tgl_perawatan,min(rawat_jl_drpr.jam_rawat),1,jns_perawatan.nm_perawatan,jns_perawatan.kd_kategori,dokter.nm_dokter,count(*),sum(rawat_jl_drpr.biaya_rawat) ".
                    "from rawat_jl_drpr inner join jns_perawatan on rawat_jl_drpr.kd_jenis_prw=jns_perawatan.kd_jenis_prw inner join dokter on rawat_jl_drpr.kd_dokter=dokter.kd_dokter ".
                    "where rawat_jl_drpr.no_rawat in ($inrawat) group by rawat_jl_drpr.tgl_perawatan,rawat_jl_drpr.kd_jenis_prw,rawat_jl_drpr.kd_dokter ".
                    "union all ".
                    "select rawat_jl_pr.tgl_perawatan,min(rawat_jl_pr.jam_rawat),1,jns_perawatan.nm_perawatan,jns_perawatan.kd_kategori,'',count(*),sum(rawat_jl_pr.biaya_rawat) ".
                    "from rawat_jl_pr inner join jns_perawatan on rawat_jl_pr.kd_jenis_prw=jns_perawatan.kd_jenis_prw ".
                    "where rawat_jl_pr.no_rawat in ($inrawat) group by rawat_jl_pr.tgl_perawatan,rawat_jl_pr.kd_jenis_prw ".
                    "union all ".
                    "select rawat_inap_dr.tgl_perawatan,min(rawat_inap_dr.jam_rawat),2,jns_perawatan_inap.nm_perawatan,jns_perawatan_inap.kd_kategori,dokter.nm_dokter,count(*),sum(rawat_inap_dr.biaya_rawat) ".
                    "from rawat_inap_dr inner join jns_perawatan_inap on rawat_inap_dr.kd_jenis_prw=jns_perawatan_inap.kd_jenis_prw inner join dokter on rawat_inap_dr.kd_dokter=dokter.kd_dokter ".
                    "where rawat_inap_dr.no_rawat in ($inrawat) group by rawat_inap_dr.tgl_perawatan,rawat_inap_dr.kd_jenis_prw,rawat_inap_dr.kd_dokter ".
                    "union all ".
                    "select rawat_inap_drpr.tgl_perawatan,min(rawat_inap_drpr.jam_rawat),2,jns_perawatan_inap.nm_perawatan,jns_perawatan_inap.kd_kategori,dokter.nm_dokter,count(*),sum(rawat_inap_drpr.biaya_rawat) ".
                    "from rawat_inap_drpr inner join jns_perawatan_inap on rawat_inap_drpr.kd_jenis_prw=jns_perawatan_inap.kd_jenis_prw inner join dokter on rawat_inap_drpr.kd_dokter=dokter.kd_dokter ".
                    "where rawat_inap_drpr.no_rawat in ($inrawat) group by rawat_inap_drpr.tgl_perawatan,rawat_inap_drpr.kd_jenis_prw,rawat_inap_drpr.kd_dokter ".
                    "union all ".
                    "select rawat_inap_pr.tgl_perawatan,min(rawat_inap_pr.jam_rawat),2,jns_perawatan_inap.nm_perawatan,jns_perawatan_inap.kd_kategori,'',count(*),sum(rawat_inap_pr.biaya_rawat) ".
                    "from rawat_inap_pr inner join jns_perawatan_inap on rawat_inap_pr.kd_jenis_prw=jns_perawatan_inap.kd_jenis_prw ".
                    "where rawat_inap_pr.no_rawat in ($inrawat) group by rawat_inap_pr.tgl_perawatan,rawat_inap_pr.kd_jenis_prw ".
                    "union all ".
                    "select date(operasi.tgl_operasi),min(time(operasi.tgl_operasi)),3,'Jasa Tim Bedah','',ifnull(dokter.nm_dokter,''),count(*),sum(".
                    "operasi.biayaoperator1+operasi.biayaoperator2+operasi.biayaoperator3+operasi.biayaasisten_operator1+operasi.biayaasisten_operator2+operasi.biayaasisten_operator3+operasi.biayainstrumen+operasi.biayadokter_anak+operasi.biayaperawaat_resusitas+operasi.biayabidan+operasi.biayabidan2+operasi.biayabidan3+operasi.biayaperawat_luar+operasi.biaya_omloop+operasi.biaya_omloop2+operasi.biaya_omloop3+operasi.biaya_omloop4+operasi.biaya_omloop5+operasi.biaya_dokter_pjanak+operasi.biaya_dokter_umum) ".
                    "from operasi left join dokter on operasi.operator1=dokter.kd_dokter where operasi.no_rawat in ($inrawat) ".
                    "group by date(operasi.tgl_operasi),operasi.operator1 having sum(operasi.biayaoperator1+operasi.biayaoperator2+operasi.biayaoperator3+operasi.biayaasisten_operator1+operasi.biayaasisten_operator2+operasi.biayaasisten_operator3+operasi.biayainstrumen+operasi.biayadokter_anak+operasi.biayaperawaat_resusitas+operasi.biayabidan+operasi.biayabidan2+operasi.biayabidan3+operasi.biayaperawat_luar+operasi.biaya_omloop+operasi.biaya_omloop2+operasi.biaya_omloop3+operasi.biaya_omloop4+operasi.biaya_omloop5+operasi.biaya_dokter_pjanak+operasi.biaya_dokter_umum)<>0 ".
                    "union all ".
                    "select date(operasi.tgl_operasi),addtime(min(time(operasi.tgl_operasi)),'00:00:01'),3,'Jasa Tim Anestesi','',ifnull(dokter.nm_dokter,''),count(*),sum(operasi.biayadokter_anestesi+operasi.biayaasisten_anestesi+operasi.biayaasisten_anestesi2) ".
                    "from operasi left join dokter on operasi.dokter_anestesi=dokter.kd_dokter where operasi.no_rawat in ($inrawat) ".
                    "group by date(operasi.tgl_operasi),operasi.dokter_anestesi having sum(operasi.biayadokter_anestesi+operasi.biayaasisten_anestesi+operasi.biayaasisten_anestesi2)<>0 ".
                    ") as tindakan order by tgl,urut,jam,nama");
                $rekapawal = array(); $rekapakhir = array(); $posmedis = array();
                while($r = mysqli_fetch_array($hasil)){
                    list($kelompok,$label,$urutpeta) = petaTindakan($r['nama'],$r['kategori']);
                    $r['dokter'] = dokterTindakan($r['nama'],$r['dokter']);
                    switch($kelompok){
                        case 'EKG':
                            $ekg[] = array($r['tgl'],$label,qtyNota($r['jml']),"",$r['total'],1);
                            break;
                        case 'USG':
                            $usg[] = array($r['tgl'],$label,qtyNota($r['jml']),"",$r['total'],1);
                            break;
                        case 'OBAT':
                            $obat[] = array($r['tgl'],$label,qtyNota($r['jml']),"",$r['total'],1);
                            break;
                        case 'AWAL':
                            tambahRekap($rekapawal,$label,$r['jml'],$r['total'],$urutpeta,$r['nama']);
                            break;
                        case 'AKHIR':
                            tambahRekap($rekapakhir,$label,$r['jml'],$r['total'],$urutpeta,$r['nama']);
                            break;
                        default:
                            // Tindakan sama di tanggal & grup sama digabung; dokter hanya ditulis bila semuanya sama
                            $kunci = $r['tgl']."|".$r['urut']."|".$label;
                            if(isset($posmedis[$kunci])){
                                $p = $posmedis[$kunci];
                                $medis[$p][2] += $r['jml'];
                                $medis[$p][4] += $r['total'];
                                if($medis[$p][3]!==$r['dokter']) $medis[$p][3] = "";
                            }else{
                                $posmedis[$kunci] = count($medis);
                                $medis[] = array($r['tgl'],$label,$r['jml'],$r['dokter'],$r['total'],$r['urut']);
                            }
                    }
                }
                // Pelayanan medis tidak menampilkan jumlah (sesuai format asuransi), kecuali injeksi dan observasi: banyaknya ditulis (RSPK 20261214)
                foreach($medis as $i=>$b){
                    $medis[$i][2] = preg_match('/injek|observasi|nebu/i',$b[1])?qtyNota($b[2]):"";
                }
                $lab  = urutkanTanggal($lab);
                $radiologi = urutkanTanggal($radiologi);
                $ekg  = urutkanTanggal($ekg);
                $usg  = urutkanTanggal($usg);
                $obat = urutkanObat($obat);
                $obatok = urutkanObat($obatok);
                urutkanRekap($rekapawal);
                urutkanRekap($rekapakhir);

                // ---------- Sumber billing ----------
                // Bila billing sudah disimpan, nilai kamar/registrasi/tambahan/potongan diambil dari tabel billing (yang ditagihkan).
                // Bila belum, dari isi layar billing (temporary) milik pasien ini; bila tidak ada juga, dari data transaksi.
                // Tiap baris: no, nm_perawatan, biaya, jumlah, totalbiaya, status
                $barisbilling = array();
                $billingtersimpan = (getOne("select count(no_rawat) from billing where no_rawat='$nr'")>0);
                if($billingtersimpan){
                    $hasil = bukaquery("select no,nm_perawatan,biaya,jumlah,totalbiaya,status from billing where no_rawat='$nr' order by noindex");
                    while($r = mysqli_fetch_array($hasil)){
                        $barisbilling[] = array('no'=>$r['no'],'nm_perawatan'=>$r['nm_perawatan'],'biaya'=>$r['biaya'],'jumlah'=>$r['jumlah'],'totalbiaya'=>$r['totalbiaya'],'status'=>$r['status']);
                    }
                }else if($pakaitemp){
                    $hasil = bukaquery("select temp1,temp2,temp4,temp5,temp7,temp8 from temporary_bayar_ranap where temp8<>'Tagihan' order by no");
                    while($r = mysqli_fetch_array($hasil)){
                        $barisbilling[] = array('no'=>$r['temp1'],'nm_perawatan'=>$r['temp2'],'biaya'=>angkaNota($r['temp4']),'jumlah'=>angkaNota($r['temp5']),'totalbiaya'=>angkaNota($r['temp7']),'status'=>$r['temp8']);
                    }
                }
                $pakaibilling = (count($barisbilling)>0);
                if($pakaibilling){
                    $billingtindakan = array();
                    foreach($barisbilling as $r){
                        if(!in_array($r['status'],array('Ralan Dokter','Ralan Dokter Paramedis','Ralan Paramedis','Ranap Dokter','Ranap Dokter Paramedis','Ranap Paramedis'))){
                            continue;
                        }
                        $k = kunciNama(buangNamaDokter($r['nm_perawatan']));
                        if(!isset($billingtindakan[$k])) $billingtindakan[$k] = array(0,0);
                        $billingtindakan[$k][0] += $r['jumlah'];
                        $billingtindakan[$k][1] += $r['totalbiaya'];
                    }
                    rekapDariBilling($rekapawal,$billingtindakan);
                    rekapDariBilling($rekapakhir,$billingtindakan);
                }

                // ---------- KAMAR ----------
                $infokamar = array();
                $hasil = bukaquery(
                    "select kamar_inap.kd_kamar,bangsal.nm_bangsal,kamar_inap.trf_kamar,kamar_inap.lama,kamar_inap.ttl_biaya,kamar_inap.tgl_masuk,".
                    "if(kamar_inap.tgl_keluar='0000-00-00',current_date(),kamar_inap.tgl_keluar) as tgl_keluar from kamar_inap ".
                    "inner join kamar on kamar_inap.kd_kamar=kamar.kd_kamar inner join bangsal on kamar.kd_bangsal=bangsal.kd_bangsal ".
                    "where kamar_inap.no_rawat='$nr' order by kamar_inap.tgl_masuk,kamar_inap.jam_masuk");
                $jmlkamar = mysqli_num_rows($hasil);
                $tglmasuk = ""; $tglkeluar = "";
                while($r = mysqli_fetch_array($hasil)){
                    if(($tglmasuk=="")||($r['tgl_masuk']<$tglmasuk)) $tglmasuk = $r['tgl_masuk'];
                    if($r['tgl_keluar']>$tglkeluar) $tglkeluar = $r['tgl_keluar'];
                    $k = kunciNama($r['kd_kamar'].", ".$r['nm_bangsal']);
                    if(isset($infokamar[$k])){
                        if($r['tgl_masuk']<$infokamar[$k][1])  $infokamar[$k][1] = $r['tgl_masuk'];
                        if($r['tgl_keluar']>$infokamar[$k][2]) $infokamar[$k][2] = $r['tgl_keluar'];
                    }else{
                        $infokamar[$k] = array($r['nm_bangsal'],$r['tgl_masuk'],$r['tgl_keluar']);
                    }
                    if(!$pakaibilling){
                        $kamar[] = array("span",labelKamar($r['tgl_masuk'],$r['tgl_keluar'],($jmlkamar>1)?$r['nm_bangsal']:""),qtyNota($r['lama']),"hari @ ".rpNota($r['trf_kamar']),$r['ttl_biaya'],0);
                        $sekali = bukaquery("select nama_biaya,besar_biaya from biaya_sekali where kd_kamar='".addslashes($r['kd_kamar'])."' order by nama_biaya");
                        while($s = mysqli_fetch_array($sekali)){
                            $kamar[] = array("span",$s['nama_biaya'],"","",$s['besar_biaya'],0);
                        }
                        $harian = bukaquery("select nama_biaya,besar_biaya,jml from biaya_harian where kd_kamar='".addslashes($r['kd_kamar'])."' order by nama_biaya");
                        while($h = mysqli_fetch_array($harian)){
                            $kamar[] = array("span",$h['nama_biaya'],qtyNota($h['jml']*$r['lama']),"hari @ ".rpNota($h['besar_biaya']),$h['jml']*$h['besar_biaya']*$r['lama'],0);
                        }
                    }
                }

                // ---------- Registrasi (awal Pelayanan Medis) & biaya penutup (bagian Total Biaya-Biaya) ----------
                $registrasi = array(); $penutup = array();
                if($pakaibilling){
                    foreach($barisbilling as $r){
                        if(!in_array($r['status'],array('Registrasi','Kamar','Harian','Tambahan','Potongan','Service'))||($r['totalbiaya']==0)){
                            continue;
                        }
                        $nama = trim(str_replace("`","'",$r['nm_perawatan']));
                        switch($r['status']){
                            case 'Registrasi':
                                $registrasi[] = array("span","Pendaftaran","","",$r['totalbiaya'],0);
                                break;
                            case 'Kamar':
                            case 'Harian':
                                $dasar = trim(str_replace(array(" (Ibu)"," (Bayi)"),"",$nama));
                                if(($r['status']=='Kamar')&&isset($infokamar[kunciNama($dasar)])){
                                    $ik    = $infokamar[kunciNama($dasar)];
                                    $label = labelKamar($ik[1],$ik[2],($jmlkamar>1)?$ik[0]:"");
                                    if($nama!=$dasar) $label .= " ".trim(substr($nama,strlen($dasar)));
                                    $kamar[] = array("span",$label,qtyNota($r['jumlah']),"hari @ ".rpNota($r['biaya']),$r['totalbiaya'],0);
                                }else if($r['status']=='Harian'){
                                    $kamar[] = array("span",$nama,qtyNota($r['jumlah']),"hari @ ".rpNota($r['biaya']),$r['totalbiaya'],0);
                                }else{
                                    $kamar[] = array("span",$nama,"","",$r['totalbiaya'],0);
                                }
                                break;
                            case 'Service':
                                $penutup[] = array(trim($r['no']),$r['totalbiaya']);
                                break;
                            default:
                                // Tambahan & Potongan
                                if(($r['status']=='Tambahan')&&preg_match($TAMBAHAN_OBAT_OK,$nama)){
                                    $obatok[] = array(tanggalTambahan($inrawat,$nama),$nama,"1","",$r['totalbiaya'],8);
                                }else if(($r['status']=='Tambahan')&&(($grup = grupTambahan($inrawat,$nama))!="")){ // RSPK 20261228: tanggal diisi -> masuk grup tanggalnya
                                    // 1 = bukan barang stok, jadi tidak ikut didiskon
                                    $brs = array(tanggalIsian($inrawat,$nama),rapiNamaObat($nama),"","",$r['totalbiaya'],($grup!="MEDIS")?1:2,0,false);
                                    if($grup=="MEDIS"){ $medis[] = $brs; }else{ $obat[] = $brs; }
                                }else if(($r['status']=='Tambahan')&&preg_match($TAMBAHAN_PA,$nama)){
                                    $medis[] = array(tanggalTambahan($inrawat,$nama),$nama,"","",$r['totalbiaya'],2);
                                }else{
                                    $penutup[] = array($nama,$r['totalbiaya']);
                                }
                        }
                    }
                }else{
                    if(($setnota['tampilkan_administrasi_di_billingranap']=="Yes")&&($pasien['biaya_reg']>0)){
                        $registrasi[] = array("span","Pendaftaran","","",$pasien['biaya_reg'],0);
                    }
                    $hasil = bukaquery("select nama_biaya,besar_biaya from tambahan_biaya where no_rawat in ($inrawat)");
                    while($r = mysqli_fetch_array($hasil)){
                        if(preg_match($TAMBAHAN_OBAT_OK,$r['nama_biaya'])){
                            $obatok[] = array(tanggalTambahan($inrawat,$r['nama_biaya']),trim($r['nama_biaya']),"1","",$r['besar_biaya'],8);
                        }else if((($grup = grupTambahan($inrawat,$r['nama_biaya']))!="")){ // RSPK 20261228: tanggal diisi -> masuk grup tanggalnya
                            // 1 = bukan barang stok, jadi tidak ikut didiskon
                            $brs = array(tanggalIsian($inrawat,$r['nama_biaya']),rapiNamaObat(trim($r['nama_biaya'])),"","",$r['besar_biaya'],($grup!="MEDIS")?1:2,0,false);
                            if($grup=="MEDIS"){ $medis[] = $brs; }else{ $obat[] = $brs; }
                        }else if(preg_match($TAMBAHAN_PA,$r['nama_biaya'])){
                            $medis[] = array(tanggalTambahan($inrawat,$r['nama_biaya']),trim($r['nama_biaya']),"","",$r['besar_biaya'],2);
                        }else{
                            $penutup[] = array(trim($r['nama_biaya']),$r['besar_biaya']);
                        }
                    }
                    if($pakaitemp){
                        $hasil = bukaquery("select temp1,temp7 from temporary_bayar_ranap where temp8='Service' order by no");
                        while($t = mysqli_fetch_array($hasil)){
                            if(angkaNota($t['temp7'])!=0) $penutup[] = array(trim($t['temp1']),angkaNota($t['temp7']));
                        }
                    }
                    $hasil = bukaquery("select nama_pengurangan,besar_pengurangan from pengurangan_biaya where no_rawat in ($inrawat)");
                    while($r = mysqli_fetch_array($hasil)){
                        $penutup[] = array(trim($r['nama_pengurangan']),-1*$r['besar_pengurangan']);
                    }
                }
                leburPotonganMaterai($obat,$penutup);

                // Pelayanan Medis: Pendaftaran & biaya UGD di atas (tanpa tanggal), lalu tindakan per tanggal
                $awalmedis = $registrasi;
                foreach($rekapawal as $nama=>$v){
                    $awalmedis[] = array("span",$nama,"","",$v[1],0);
                }
                $medis = urutkanMedis($medis); // RSPK 20261208: per tanggal, urutan kelompok, lalu nama
                $medis = array_merge($awalmedis,$medis);

                // Baris setelah "Total Biaya-Biaya": Administrasi (KP026), lalu tambahan/service/potongan
                $akhir = array();
                foreach($rekapakhir as $nama=>$v){
                    $akhir[] = array($nama,$v[1]);
                }
                // RSPK 20261208: materai di bawah Administrasi
                $materai = array();
                keluarkanMaterai($obat,$materai); keluarkanMaterai($obatok,$materai);
                foreach($materai as $m){
                    if(round($m[1])!=0) $akhir[] = array($m[0],$m[1]);
                }
                foreach($penutup as $i=>$p) $penutup[$i][0] = rapiNamaObat($p[0]); // RSPK 20261219: nama Tambahan Biaya huruf besar semua dirapikan
                $akhir = array_merge($akhir,$penutup);

                // Operasi: Biaya Sewa Kamar Operasi di bagian kamar (alat, sewa OK, akomodasi, bagian RS, sarpras)
                $hasil = bukaquery("select date(operasi.tgl_operasi) as tgl,sum(operasi.biayaalat+operasi.biayasewaok+operasi.akomodasi+operasi.bagian_rs+operasi.biayasarpras) as total from operasi ".
                    "where operasi.no_rawat in ($inrawat) group by date(operasi.tgl_operasi) order by tgl");
                while($r = mysqli_fetch_array($hasil)){
                    if($r['total']!=0) $kamar[] = array("span","Biaya Sewa Kamar Operasi Tgl ".tglNota($r['tgl']),"","",$r['total'],0);
                }

                // BHP Operasi (RSPK 20261219): barang depo OK01 (retur ikut dikurangkan), paket obat/BHP operasi dan Sevoflurane
                // dari Biaya Tambahan dicetak sebagai judul tebal "BHP Operasi" di akhir tanggalnya (setelah infus, alkes/BHP,
                // injeksi & obat lain), diikuti rincian item beserta harganya. Judul tanpa harga agar total tidak dobel.
                $obatok = urutkanObat($obatok);
                $bhpok = array();
                foreach($obatok as $b){
                    $bhpok[$b[0]][] = $b;
                }
                ksort($bhpok);
                $obatok = array();
                $obat = rapiDaftarObat(urutkanObat($obat));
                foreach($bhpok as $t=>$isi) $bhpok[$t] = rapiDaftarObat($isi);
                $susun = array();
                foreach($obat as $b){
                    foreach(array_keys($bhpok) as $t){
                        if($t>=$b[0]) break;
                        $susun[] = array($t,"BHP Operasi","","",null,9,0,false,true);
                        foreach($bhpok[$t] as $o) $susun[] = array($t,$o[1],$o[2],$o[3],$o[4],9,0,false,false,true);
                        unset($bhpok[$t]);
                    }
                    $susun[] = $b;
                }
                foreach($bhpok as $t=>$isi){
                    $susun[] = array($t,"BHP Operasi","","",null,9,0,false,true);
                    foreach($isi as $o) $susun[] = array($t,$o[1],$o[2],$o[3],$o[4],9,0,false,false,true);
                }
                $obat = $susun;
                // Jasa Tim Bedah / Anestesi tanpa jumlah, hanya nama dokter
                foreach($medis as $i=>$b){
                    if(preg_match('/^Jasa Tim /',$b[1])) $medis[$i][2] = "";
                }

                // ---------- Susun bagian ----------
                $bagian = array();
                if(count($kamar)>0)     $bagian[] = array("",$kamar,false);
                if(count($lab)>0)       $bagian[] = array("Laboratorium",$lab,false);
                if(count($ekg)>0)       $bagian[] = array("EKG",$ekg,false);
                if(count($usg)>0)       $bagian[] = array("USG",$usg,false);
                if(count($radiologi)>0) $bagian[] = array("Radiologi",$radiologi,false);
                if(count($obat)>0)      $bagian[] = array("Obat-obatan & Alkes",$obat,false);
                if(count($medis)>0)     $bagian[] = array("Pelayanan Medis",$medis,true);

                $totalbiaya = 0;
                foreach($bagian as $b) foreach($b[1] as $x) $totalbiaya += (float)$x[4];
                $totaltagihan = $totalbiaya;
                foreach($akhir as $x) $totaltagihan += (float)$x[1];

                // Samakan dengan total billing bila ada selisih (mis. tambahan per item, kamar bayi, tarif berubah setelah disimpan).
                // Acuan: billing yang sudah disimpan; bila belum disimpan, TOTAL TAGIHAN di layar billing (temporary).
                $totalacuan = null;
                if($billingtersimpan){
                    $totalacuan = getOne("select ifnull(sum(totalbiaya),0) from billing where no_rawat='$nr' and status<>'Tagihan'");
                }else if($pakaitemp){
                    $tagihantemp = getOne("select temp7 from temporary_bayar_ranap where temp1='TOTAL TAGIHAN' limit 1");
                    if(trim(strip_tags($tagihantemp))!=''){
                        $totalacuan = angkaNota($tagihantemp);
                    }
                }
                if($totalacuan!==null){
                    $selisih = round($totalacuan-$totaltagihan);
                    if(abs($selisih)>=1){
                        $akhir[] = array("Penyesuaian Tagihan",$selisih);
                        $totaltagihan += $selisih;
                    }
                }

                // ===================== Cetak =====================
                // Kop surat; $identitas = baris array(label, isi) di sisi kanan
                $cetakKop = function($identitas) use ($setting){
                    $baris = "";
                    foreach($identitas as $i=>$d){
                        $baris .= "<tr><td".(($i==0)?" width='80'":"").">".$d[0]."</td><td>: ".isiNota($d[1])."</td></tr>";
                    }
                    echo "
                    <table width='100%' class='kop' border='0'>
                        <tr>
                            <td width='15%' rowspan='4'><img width='80' height='80' src='data:image/jpeg;base64,".base64_encode($setting['logo'])."'/></td>
                            <td width='45%' class='rs'>".isiNota(strtoupper($setting['nama_instansi']))."</td>
                            <td width='40%' rowspan='4'>
                                <table class='identitas' border='0'>".$baris."</table>
                            </td>
                        </tr>
                        <tr><td class='alamat'>".isiNota($setting['alamat_instansi']).", ".isiNota($setting['kabupaten'])."</td></tr>
                        <tr><td class='alamat'>Telp : ".isiNota($setting['kontak'])."</td></tr>
                        <tr><td class='alamat'>Email : ".isiNota($setting['email'])."</td></tr>
                    </table>
                    <div class='garis-kop'></div>";
                };

                // ---------- Halaman 1: KWITANSI ----------
                if($TAMPILKAN_KWITANSI){
                    // Tanggal kwitansi = tanggal nota inap tersimpan; bila belum disimpan pakai hari ini
                    $nota   = mysqli_fetch_array(bukaquery("select tanggal,jam from nota_inap where no_rawat='$nr'"));
                    $tglkw  = ($nota&&!empty($nota['tanggal']))?$nota['tanggal']:date('Y-m-d');
                    $jamkw  = ($nota&&!empty($nota['jam']))?$nota['jam']:date('H:i:s');
                    // Nomor urut = urutan nota rawat inap penjamin (asuransi) yang sama pada bulan tersebut
                    $kdpj   = addslashes(getOne("select kd_pj from reg_periksa where no_rawat='$nr'"));
                    $urutkw = getOne("select count(nota_inap.no_rawat) from nota_inap inner join reg_periksa on nota_inap.no_rawat=reg_periksa.no_rawat ".
                              "where reg_periksa.kd_pj='$kdpj' and nota_inap.tanggal between '".date('Y-m-01',strtotime($tglkw))."' and '$tglkw' ".
                              "and concat(nota_inap.tanggal,' ',nota_inap.jam)<='$tglkw $jamkw'");
                    if(!$nota) $urutkw++;
                    $romawi = array(1=>"I","II","III","IV","V","VI","VII","VIII","IX","X","XI","XII");
                    $nokw   = str_pad(max(1,$urutkw),3,"0",STR_PAD_LEFT)."/".$KODE_KWITANSI."/".$romawi[(int)date('n',strtotime($tglkw))]."/".date('Y',strtotime($tglkw));
                    // No. Kwitansi yang diubah petugas di billing ranap (Java) menggantikan nomor otomatis
                    $nokwinput = isset($_GET['nokw'])?trim(substr($_GET['nokw'],0,50)):"";
                    if($nokwinput!="") $nokw = $nokwinput;
                    $namapasien  = namaKwitansi($pasien);
                    $namapetugas = getOne("select petugas.nama from petugas where petugas.nip='".addslashes($petugas)."'");
                    if($namapetugas=="") $namapetugas = "Admin Utama";
                    // RSPK: QR verifikasi tanda tangan petugas (billing/qrnota.php); tanpa token sah baris tetap kosong seperti dulu
                    $barisqr = "<tr><td colspan='5' style='height:70px'>&nbsp;</td></tr>";
                    if(tokenQRNota()!==""){
                        $fileqr = $PNG_TEMP_DIR.'kw.png';
                        qrNotaPng("Ditandatangani secara elektronik oleh ".$namapetugas."\n".tglNota($tglkw), $fileqr, 'L', 3, 1);
                        $barisqr = "<tr><td colspan='3' style='height:".(UKURAN_QR_NOTA+4)."px;padding:2px'><img width='".UKURAN_QR_NOTA."' height='".UKURAN_QR_NOTA."' src='".$PNG_WEB_DIR.basename($fileqr)."'/></td><td colspan='2'>&nbsp;</td></tr>";
                    }

                    // Rincian: subtotal tiap bagian nota, lalu baris Total Biaya-Biaya (administrasi, meterai, dll.) apa adanya
                    $rinciankw = array();
                    foreach($bagian as $b){
                        $subtotal = 0;
                        foreach($b[1] as $x) $subtotal += (float)$x[4];
                        $rinciankw[] = array(($b[0]==="")?$LABEL_KAMAR_KWITANSI:$b[0],$subtotal);
                    }
                    foreach($akhir as $x){
                        if(round($x[1])!=0) $rinciankw[] = array($x[0],$x[1]);
                    }

                    // Uang muka = deposit pasien (sama dengan uang deposit di billing ranap)
                    $uangmuka = array(); $ttluangmuka = 0;
                    if($UANG_MUKA_KWITANSI){
                        $hasil = bukaquery("select date(tgl_deposit) as tgl,sum(besar_deposit) as besar from deposit where no_rawat='$nr' group by date(tgl_deposit) order by tgl");
                        while($d = mysqli_fetch_array($hasil)){
                            if($d['besar']==0) continue;
                            $uangmuka[]   = $d;
                            $ttluangmuka += $d['besar'];
                        }
                    }
                    $adauangmuka = (count($uangmuka)>0);

                    echo "<div class='halaman-kwitansi'>";
                    $cetakKop(array(array("No. Kwitansi",$nokw),array("Tanggal",tglNota($tglkw)),array("No. RM",$pasien['no_rkm_medis'])));
                    echo "
                    <table class='kwitansi' border='0'>
                        <col width='16%'/><col width='26%'/><col width='16%'/><col width='20%'/><col width='22%'/>
                        <tr><td colspan='5'>Terima dari : ".isiNota($namapasien)."</td></tr>
                        <tr><td colspan='5'>Terbilang &nbsp;&nbsp;: # ".terbilangNota($totaltagihan)." Rupiah #</td></tr>
                        <tr><td colspan='5'>&nbsp;</td></tr>
                        <tr>
                            <td colspan='3'>Pembayaran Biaya Rawat Inap Pasien ".isiNota($AN_KWITANSI.$namapasien)."</td>
                            <td class='bayar'><span>".rpNota($totaltagihan)."</span></td>
                            <td></td>
                        </tr>
                        <tr><td colspan='5'>&nbsp;</td></tr>
                        <tr><td colspan='5' class='garis-bawah'>&nbsp;</td></tr>
                        <tr><td colspan='5'>Rincian :</td></tr>";
                    foreach($rinciankw as $r){
                        echo "<tr><td colspan='2'>".isiNota($r[0])."</td><td class='rincian-nilai'>".rpNota($r[1])."</td><td colspan='2'></td></tr>";
                    }
                    echo "
                        <tr><td colspan='5' class='garis-bawah'>&nbsp;</td></tr>
                        <tr class='total'><td></td><td>Total</td><td class='rincian-nilai'>".rpNota($totaltagihan)."</td><td colspan='2'></td></tr>";
                    if($adauangmuka){
                        foreach($uangmuka as $d){
                            echo "<tr><td></td><td>Uang Muka Tgl ".tglNota($d['tgl'])."</td><td class='rincian-nilai'>".rpNota($d['besar'])."</td><td colspan='2'></td></tr>";
                        }
                        echo "<tr class='total'><td></td><td><b>Total Yang Dibayar</b></td><td class='rincian-nilai'>".rpNota($totaltagihan-$ttluangmuka)."</td><td colspan='2'></td></tr>";
                    }
                    echo "
                        <tr><td colspan='5'>&nbsp;</td></tr>
                        <tr><td colspan='5'>".isiNota($KOTA_KWITANSI).", ".tglPanjangNota($tglkw)."</td></tr>
                        ".$barisqr."
                        <tr><td colspan='3' class='ttd-nama'>".isiNota($namapetugas)."</td><td colspan='2'".(($TTD_KANAN_KWITANSI!="")?" class='ttd-nama'":"").">".isiNota($TTD_KANAN_KWITANSI)."</td></tr>
                        <tr><td colspan='5'>".isiNota($JABATAN_KWITANSI)."</td></tr>
                    </table>
                    </div>";
                }

                // ---------- Halaman 2: NOTA PERINCIAN ----------
                $cetakKop(array(array("No. RM",$pasien['no_rkm_medis']),array("Nama",$pasien['nm_pasien']),array("Kelas",$kelas)));
                echo "
                <table class='rincian' border='0'>
                    <col width='16%'/><col width='34%'/><col width='4%'/><col width='30%'/><col width='16%'/>
                    <tr><td colspan='5'>Perincian :</td></tr>";

                foreach($bagian as $b){
                    list($html,$subtotal) = cetakBagian($b[0],$b[1],$b[2]);
                    echo $html;
                }

                // ---------- Total Biaya-Biaya ----------
                echo "<tr class='judul-bagian'><td colspan='5'>Total Biaya-Biaya</td></tr>".kepalaTabel()."
                      <tr><td colspan='5'>Total Biaya".(($tglmasuk!="")?" tgl ".tglNota($tglmasuk)." - ".tglNota($tglkeluar):"")." :</td></tr>
                      <tr><td></td><td>Total Biaya-Biaya</td><td colspan='2'></td><td class='kanan'>".rpNota($totalbiaya)."</td></tr>";
                foreach($akhir as $x){
                    echo "<tr><td></td><td>".isiNota($x[0])."</td><td colspan='2'></td><td class='kanan'>".rpNota($x[1])."</td></tr>";
                }
                echo "<tr class='spasi'><td colspan='5'></td></tr>
                      <tr class='baris-total'><td></td><td colspan='3' class='tebal'>TOTAL TAGIHAN</td><td class='tebal kanan'>".rpNota($totaltagihan)."</td></tr>
                </table>";

                if($TAMPILKAN_TTD){
                    echo "<br/><br/>
                    <table width='100%' class='ttd' border='0'>
                        <tr><td width='40%'>&nbsp;</td><td width='20%'></td><td width='40%'>".isiNota(getOne("select setting.kabupaten from setting")).", ".isiNota($tanggal)."</td></tr>
                        <tr><td>Pasien/Keluarga</td><td></td><td>Kasir/Admin Ranap</td></tr>
                        <tr><td><br/><br/><br/>( ............................. )</td><td></td><td>";
                    $namapetugas = getOne("select petugas.nama from petugas where petugas.nip='".addslashes($petugas)."'");
                    $filename    = $PNG_TEMP_DIR.$petugas.'.png';
                    if($namapetugas!=""){
                        qrNotaPng("Dikeluarkan di ".$setting["nama_instansi"].", Kabupaten/Kota ".$setting["kabupaten"]."\nDitandatangani secara elektronik oleh ".$namapetugas."\nID  ".getOne3("select ifnull(sha1(sidikjari.sidikjari),'".$petugas."') from sidikjari inner join pegawai on pegawai.id=sidikjari.id where pegawai.nik='".$petugas."'",$petugas)."\n".$tanggal, $filename, 'L', 4, 2);
                        echo "<img width='".(tokenQRNota()!==""?UKURAN_QR_NOTA:"50")."' height='".(tokenQRNota()!==""?UKURAN_QR_NOTA:"50")."' src='".$PNG_WEB_DIR.basename($filename)."'/><br>( ".isiNota($namapetugas)." )";
                    }else{
                        qrNotaPng("Dikeluarkan di ".$setting["nama_instansi"].", Kabupaten/Kota ".$setting["kabupaten"]."\nDitandatangani secara elektronik oleh Admin Utama\nID ADMIN\n".$tanggal, $filename, 'L', 4, 2);
                        echo "<img width='".(tokenQRNota()!==""?UKURAN_QR_NOTA:"50")."' height='".(tokenQRNota()!==""?UKURAN_QR_NOTA:"50")."' src='".$PNG_WEB_DIR.basename($filename)."'/><br>( Admin Utama )";
                    }
                    echo "</td></tr></table>";
                }
            } else {echo "<font color='333333' size='1' face='Arial'><b>Data Billing masih kosong !</b></font>";}
        }else{
            exit(header("Location:../index.php"));
        }
    ?>

    </body>
</html>
