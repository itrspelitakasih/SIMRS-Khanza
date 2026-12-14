#!/usr/bin/env bash
# ============================================================================
#  RSPK: build KhanzaHMSServiceSatuSehat.jar tanpa NetBeans/Ant (jalankan dari Git Bash).
#  - Butuh dist/SIMRSKhanza.jar aplikasi utama (build aplikasi utama dulu): Class-Path
#    manifest-nya dipakai apa adanya agar urutan lib sama (urutan lain bisa NoSuchMethodError).
#  - Bytecode --release 15 (klien JDK 15).
#  - Hasil: KhanzaHMSServiceSatuSehat/dist/KhanzaHMSServiceSatuSehat.jar, disalin juga ke
#    dist/ aplikasi utama. Jalankan dari folder aplikasi SIMRS (satu folder dengan SIMRSKhanza.jar,
#    lib/, setting/database.xml, cache/) lewat "Jalankan Service SatuSehat.bat".
# ============================================================================
set -e
cd "$(dirname "$0")"
ROOT="$(cd .. && (pwd -W 2>/dev/null || pwd))"
MAINJAR="$ROOT/dist/SIMRSKhanza.jar"
[ -f "$MAINJAR" ] || { echo "dist/SIMRSKhanza.jar belum ada, build aplikasi utama dulu"; exit 1; }

KERJA="build/jar-cli"
rm -rf "$KERJA"; mkdir -p "$KERJA/classes" dist

# Class-Path (baris lanjutan diawali spasi) disalin utuh dari manifest aplikasi utama
unzip -p "$MAINJAR" META-INF/MANIFEST.MF | tr -d '\r' \
  | awk '/^Class-Path:/{f=1;print;next} f&&/^ /{print;next} f{exit}' > "$KERJA/classpath.mf"
CP=$(awk '{sub(/^Class-Path: /,"");sub(/^ /,"");printf "%s",$0}' "$KERJA/classpath.mf" \
  | tr ' ' '\n' | grep -v '^$' | sed "s#^#$ROOT/dist/#" | tr '\n' ';')

javac --release 15 -encoding UTF-8 -nowarn -d "$KERJA/classes" -cp "$CP" $(find src -name '*.java')

{
  echo "Manifest-Version: 1.0"
  echo "Main-Class: khanzahmsservicesatusehat.KhanzaHMSServiceSatuSehat"
  cat "$KERJA/classpath.mf"
} > "$KERJA/manifest.mf"

jar cfm dist/KhanzaHMSServiceSatuSehat.jar "$KERJA/manifest.mf" -C "$KERJA/classes" .
cp dist/KhanzaHMSServiceSatuSehat.jar "$ROOT/dist/"
cp "$ROOT/peluncur/Jalankan Service SatuSehat.bat" "$ROOT/dist/" 2>/dev/null || true
echo "Selesai: dist/KhanzaHMSServiceSatuSehat.jar (juga disalin ke $ROOT/dist)"
