#!/usr/bin/env bash
# Runs a portable release ZIP on the five-isolate example, assemblies and reads, and
# compares the reports with the expected ones. Works on Linux and, under Git Bash, on
# Windows.
#
# The ZIP without a runtime (for package managers) is run with the Java of JAVA_HOME (or on
# PATH) and the BBTools on PATH, as a conda environment gives it.
#
# usage: scripts/ci/smoke-test.sh <portable ZIP> [work directory]
set -euo pipefail

ZIP="${1:?usage: smoke-test.sh <portable ZIP> [work directory]}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
EXAMPLE="$ROOT/docs/examples/five-isolates"
WORK="${2:-$(mktemp -d)}"

mkdir -p "$WORK"
rm -rf "$WORK/app" "$WORK/genomes" "$WORK/results" "$WORK/reads results, run 1" "$WORK/broken" "$WORK/broken-results"
# GitHub's Windows images dropped unzip from Git Bash (image 20261207, Git 2.56.1.windows.2) and carry 7-Zip:
# under Git Bash (cygpath) 7-Zip is used whenever there is one, so every Windows run tests the same path, whatever
# its image; elsewhere unzip, then 7-Zip.
SEVENZIP="$(command -v 7z || true)"
[[ -n "$SEVENZIP" || ! -x "/c/Program Files/7-Zip/7z.exe" ]] || SEVENZIP="/c/Program Files/7-Zip/7z.exe"
if [[ -n "$SEVENZIP" ]] && command -v cygpath > /dev/null; then
  OPENER=7-Zip
  "$SEVENZIP" x -y -bd "-o$(cygpath -w "$WORK/app")" "$(cygpath -w "$ZIP")" > /dev/null
elif command -v unzip > /dev/null; then
  OPENER=unzip
  unzip -q "$ZIP" -d "$WORK/app"
elif [[ -n "$SEVENZIP" ]]; then
  OPENER=7-Zip
  "$SEVENZIP" x -y -bd -o"$WORK/app" "$ZIP" > /dev/null
else
  echo "FAIL: neither unzip nor 7z to open $ZIP" >&2; exit 1
fi
echo "Opened $ZIP with $OPENER"
if [[ "$OPENER" == 7-Zip ]] && ! command -v cygpath > /dev/null; then
  # The Linux ZIP stores the launchers' executable bit; not every 7-Zip build restores it.
  bad="$(find "$WORK/app" -name '*.sh' ! -perm -u+x | head -n 1)"
  [[ -z "$bad" ]] || { echo "FAIL: 7-Zip lost the executable bit of $bad; install unzip" >&2; exit 1; }
fi

JAR="$(find "$WORK/app" -maxdepth 2 -name insilicoPCR.jar | head -n 1)"
[[ -n "$JAR" ]] || { echo "FAIL: no insilicoPCR.jar in $ZIP" >&2; exit 1; }
APP="$(dirname "$JAR")"
NOTICES=(LICENSE THIRD-PARTY-NOTICES.md third_party/OpenJFX/LICENSE third_party/OpenJFX/ASSEMBLY_EXCEPTION)
if [[ -d "$APP/runtime" ]]; then
  JAVA="$(find "$APP/runtime" -maxdepth 4 \( -name java -o -name java.exe \) -path '*jdk/bin/*' | head -n 1)"
  [[ -n "$JAVA" ]] || { echo "FAIL: no bundled Java under $APP/runtime" >&2; exit 1; }
  NOTICES+=(third_party/BBTools/license.txt)
else
  # No runtime: insilicoPCR must take the programs installed beside it.
  if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then JAVA="$JAVA_HOME/bin/java"; else JAVA="$(command -v java)"; fi
  command -v bbduk.sh > /dev/null || { echo "FAIL: bbduk.sh is not on PATH, for a ZIP without a runtime" >&2; exit 1; }
fi

# The licenses of what the ZIP bundles: their redistribution requires them.
for notice in "${NOTICES[@]}"; do
  [[ -f "$APP/$notice" ]] || { echo "FAIL: $notice is not in $ZIP" >&2; exit 1; }
