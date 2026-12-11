#!/bin/bash
# ============================================================================
#  Peluncur SIMRS Khanza RS Pelita Kasih - Ubuntu (JDK 25 Full)
#  - Butuh Java 25 FULL (dengan JavaFX), mis. Liberica JDK 25 Full (.deb).
#  - --enable-native-access untuk JavaFX: tanpa ini JDK 25 menampilkan peringatan
#    "A restricted method in java.lang.System has been called". Opsi ini TIDAK boleh
#    dipakai di JDK 15 (JVM menolak start), karena itu peluncur JDK 15 terpisah
#    (jalankan-simrs-khanza.sh).
#  - Cache kelas (Class Data Sharing) di cache/simrskhanza-jdk25.jsa, dibuat dan
#    diperbarui otomatis oleh JDK (AutoCreateSharedArchive). Hapus file .jsa untuk reset.
#  - Urutan pencarian java: JDK 25 di /usr/lib/jvm, JAVA_HOME, lalu java di PATH.
#  Taruh file ini di folder yang sama dengan SIMRSKhanza.jar, lalu: chmod +x
# ============================================================================
cd "$(dirname "$(readlink -f "$0")")" || exit 1

JAVA=java
[ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ] && JAVA="$JAVA_HOME/bin/java"
for d in /usr/lib/jvm/*25*; do
    [ -x "$d/bin/java" ] && JAVA="$d/bin/java" && break
done

mkdir -p cache
JSA=cache/simrskhanza-jdk25.jsa

echo "Menjalankan: $JAVA"
"$JAVA" -version 2>&1 | head -1
"$JAVA" -XX:+AutoCreateSharedArchive -XX:SharedArchiveFile=$JSA \
    -Xss2m -Xms32m -Xmx1024m -XX:MaxMetaspaceSize=1024m -Dfile.encoding=Cp1252 \
    --enable-native-access=ALL-UNNAMED,javafx.graphics,javafx.web,javafx.media \
    -XX:+UseG1GC -XX:+UseStringDeduplication \
    -jar SIMRSKhanza.jar
echo "Aplikasi berhenti (kode keluar $?)."
