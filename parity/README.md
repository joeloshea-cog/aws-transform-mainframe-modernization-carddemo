# COBOL expected output

The Java service for transaction posting has to give the same results as the COBOL batch programs `CBTRN02C` (post or reject each daily transaction) and `CBTRN01C` (card and account check report). This directory holds what the COBOL produces, so the Java tests can compare against it without running COBOL.

The COBOL in `app/` is compiled unmodified with GnuCOBOL 3.1.2. GnuCOBOL is not z/OS Enterprise COBOL; the limits are listed at the end.

## Run it

```
sudo apt-get install -y gnucobol3     # once; Ubuntu 22.04 gives 3.1.2
parity/run-cobol.sh                   # rewrites parity/expected/sample and parity/expected/edge
parity/check-expected.sh              # runs it twice more and checks everything below
```

`run-cobol.sh [--out DIR] [dataset ...]` compiles both programs with `cobc -x -std=ibm -fsign=EBCDIC -I app/cpy`, loads the text files into indexed files, runs `CBTRN02C` then `CBTRN01C`, and writes the results to `DIR/<dataset>/`. It exits 0 when `CBTRN02C` ends with return code 0 or 4 and `CBTRN01C` with 0.

`check-expected.sh` is the test for this directory. It also runs in GitHub Actions (`.github/workflows/parity-cobol.yml`) when these files or the COBOL change.

## Datasets

| Dataset | Input | What it covers |
| --- | --- | --- |
| `sample` | `app/data/ASCII/` | The 300 sample transactions. 262 posted, 38 rejected, all with code 102. |
| `edge` | `parity/data/edge/` | 23 made-up transactions: codes 100, 101, 102 and 103, over limit and expired together, limit and expiry boundaries, returns, zero amount, new category balances. |

`parity/data/edge/cases.tsv` lists each edge transaction with the outcome it was designed to give and why. `check-expected.sh` compares that list with what the COBOL did. The edge files are written by `parity/data/edge/make-edge.py`; change the cases there, then run it and `run-cobol.sh` again.

A dataset needs `dailytran.txt`, `acctdata.txt`, `cardxref.txt` and `tcatbal.txt`. `CBTRN01C` also opens the customer and card files without reading them; a dataset without `custdata.txt` or `carddata.txt` uses the sample ones.

## Expected files

In `parity/expected/<dataset>/`. Every data file has one record per line, ends each line with a line feed, and keeps trailing spaces.

| File | Content | Record length | Order | sample | edge |
| --- | --- | ---: | --- | ---: | ---: |
| `dalyrejs.txt` | Reject file: the input record, a 4-digit code, a 76-character description | 430 | Input order | 38 | 12 |
| `transact.txt` | Transaction file written by `CBTRN02C` | 350 | Transaction id | 262 | 11 |
| `acctdata.txt` | Account file after the run | 300 | Account id | 50 | 7 |
| `tcatbal.txt` | Category balance file after the run | 50 | Account, type, category | 100 | 7 |
| `cbtrn02c.console.txt` | What `CBTRN02C` displays | | | 54 lines | 6 lines |
| `cbtrn02c.rc` | `CBTRN02C` return code | | | 4 | 4 |
| `cbtrn01c.console.txt` | What `CBTRN01C` displays | | | 1,807 lines | 143 lines |
| `cbtrn01c.rc` | `CBTRN01C` return code | | | 0 | 0 |

**Processing timestamp.** Bytes 305 to 330 of each record in `transact.txt` hold the time of the run, for example `2026-12-16-20.06.04.870000`. It is different on every run. Blank it on both sides before comparing: `parity/blank-timestamp.sh FILE`. Everything else is identical from run to run.

**Signs.** Amounts are zoned decimals with the sign in the last character, as in the input files: `{` and `A` to `I` are +0 to +9, `}` and `J` to `R` are -0 to -9.

## Helper programs

In `parity/cobol/`. They are not part of CardDemo and nothing under `app/` is changed.

| Program | Does |
| --- | --- |
| `IDXLOAD.cbl` | Loads a text file into an indexed file. Compiled once per file layout. |
| `IDXDUMP.cbl` | Writes an indexed file back to text in key order. |
| `CEE3ABD.cbl` | Stand-in for the z/OS abend routine the programs call after an I/O error. It ends the run with return code 99, so `run-cobol.sh` fails and leaves the expected files as they were. |

Before loading, `run-cobol.sh` drops carriage returns (`tcatbal.txt` has them on 49 of 50 lines) and pads short lines with spaces (`cardxref.txt` lines are 36 characters for a 50-byte record). `dailytran.txt` is turned into 350-byte records with no line ends, which is what `CBTRN02C` reads. The reject file comes back the same way and is split into lines.

## Limits

- The output is from GnuCOBOL 3.1.2 on Linux with Berkeley DB indexed files, not from z/OS. If a mainframe run of `POSTTRAN` on this data becomes available, it should replace these files.
- `CBTRN02C` opens the transaction file for output, so each run starts with an empty transaction file.
- A new category balance record gets its last 22 bytes from the category balance record that was read before it. In both datasets that is always 22 zeros. If the first posted transaction of a run creates a record, GnuCOBOL writes 22 spaces instead; on z/OS those bytes would be whatever was in storage. Neither dataset contains that case.
- Neither dataset reaches amounts of a billion or more, a duplicate transaction id, or any I/O error.
