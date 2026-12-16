#!/usr/bin/env bash
# Checks the COBOL expected output (story S1 in docs/plan.md):
#   1. runs parity/run-cobol.sh twice and compares the two runs,
#   2. compares a fresh run with the committed files in parity/expected,
#   3. checks record counts, record lengths, return codes and the
#      outcome of every transaction in parity/data/edge/cases.tsv.
# Transaction files are compared with the processing timestamp blanked.
# Needs GnuCOBOL (cobc). Exits 0 only if every check passes.
set -euo pipefail
export LC_ALL=C
PARITY="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
FAILED=0

check() { # check <description> <command...>
  local what="$1"; shift
  if "$@" >"$TMP/check.out" 2>&1; then echo "ok    $what"
  else echo "FAIL  $what"; sed 's/^/        /' "$TMP/check.out" | head -20; FAILED=1; fi
}
eq() { [ "$1" = "$2" ] || { echo "got $1, expected $2"; return 1; }; }

# Copy a run with the timestamp blanked, so directories can be compared.
blanked() { # blanked <run dir> <copy dir>
  cp -r "$1" "$2"
  local f
  for f in "$2"/*/transact.txt; do
    "$PARITY/blank-timestamp.sh" "$1/$(basename "$(dirname "$f")")/transact.txt" > "$f"
  done
}

echo "== run 1"; "$PARITY/run-cobol.sh" --out "$TMP/run1"
echo "== run 2"; "$PARITY/run-cobol.sh" --out "$TMP/run2"
blanked "$TMP/run1" "$TMP/run1.blank"
blanked "$TMP/run2" "$TMP/run2.blank"
blanked "$PARITY/expected" "$TMP/committed.blank"

echo "== checks"
check "two runs identical (timestamp blanked)" diff -r "$TMP/run1.blank" "$TMP/run2.blank"
check "fresh run equals committed parity/expected (timestamp blanked)" \
  diff -r "$TMP/run1.blank" "$TMP/committed.blank"

lines()   { wc -l < "$1" | tr -d ' '; }
lengths() { awk '{ print length($0) }' "$1" | sort -u | tr '\n' ' ' | sed 's/ $//'; }
codes()   { cut -c351-354 "$1" | sort | uniq -c | awk '{ printf "%s%sx%s", s, $2, $1; s=" " }'; }

for ds in sample edge; do
  d="$PARITY/expected/$ds"
  check "$ds: reject records are 430 bytes"         eq "$(lengths "$d/dalyrejs.txt")" 430
  check "$ds: transaction records are 350 bytes"    eq "$(lengths "$d/transact.txt")" 350
  check "$ds: account records are 300 bytes"        eq "$(lengths "$d/acctdata.txt")" 300
  check "$ds: category balance records are 50 bytes" eq "$(lengths "$d/tcatbal.txt")" 50
  check "$ds: processing timestamp format" \
    eq "$(cut -c305-330 "$d/transact.txt" | grep -c -v -E '^[0-9]{4}-[0-9]{2}-[0-9]{2}-[0-9]{2}\.[0-9]{2}\.[0-9]{2}\.[0-9]{2}0000$')" 0
  check "$ds: CBTRN02C return code 4"               eq "$(cat "$d/cbtrn02c.rc")" 4
  check "$ds: CBTRN01C return code 0"               eq "$(cat "$d/cbtrn01c.rc")" 0
done

d="$PARITY/expected/sample"
check "sample: 300 processed" grep -q -x 'TRANSACTIONS PROCESSED :000000300' "$d/cbtrn02c.console.txt"
check "sample: 38 rejected"   grep -q -x 'TRANSACTIONS REJECTED  :000000038' "$d/cbtrn02c.console.txt"
check "sample: 38 reject records, all code 102"  eq "$(codes "$d/dalyrejs.txt")" "0102x38"
check "sample: 262 transaction records"          eq "$(lines "$d/transact.txt")" 262
check "sample: 50 account records"               eq "$(lines "$d/acctdata.txt")" 50
check "sample: 100 category balance records"     eq "$(lines "$d/tcatbal.txt")" 100
check "sample: 50 category balances created"     eq "$(grep -c 'Creating' "$d/cbtrn02c.console.txt")" 50
check "sample: CBTRN01C prints 1,807 lines"      eq "$(lines "$d/cbtrn01c.console.txt")" 1807

d="$PARITY/expected/edge"
cases="$PARITY/data/edge/cases.tsv"
check "edge: rejects match cases.tsv, in input order" \
  diff <(cut -c1-16,351-354 "$d/dalyrejs.txt") \
       <(awk -F'\t' 'NR > 1 && $2 != "0000" { print $1 $2 }' "$cases")
check "edge: posted transactions match cases.tsv" \
  diff <(cut -c1-16 "$d/transact.txt") \
       <(awk -F'\t' 'NR > 1 && $2 == "0000" { print $1 }' "$cases" | sort)
for code in 0100 0101 0102 0103; do
  check "edge: at least one reject with code $code" grep -q "$code" <(cut -c351-354 "$d/dalyrejs.txt")
done
check "edge: transaction 7 (over limit and after expiry) is rejected with 103" \
  grep -q -E '^0000000000000007.{334}0103TRANSACTION RECEIVED AFTER ACCT EXPIRATION' "$d/dalyrejs.txt"
check "edge: CBTRN01C reports the unknown card" \
  grep -q -x 'CARD NUMBER 4999999999999999 COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-0000000000000002' "$d/cbtrn01c.console.txt"
check "edge: CBTRN01C reports the missing account" \
  grep -q -x 'ACCOUNT 00000000099 NOT FOUND' "$d/cbtrn01c.console.txt"

if [ "$FAILED" = 0 ]; then echo "== PASS"; else echo "== FAILED"; exit 1; fi
