#!/usr/bin/env bash
# Runs the unmodified COBOL batch programs CBTRN02C and CBTRN01C under
# GnuCOBOL and writes their output as the expected result for the Java
# parity tests.
#
#   parity/run-cobol.sh [--out DIR] [dataset ...]
#
# Datasets: "sample" reads app/data/ASCII; any other name reads
# parity/data/<name>. Default: sample edge. Output goes to
# DIR/<dataset>/ (default DIR: parity/expected). See parity/README.md.
set -euo pipefail

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PARITY="$REPO/parity"
OUT="$PARITY/expected"
DATASETS=()
while [ $# -gt 0 ]; do
  case "$1" in
    --out) OUT="$2"; shift 2 ;;
    -h|--help) sed -n '2,10p' "$0"; exit 0 ;;
    *) DATASETS+=("$1"); shift ;;
  esac
done
[ ${#DATASETS[@]} -gt 0 ] || DATASETS=(sample edge)

command -v cobc >/dev/null || {
  echo "cobc not found. Install GnuCOBOL: sudo apt-get install -y gnucobol3" >&2
  exit 1
}

export LC_ALL=C
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
BIN="$WORK/bin"
mkdir -p "$BIN"

# name:record length:key length (the key is always at the start)
LAYOUTS="acct:300:11 xref:50:16 tcatbal:50:17 cust:500:9 card:150:16 tran:350:16"
layout() { # layout <name> -> "<reclen> <keylen>"
  local l
  for l in $LAYOUTS; do
    [ "${l%%:*}" = "$1" ] && { l="${l#*:}"; echo "${l%%:*} ${l#*:}"; return; }
  done
  echo "unknown layout $1" >&2; exit 1
}

echo "== compile ($(cobc --version | head -1))"
COBC_APP=(cobc -x -std=ibm -fsign=EBCDIC -I "$REPO/app/cpy")
for p in CBTRN01C CBTRN02C; do
  echo "${COBC_APP[*]} app/cbl/$p.cbl" | sed "s#$REPO/##g"
  "${COBC_APP[@]}" -o "$BIN/$p" "$REPO/app/cbl/$p.cbl"
done
cobc -m -o "$BIN/CEE3ABD.so" "$PARITY/cobol/CEE3ABD.cbl"
for l in $LAYOUTS; do
  name="${l%%:*}"; read -r reclen keylen <<<"$(layout "$name")"
  for p in IDXLOAD IDXDUMP; do
    sed "s/@RECLEN@/$reclen/g; s/@KEYLEN@/$keylen/g" \
      "$PARITY/cobol/$p.cbl" > "$WORK/$p-$name.cbl"
    cobc -x -o "$BIN/$p-$name" "$WORK/$p-$name.cbl"
  done
done
export COB_LIBRARY_PATH="$BIN"

# pad <reclen> <in> <out> <newline: yes|no>
# Drops carriage returns, pads short lines with spaces, fails on long ones.
pad() {
  awk -v n="$1" -v nl="$4" '
    { sub(/\r$/, "")
      if (length($0) > n) { printf "%s line %d is %d bytes, over %d\n", FILENAME, NR, length($0), n > "/dev/stderr"; exit 1 }
      printf "%-" n "s" (nl == "yes" ? "\n" : ""), $0 }' "$2" > "$3"
}

load() { # load <layout> <text file> <indexed file>
  local reclen keylen
  read -r reclen keylen <<<"$(layout "$1")"
  pad "$reclen" "$2" "$WORK/load.tmp" yes
  DD_SEQIN="$WORK/load.tmp" DD_IDXOUT="$3" "$BIN/IDXLOAD-$1" >/dev/null
}

dump() { # dump <layout> <indexed file> <text file>
  DD_IDXIN="$2" DD_SEQOUT="$3" "$BIN/IDXDUMP-$1" >/dev/null
}

run_dataset() {
  local ds="$1" src d out rc
  if [ "$ds" = sample ]; then src="$REPO/app/data/ASCII"; else src="$PARITY/data/$ds"; fi
  [ -f "$src/dailytran.txt" ] || { echo "dataset $ds: $src/dailytran.txt not found" >&2; exit 1; }
  # Output is built in the work directory and copied at the end, so a
  # failed run leaves the previous expected files untouched.
  d="$WORK/$ds"; out="$WORK/out/$ds"
  mkdir -p "$d" "$out"

  echo "== $ds: load $src" | sed "s#$REPO/##g"
  load acct    "$src/acctdata.txt" "$d/ACCTFILE"
  load xref    "$src/cardxref.txt" "$d/XREFFILE"
  load tcatbal "$src/tcatbal.txt"  "$d/TCATBALF"
  # CBTRN01C opens the customer and card files but never reads them.
  # A dataset without its own copies uses the sample ones.
  local f
  f="$src/custdata.txt"; [ -f "$f" ] || f="$REPO/app/data/ASCII/custdata.txt"
  load cust "$f" "$d/CUSTFILE"
  f="$src/carddata.txt"; [ -f "$f" ] || f="$REPO/app/data/ASCII/carddata.txt"
  load card "$f" "$d/CARDFILE"
  pad 350 "$src/dailytran.txt" "$d/DALYTRAN" no

  export DD_DALYTRAN="$d/DALYTRAN" DD_TRANFILE="$d/TRANFILE" \
         DD_XREFFILE="$d/XREFFILE" DD_DALYREJS="$d/DALYREJS" \
         DD_ACCTFILE="$d/ACCTFILE" DD_TCATBALF="$d/TCATBALF" \
         DD_CUSTFILE="$d/CUSTFILE" DD_CARDFILE="$d/CARDFILE"

  # CBTRN02C first: it creates the transaction file CBTRN01C opens.
  rc=0; "$BIN/CBTRN02C" > "$out/cbtrn02c.console.txt" || rc=$?
  echo "$rc" > "$out/cbtrn02c.rc"
  grep '^TRANSACTIONS ' "$out/cbtrn02c.console.txt" || true
  echo "CBTRN02C return code $rc"
  if [ "$rc" != 0 ] && [ "$rc" != 4 ]; then
    tail -5 "$out/cbtrn02c.console.txt" >&2
    echo "dataset $ds: CBTRN02C failed" >&2; exit 1
  fi

  # Reject file: 430-byte records with no separator; write one per line.
  if [ -s "$d/DALYREJS" ]; then
    [ $(( $(wc -c < "$d/DALYREJS") % 430 )) -eq 0 ] || { echo "dataset $ds: reject file is not a multiple of 430 bytes" >&2; exit 1; }
    { fold -b -w 430 "$d/DALYREJS"; echo; } > "$out/dalyrejs.txt"
  else
    : > "$out/dalyrejs.txt"
  fi
  dump tran    "$d/TRANFILE" "$out/transact.txt"
  dump acct    "$d/ACCTFILE" "$out/acctdata.txt"
  dump tcatbal "$d/TCATBALF" "$out/tcatbal.txt"

  rc=0; "$BIN/CBTRN01C" > "$out/cbtrn01c.console.txt" || rc=$?
  echo "$rc" > "$out/cbtrn01c.rc"
  echo "CBTRN01C return code $rc, $(wc -l < "$out/cbtrn01c.console.txt") lines"
  [ "$rc" = 0 ] || { tail -5 "$out/cbtrn01c.console.txt" >&2; echo "dataset $ds: CBTRN01C failed" >&2; exit 1; }

  echo "records: rejects $(wc -l < "$out/dalyrejs.txt"), transactions $(wc -l < "$out/transact.txt"), accounts $(wc -l < "$out/acctdata.txt"), category balances $(wc -l < "$out/tcatbal.txt")"
  mkdir -p "$OUT/$ds"
  cp "$out"/* "$OUT/$ds/"
}

for ds in "${DATASETS[@]}"; do run_dataset "$ds"; done
echo "== wrote ${OUT#$REPO/}/{$(IFS=,; echo "${DATASETS[*]}")}"
