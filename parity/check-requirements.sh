#!/usr/bin/env bash
# Lists every in-scope requirement of TransactionProcessingandValidation that
# no Java test names or tags, and fails if there is one. In scope: every
# REQ-F id in the Transform requirements except REQ-F-027 and REQ-F-028
# (COMBTRAN, left out by docs/plan.md section 2).
set -euo pipefail
cd "$(dirname "$0")/.."

requirements='transform-output/TransactionProcessingandValidation/requirements.md'
tests='services/transaction-posting/src/test/java'
out_of_scope='REQ-F-027 REQ-F-028'

total=0
missing=0
for req in $(grep -o 'REQ-F-[0-9]\{3\}' "$requirements" | sort -u); do
  case " $out_of_scope " in *" $req "*) continue ;; esac
  total=$((total + 1))
  # The digits may be written REQ-F-016 (tag) or REQ_F_016 (method name).
  pattern="REQ[-_]F[-_]${req#REQ-F-}"
  files=$( { grep -rlE --include="*.java" "$pattern" "$tests" || true; } | wc -l)
  if [ "$files" -eq 0 ]; then
    echo "NOT TESTED  $req"
    missing=$((missing + 1))
  elif [ "${1:-}" = "-v" ]; then
    echo "ok  $req  $files test classes"
  fi
done

echo "$((total - missing)) of $total in-scope requirements appear in a test name or tag"
[ "$missing" -eq 0 ]
