#!/usr/bin/env bash
# BigTP rebuild — reproducible build pipeline.
#
# Runs entirely from the repository copy of the original JARs. It never writes into
# originals/.
#
# The patcher refuses to overwrite an existing output file. The pipeline never asks it to:
# JARs are written into build/staging/ and moved into dist/ only after the verifier passes.
# That keeps the script idempotent and, if any stage fails, leaves the previous dist/ intact
# instead of deleting good artifacts up front.
#
# Requires: JDK 17 on PATH as javac (targets Java 8 bytecode), Java 8 on PATH as java
# (runtime used by the game and by the tests).
set -euo pipefail

cd "$(dirname "$0")/.."
ROOT="$(pwd)"

ASM="tools/lib/asm-9.7.1.jar;tools/lib/asm-tree-9.7.1.jar;tools/lib/asm-commons-9.7.1.jar;tools/lib/asm-analysis-9.7.1.jar;tools/lib/asm-util-9.7.1.jar"

# Baseline SHA-256 of the inputs. The patcher refuses to run on anything else.
JRM_SHA="0614265D665B6E60456D460255C1488377CAD1200AD6BD9444128D835FC28946"
NPC_SHA="1711C81FB2258EB9A66E3301AB46F85C90F2248CC2733B1ED5103CADFDB5A60E"
DBC_SHA="BE8C849AB107B1126018BC5B0D0D254D751129F70F3349261F1469F0C220DC9D"

echo "== 1/6 baseline check =="
sha256sum -c <<EOF
${JRM_SHA}  originals/JRMCore-v1.3.51-original.jar
${NPC_SHA}  originals/npcdbc-1.2.1-hotfix1.jar
${DBC_SHA}  originals/DragonBlockC-v1.4.85.jar
EOF

echo "== 2/7 clean =="
rm -rf build/stub-classes build/classes build/test-classes build/patcher-classes \
       build/tool-classes build/staging
mkdir -p build/stub-classes build/classes build/test-classes build/patcher-classes \
         build/tool-classes build/staging dist logs

echo "== 3/7 compile (Java 8 target) =="
javac -nowarn --release 8 -d build/stub-classes $(find src/stubs/java -name '*.java')
javac -nowarn --release 8 -d build/classes -cp build/stub-classes $(find src/main/java -name '*.java')
javac -nowarn --release 8 -d build/patcher-classes -cp "$ASM;build/classes" src/patcher/java/bigtp/patcher/*.java
javac -nowarn --release 8 -d build/test-classes -cp "build/classes;build/stub-classes;build/patcher-classes;$ASM" $(find tests/java -name '*.java')
javac -nowarn --release 8 -d build/tool-classes -cp "$ASM" tools/src/bigtp/scan/*.java
javac -nowarn --release 8 -d build/tool-classes -cp "build/classes;$ASM" tools/src/bigtp/migrate/*.java

echo "== 4/7 site inventory =="
java -cp "build/tool-classes;$ASM" bigtp.scan.TpSiteScanner originals/JRMCore-v1.3.51-original.jar build/sites-jrmcore.tsv jrmcTpint
java -cp "build/tool-classes;$ASM" bigtp.scan.TpSiteScanner originals/npcdbc-1.2.1-hotfix1.jar build/sites-npcdbc.tsv jrmcTpint
java -cp "build/tool-classes;$ASM" bigtp.scan.TpSiteScanner originals/DragonBlockC-v1.4.85.jar build/sites-dbc.tsv jrmcTpint

echo "== 5/7 unit tests (with -Xverify:all) =="
java -Xverify:all -cp "build/classes;build/stub-classes;build/patcher-classes;build/test-classes;$ASM" \
    bigtp.tests.TestRunner | tee logs/unit-tests.log
java -Xverify:all -Dbigtp.log=0 -cp "build/classes;build/stub-classes;build/test-classes" \
    bigtp.tests.DisabledLogTest | tee logs/log-disabled-test.log

echo "== 6/7 patch (staging) =="
STAGE="build/staging"
{
  java -cp "build/patcher-classes;build/classes;build/stub-classes;$ASM" bigtp.patcher.TpPatcher \
      originals/JRMCore-v1.3.51-original.jar "$STAGE/JRMCore-v1.3.51-bigtp-rebuild.jar" \
      "$JRM_SHA" build/classes
  java -cp "build/patcher-classes;build/classes;build/stub-classes;$ASM" bigtp.patcher.TpPatcher \
      originals/npcdbc-1.2.1-hotfix1.jar "$STAGE/npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar" \
      "$NPC_SHA" build/classes
  java -cp "build/patcher-classes;build/classes;build/stub-classes;$ASM" bigtp.patcher.TpPatcher \
      originals/DragonBlockC-v1.4.85.jar "$STAGE/DragonBlockC-v1.4.85-bigtp-rebuild.jar" \
      "$DBC_SHA" build/classes
} | tee logs/patch.log

echo "== 7/7 verify, then publish =="
{
  java -cp "build/patcher-classes;$ASM" bigtp.patcher.TpVerifier \
      "$STAGE/JRMCore-v1.3.51-bigtp-rebuild.jar" originals/JRMCore-v1.3.51-original.jar
  java -cp "build/patcher-classes;$ASM" bigtp.patcher.TpVerifier \
      "$STAGE/npcdbc-1.2.1-hotfix1-bigtp-rebuild.jar" originals/npcdbc-1.2.1-hotfix1.jar
  java -cp "build/patcher-classes;$ASM" bigtp.patcher.TpVerifier \
      "$STAGE/DragonBlockC-v1.4.85-bigtp-rebuild.jar" originals/DragonBlockC-v1.4.85.jar
} | tee logs/verifier.log

echo "== 8/8 round bytecode from the generated JAR =="
java -Xverify:all -cp "build/test-classes;build/patcher-classes;$ASM" \
    bigtp.tests.RoundBytecodeTest \
    "$STAGE/JRMCore-v1.3.51-bigtp-rebuild.jar" \
    originals/JRMCore-v1.3.51-original.jar | tee logs/round-bytecode-test.log

mv -f "$STAGE"/*.jar dist/

echo "== done =="
sha256sum dist/*.jar | tee logs/dist-sha256.txt
