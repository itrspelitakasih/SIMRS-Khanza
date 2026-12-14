@echo off
rem ============================================================================
rem  Peluncur Service SatuSehat RS Pelita Kasih (kirim data SatuSehat otomatis)
rem  - Jalankan di SATU komputer saja yang selalu menyala (jangan di banyak komputer).
rem  - Taruh di folder aplikasi SIMRS (satu folder dengan SIMRSKhanza.jar, lib\, setting\,
rem    cache\) bersama KhanzaHMSServiceSatuSehat.jar; koneksi database & kunci SatuSehat
rem    dibaca dari setting\database.xml yang sama dengan aplikasi.
rem  - Jadwal: tiap 4 menit Encounter pulang + ServiceRequest Radiologi; tiap 4 jam
rem    (00:01, 04:01, ... 20:01) semua kiriman lain. Tombol "Kirim Sekarang" untuk kirim langsung.
rem  - Log: jendela ini + logs\satusehat-yyyy-MM-dd.log (disimpan 30 hari).
rem  - Agar jalan otomatis saat komputer menyala: buat shortcut file ini di folder
rem    shell:startup (Win+R, ketik shell:startup).
rem ============================================================================
cd /d "%~dp0"

set "JAVA=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA=%JAVA_HOME%\bin\java.exe"
if exist "%ProgramFiles%\BellSoft\LibericaJDK-15-Full\bin\java.exe" set "JAVA=%ProgramFiles%\BellSoft\LibericaJDK-15-Full\bin\java.exe"

title Service SatuSehat - log
echo Menjalankan: "%JAVA%"
"%JAVA%" -Xms32m -Xmx512m -Dfile.encoding=Cp1252 -jar KhanzaHMSServiceSatuSehat.jar
echo.
echo Service berhenti (kode keluar %ERRORLEVEL%). Log di atas bisa dicek.
pause