done

# The launcher users run (module path, bundled Java), not only the JAR. On Windows, cmd mangles
# a quoted script path followed by quoted arguments, so the batch launcher is run with --version
# only, and the runs below use the bundled Java there.
WINDOWS=false
if [[ -f "$APP/run-insilicoPCR.bat" ]] && command -v cmd > /dev/null; then
  WINDOWS=true
fi
launch_version() {
  if $WINDOWS; then
    cmd //c "$(cygpath -w "$APP/run-insilicoPCR.bat")" --version
  else
    "$APP/run-insilicoPCR.sh" --version
  fi
}
run_app() {
  if $WINDOWS; then
    "$JAVA" -jar "$JAR" "$@"
  else
    "$APP/run-insilicoPCR.sh" "$@"
  fi
}

echo "== version"
REPORTED="$(launch_version | tr -d '\r')"
echo "$REPORTED"
[[ "$REPORTED" == "insilicoPCR "* ]] || { echo "FAIL: the launcher did not report a version" >&2; exit 1; }
# A ZIP is named for its version, which the program must report: a release for its tag, any other
# build for the version in pom.xml. Only a manual CI run may give its ZIPs a name of its own.
ZIP_VERSION="$(basename "$ZIP" | sed -n 's/^insilicoPCR-\(.*\)-\(linux\|windows\)-x64\(-no-runtime\)\?\.zip$/\1/p')"
if [[ "${GITHUB_EVENT_NAME:-}" == "workflow_dispatch" ]]; then
  echo "(manual CI build: its ZIP may be named otherwise, the version is not compared)"
elif [[ -n "$ZIP_VERSION" && "$REPORTED" != "insilicoPCR $ZIP_VERSION" ]]; then
  echo "FAIL: $ZIP is version $ZIP_VERSION, but the program reports: $REPORTED" >&2
  exit 1
fi

