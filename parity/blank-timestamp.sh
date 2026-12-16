#!/usr/bin/env bash
# Blanks the processing timestamp (bytes 305 to 330) of every 350-byte
# transaction record read from stdin or the given file. The timestamp is
# the wall clock of the run, so it is the one field that cannot match.
set -euo pipefail
LC_ALL=C awk '{ printf "%s%26s%s\n", substr($0, 1, 304), "", substr($0, 331) }' "$@"