# Two of the five genomes are given gzipped, to cover both ways an assembly is read.
mkdir -p "$WORK/genomes"
cp "$EXAMPLE"/genomes/*.fasta "$WORK/genomes/"
gzip "$WORK/genomes/isolate_02.fasta" "$WORK/genomes/isolate_04.fasta"

echo "== run on the five-isolate example, from the launcher, into a folder with a space in its path"
# A user's "C:\Users\Jane Doe\run" must work.
RESULTS="$WORK/results with space"
rm -rf "$RESULTS"
run_app -i "$WORK/genomes" -p "$EXAMPLE/primers.fasta" -o "$RESULTS" -t 2

REPORT="$RESULTS/report.tsv"
[[ -s "$REPORT" ]] || { echo "FAIL: no report at $REPORT" >&2; exit 1; }
[[ -s "$RESULTS/report.html" ]] || { echo "FAIL: no HTML report" >&2; exit 1; }

# Line endings differ between platforms (and with the checkout settings); the rows must not.
if ! diff <(tr -d '\r' < "$EXAMPLE/report.tsv") <(tr -d '\r' < "$REPORT"); then
  echo "FAIL: report.tsv differs from docs/examples/five-isolates/report.tsv" >&2
  exit 1
fi

# Since 3.0 a folder holds one run under fixed names, and the run's working files are removed when it ends.
for NAME in samples.tsv no_product.tsv results.json run.json log.txt sites/isolate_01.tsv; do
  [[ -s "$RESULTS/$NAME" ]] || { echo "FAIL: no $NAME in the results" >&2; exit 1; }
done
[[ ! -e "$RESULTS/work" ]] || { echo "FAIL: the working files are left in the results (work/)" >&2; exit 1; }
# results.json: the same products as report.tsv, a field of each row counted; and a call for each sample and assay.
grep -q '"schema": "insilicoPCR/results/1"' "$RESULTS/results.json" || { echo "FAIL: results.json does not name its schema" >&2; exit 1; }
ROWS="$(($(tr -d '\r' < "$REPORT" | wc -l) - 1))"
IN_JSON="$(grep -c '"AmpliconSize": ' "$RESULTS/results.json" || true)"
[[ "$IN_JSON" -eq "$ROWS" ]] || { echo "FAIL: results.json holds $IN_JSON products, report.tsv $ROWS" >&2; exit 1; }
CALLS="$(grep -c '"Call": ' "$RESULTS/results.json" || true)"
[[ "$CALLS" -eq 10 ]] || { echo "FAIL: results.json holds $CALLS calls for 5 samples and 2 assays" >&2; exit 1; }
# Their answers, not only their number: six positives, and the product of another size than its assay declares.
POSITIVE="$(grep -c '"Positive": true' "$RESULTS/results.json" || true)"
[[ "$POSITIVE" -eq 6 ]] || { echo "FAIL: results.json holds $POSITIVE positive calls, 6 expected" >&2; exit 1; }
grep -q '"Call": "unexpected"' "$RESULTS/results.json" || { echo "FAIL: results.json lacks the call of the product of an unexpected size" >&2; exit 1; }
grep -q '"schema": "insilicoPCR/run/1"' "$RESULTS/run.json" || { echo "FAIL: run.json does not name its schema" >&2; exit 1; }
grep -q '"path": "sites/isolate_05.tsv"' "$RESULTS/run.json" || { echo "FAIL: run.json does not list the tables of sites" >&2; exit 1; }
[[ ! -e "$RESULTS/consolidated_report" ]] || { echo "FAIL: a consolidated_report folder, as 2.x wrote" >&2; exit 1; }

echo "== a folder holds one run: a second run into it is refused, and --force replaces the first"
set +e
"$JAVA" -jar "$JAR" -i "$WORK/genomes" -p "$EXAMPLE/primers.fasta" -o "$RESULTS" -t 2 > "$WORK/second.log" 2>&1
CODE=$?
set -e
[[ "$CODE" -eq 2 ]] || { cat "$WORK/second.log" >&2; echo "FAIL: a second run into a folder that holds a run should exit 2, got $CODE" >&2; exit 1; }
grep -q 'already holds a run' "$WORK/second.log" || { cat "$WORK/second.log" >&2; echo "FAIL: the refusal does not say the folder holds a run" >&2; exit 1; }
diff <(tr -d '\r' < "$EXAMPLE/report.tsv") <(tr -d '\r' < "$REPORT") > /dev/null || { echo "FAIL: the refused run changed report.tsv" >&2; exit 1; }
"$JAVA" -jar "$JAR" -i "$WORK/genomes" -p "$EXAMPLE/primers.fasta" -o "$RESULTS" -t 2 --force > "$WORK/forced.log" 2>&1 \
  || { cat "$WORK/forced.log" >&2; echo "FAIL: --force did not replace the run" >&2; exit 1; }
diff <(tr -d '\r' < "$EXAMPLE/report.tsv") <(tr -d '\r' < "$REPORT") > /dev/null || { echo "FAIL: report.tsv differs after --force" >&2; exit 1; }

echo "== FASTQ mode on simulated reads of isolate_01, into a folder with a space and a comma in its path"
# Baiting (BBDuk), merging (BBMerge) and the mini-assembly (Tadpole), then the same search.
# BBTools reads a comma in a file argument as a list of files: its commands name files from
# the sample's folder, without the folders above it.
READS_RESULTS="$WORK/reads results, run 1"
rm -rf "$READS_RESULTS"
"$JAVA" -jar "$JAR" -i "$EXAMPLE/reads" -p "$EXAMPLE/primers.fasta" -o "$READS_RESULTS" -t 2

READS_REPORT="$READS_RESULTS/report.tsv"
[[ -s "$READS_REPORT" ]] || { echo "FAIL: no report at $READS_REPORT" >&2; exit 1; }
# The reads' working files (baited reads, mini-assembly) are removed when the run ends; its log keeps what BBTools printed.
[[ ! -e "$READS_RESULTS/work" ]] || { echo "FAIL: the working files of the reads are left (work/)" >&2; exit 1; }
grep -q 'BBDuk' "$READS_RESULTS/log.txt" || { echo "FAIL: log.txt does not hold what BBTools printed" >&2; exit 1; }
# Contig names and positions depend on the assembly; the products and their sizes must not.
products() {
  tr -d '\r' < "$1" | awk -F '\t' '
    NR == 1 { for (i = 1; i <= NF; i++) column[$i] = i; next }
    { print $column["Sample"], $column["Assay"], $column["AmpliconSize"], $column["SizeCheck"] }' | sort
}
EXPECTED_PRODUCTS=$'isolate_01 stxQ 118 target\nisolate_01 toxA 312 target'
if [[ "$(products "$READS_REPORT")" != "$EXPECTED_PRODUCTS" ]]; then
  echo "FAIL: FASTQ mode reported:" >&2
  products "$READS_REPORT" >&2
  echo "expected:" >&2
  echo "$EXPECTED_PRODUCTS" >&2
  exit 1
fi

echo "== faulty input files are named and left out, the others are run"
mkdir -p "$WORK/broken"
cp "$EXAMPLE/genomes/isolate_03.fasta" "$WORK/broken/"
printf '>only_a_header\n' > "$WORK/broken/headers.fasta"
printf '' | gzip > "$WORK/broken/nolibrary_R1.fastq.gz"
printf '' | gzip > "$WORK/broken/nolibrary_R2.fastq.gz"
# A download that stopped early: the first 5000 bytes of a gzipped FASTQ file.
head -c 5000 "$EXAMPLE/reads/isolate_01_R1.fastq.gz" > "$WORK/broken/cutshort_R1.fastq.gz"
cp "$EXAMPLE/reads/isolate_01_R2.fastq.gz" "$WORK/broken/cutshort_R2.fastq.gz"
set +e
"$JAVA" -jar "$JAR" -i "$WORK/broken" -p "$EXAMPLE/primers.fasta" -o "$WORK/broken-results" -t 2 \
  > "$WORK/broken.log" 2>&1
CODE=$?
set -e
fail_broken() {
  cat "$WORK/broken.log" >&2
  echo "FAIL: $1" >&2
  exit 1
}
# Since 3.0 a run that leaves samples out exits with code 3: its reports are written, for the samples analysed.
[[ "$CODE" -eq 3 ]] || fail_broken "expected exit code 3 (samples left out), got $CODE"
for EXPECTED in \
  'Warning: headers.fasta: the file holds no sequence' \
  'Warning: nolibrary_R1.fastq.gz: the file holds no read' \
  'Warning: nolibrary_R2.fastq.gz: the file holds no read' \
  'Warning: cutshort_R1.fastq.gz: the file cannot be read (the gzip stream ends early'; do
  grep -qF "$EXPECTED" "$WORK/broken.log" || fail_broken "no line starting with: $EXPECTED"
done
BROKEN_REPORT="$WORK/broken-results/report.tsv"
if [[ "$(products "$BROKEN_REPORT")" != "isolate_03 toxA 312 target" ]]; then
  products "$BROKEN_REPORT" >&2
  fail_broken "the sample with good files should be the only one reported, as: isolate_03 toxA 312 target"
fi
LEFT_OUT="$(tr -d '\r' < "$WORK/broken-results/log.txt" | grep -c '^Sample not analysed: ' || true)"
[[ "$LEFT_OUT" -eq 3 ]] || fail_broken "log.txt should name 3 samples not analysed, it names $LEFT_OUT"
NOT_ANALYSED="$(grep -c '"Call": "not-analysed"' "$WORK/broken-results/results.json" || true)"
[[ "$NOT_ANALYSED" -eq 6 ]] || fail_broken "results.json should hold 6 calls not-analysed (3 samples, 2 assays), it holds $NOT_ANALYSED"

echo "Smoke test passed: $(basename "$ZIP")"
