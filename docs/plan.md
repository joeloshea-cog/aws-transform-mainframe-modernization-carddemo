# Plan: from AWS Transform specs to a working, tested Java service

AWS Transform produced specs in `transform-output/` and stopped. This plan covers the next part: a Java 17 Spring Boot service for one business function, built by parallel sessions and proven against the COBOL.

No application code exists yet. Everything marked "observed" below was measured in this repo on the sample data, not taken from the specs.

## 1. The eight business functions

Requirement counts are the distinct `REQ-` IDs in each `requirements.md`.

| Business function | Reqs | Summary |
| --- | ---: | --- |
| CustomerandAccountDataManagement | 45 | Batch programs that read the account, card, cross-reference and customer files from start to end and print each record (CBACT01C, CBACT02C, CBACT03C, CBCUS01C).<br>Read-only utilities; each opens one file, displays records, and abends on an I/O error. |
| DataBackup,Archival,andIndexing | 23 | JCL only: backs up and sorts the transaction and category-balance files, manages generation datasets for rejects and reports.<br>Also deletes and rebuilds the alternate indexes on the transaction and cross-reference files. No COBOL. |
| DataStoreInitializationandLifecycle | 19 | JCL only: deletes, defines and loads the VSAM files for accounts, customers, disclosure groups, category balances, transaction categories and transaction types.<br>This is the seed-data step; in Java it becomes schema migration plus a loader. |
| FileAccessControlandDataCoordination | 36 | Opens and closes the CICS files around the batch window so batch jobs can have the VSAM files to themselves, and defines the card, customer and transaction files.<br>Includes CBSTM03B, the file-access subroutine used by statement generation. |
| InteractiveNavigationandMenuControl | 614 | All 18 CICS online programs: sign-on, main and admin menus, account view and update, card list, view and update, transaction list, view and add, bill payment, report request, user maintenance.<br>Screen flow, function keys, field validation and the record reads and updates behind each screen. |
| Security,Validation,andApplicationSetup | 27 | Registers the CardDemo CICS resources (CBADMCDJ), loads the initial user security file, and validates dates through CSUTLDTC.<br>Mostly setup; the date validation routine is the only reusable logic. |
| StatementandReportGeneration | 112 | Interest and fee calculation per account and category (CBACT04C), account statements in text and HTML (CBSTM03A, CBSTM03B), and the daily transaction report by date range (CBTRN03C).<br>Reads what transaction posting writes: the transaction file and the category balances. |
| TransactionProcessingandValidation | 43 | Daily batch: checks each transaction's card and account (CBTRN01C), then validates, posts or rejects it and updates account and category balances (CBTRN02C).<br>Also the JCL step that merges and sorts transaction files into the transaction master (COMBTRAN). |

## 2. First function to build: TransactionProcessingandValidation

No reason was found to pick another one. Reasons to keep it:

- It is batch, so there is no screen layer to replace first. Input and output are files, which makes a byte-level comparison with the COBOL possible.
- It is small: 43 requirements, two programs, 1,225 lines of COBOL.
- The repo holds everything needed to run it: 300 daily transactions and the 50 accounts, 50 cross-references and 50 category balances they are checked against.
- Both programs compile and run here unmodified under GnuCOBOL (section 5), so we have real expected output.
- StatementandReportGeneration reads its output, so it is the natural next function.

**Scope.** 41 of the 43 requirements: REQ-F-001 to 026 and 029 to 043. REQ-F-027 and 028 (COMBTRAN: sort two datasets and copy into the transaction master) are left for later. They are a JCL sort and copy, their inputs come from jobs in other functions (transaction backup and interest calculation), and the repo has no sample data for them.

REQ-F-029 to 043 restate REQ-F-013 to 026 for the same program (section 6, item 1). Stories list both sets so nothing is left untraced.

## 3. Target design

One Spring Boot 3 application, Java 17, Maven, in `services/transaction-posting/`. Plain services called in a loop, not Spring Batch: each transaction's limit check depends on the balances left by the one before it, so the run must be single-threaded and in file order.

**Modules (packages under `com.carddemo.posting`)**

| Package | Does |
| --- | --- |
| `record` | Fixed-width readers and writers for the five copybook layouts (CVTRA06Y, CVTRA05Y, CVACT01Y, CVACT03Y, CVTRA01Y), including signed zoned decimals (`0000005047G` is +504.77). |
| `store` | Tables, repositories and the loader for the sample files. |
| `validation` | The four checks and their reason codes. |
| `posting` | Category balance create or update, account balance update, transaction write. |
| `output` | Reject file writer and the exports that write tables back in COBOL record format. |
| `verify` | The CBTRN01C card and account check report. |
| `run` | The read loop, counters, return code, command-line and REST entry points. |

**Data store.** PostgreSQL, schema managed by Flyway. Tests use H2 in PostgreSQL mode so a session needs no Docker. Tables: `account`, `card_xref`, `tran_cat_balance` (key: account, type, category), `transaction` (key: transaction id), `daily_reject`, `posting_run`. Money columns are `NUMERIC` with the copybook's precision; dates that COBOL compares as text stay text.

Each daily transaction commits in its own database transaction: category balance, account and transaction record together. COBOL has no such unit, so this is a deliberate change; it only differs from COBOL if a run fails part-way through one record.

**Entry points**

- Batch: `java -jar transaction-posting.jar post --input=dailytran.txt --rejects=dalyrejs.txt`. Exit code 0, or 4 if any transaction was rejected, as in COBOL. An I/O failure stops the run with a non-zero exit code, where COBOL abends.
- Batch: `... verify --input=dailytran.txt` writes the CBTRN01C report.
- REST: `POST /runs` (file upload) starts a posting run; `GET /runs/{id}` returns counts and return code; `GET /runs/{id}/rejects` returns the rejects.

## 4. Stories

S0 is the foundation. S1 to S6 can each go to a separate session as soon as S0 is merged (S1 needs nothing from S0 and can start with it). S7 closes.

```
S0 foundation ─┬─ S2 run loop and entry points ─┐
               ├─ S3 validation ────────────────┤
               ├─ S4 posting ───────────────────┼─ S7 parity gate
               ├─ S5 rejects and exports ───────┤
               └─ S6 CBTRN01C report ───────────┤
S1 COBOL expected output ───────────────────────┘
```

S0 makes the parallel work possible by fixing the interfaces, each with a stub: `TransactionValidator` (transaction in, reason code, description, cross-reference and account out), `TransactionPoster`, `RejectSink`, `Clock`. S2 to S6 each replace one stub and test against fakes of the others.

### S0. Foundation: project, schema, record formats, loader

- Requirements: none completed on its own. Supplies the field layouts in REQ-F-021 and 038 and the data stores named in REQ-F-001, 013, 029 and 030.
- Depends on: nothing.
- Acceptance checks:
  1. `mvn verify` passes on Java 17 and a CI workflow runs it on every PR.
  2. Every line of `dailytran.txt`, `acctdata.txt`, `cardxref.txt` and `tcatbal.txt` parses and writes back to the same bytes, after padding to record length (350, 300, 50, 50) and dropping the carriage returns in `tcatbal.txt`.
  3. Zoned decimals: `0000005047G` reads as 504.77; `{` to `I` as last character mean +0 to +9, `}` to `R` mean -0 to -9; the 50 negative amounts in `dailytran.txt` all read as negative.
  4. The loader fills `account`, `card_xref` and `tran_cat_balance` with 50 rows each; account `00000000001` has balance 194.00 and credit limit 2020.00.
  5. The application starts with the stubs and `post` on the sample file exits 0 having read 300 records.

### S1. COBOL expected output with GnuCOBOL

- Requirements: none; this is the reference every other story is checked against.
- Depends on: nothing.
- Acceptance checks:
  1. `parity/run-cobol.sh` compiles the unmodified `CBTRN01C.cbl` and `CBTRN02C.cbl` with `cobc -x -std=ibm -fsign=EBCDIC -I app/cpy`, loads the sample files into indexed files, runs both programs and exits 0.
  2. CBTRN02C output shows `TRANSACTIONS PROCESSED :000000300`, `TRANSACTIONS REJECTED  :000000038` and the program ends with return code 4.
  3. The script writes to `parity/expected/sample/`: the reject file (38 records of 430 bytes), the transaction file (262 records of 350 bytes), the account file and category balance file after the run (50 and 100 records), and both programs' console output (CBTRN01C: 1,807 lines).
  4. A second dataset `parity/data/edge/` is added and run the same way. Its expected output contains at least one reject for each of codes 100, 101, 102 and 103, and one transaction that is both over limit and after expiry.
  5. Two runs in a row give identical files once the processing timestamp (bytes 305 to 330 of each transaction record) is blanked.
  6. Expected files are committed, so Java CI does not need GnuCOBOL.

### S2. Run loop, counters, return code, entry points

- Requirements: REQ-F-013, 014, 015, 029, 030, 031, 032.
- Depends on: S0.
- Acceptance checks:
  1. With a validator fake that accepts everything, `post` on the sample file calls the poster 300 times, in file order, and never calls the reject sink.
  2. With a fake that rejects every third record, the run reports 300 processed and 100 rejected and the process exit code is 4; with no rejects it is 0.
  3. A missing input file, or a line that is not 350 characters, stops the run with a non-zero exit code other than 4 and nothing after that line is processed.
  4. Console output ends with the two COBOL count lines in the same format (`TRANSACTIONS PROCESSED :` and nine digits).
  5. `POST /runs` with the sample file returns a run id; `GET /runs/{id}` returns processed, rejected and return code.
  6. A posting failure on record N leaves records 1 to N-1 committed and record N not committed.

### S3. Validation

- Requirements: REQ-F-016, 017, 018, 019, 033, 034, 035, 036.
- Depends on: S0.
- Acceptance checks:
  1. Card not in `card_xref`: code 100, `INVALID CARD NUMBER FOUND`; the account is not looked up.
  2. Card found, account missing: code 101, `ACCOUNT RECORD NOT FOUND`.
  3. Cycle credit minus cycle debit plus amount greater than credit limit: code 102, `OVERLIMIT TRANSACTION`. Equal to the limit passes.
  4. Account expiry date earlier than the first 10 characters of the original timestamp: code 103, `TRANSACTION RECEIVED AFTER ACCT EXPIRATION`. Same day passes.
  5. Over limit and expired together gives 103, not 102 (COBOL runs both checks and the second overwrites the first; the spec says otherwise, see section 6).
  6. Against the loaded sample accounts with no posting applied, the first transaction in `dailytran.txt` passes, and every transaction validates without error.

### S4. Posting

- Requirements: REQ-F-021, 022, 023, 024, 025, 026, 038, 039, 040, 041, 042, 043.
- Depends on: S0.
- Acceptance checks:
  1. A posted transaction's row has the 12 input fields unchanged and a processing timestamp matching `\d{4}-\d\d-\d\d-\d\d\.\d\d\.\d\d\.\d\d0000` taken from the injected clock. The processing timestamp in the input record is ignored.
  2. Amount 50.00 on an account: balance +50.00, cycle credit +50.00, cycle debit unchanged. Amount -20.00: balance -20.00, cycle debit -20.00, cycle credit unchanged. Amount 0 goes to cycle credit.
  3. No category balance row for (account, type, category): one is created with the amount as balance. Row exists: the amount is added.
  4. Writes happen in the COBOL order: category balance, account, transaction.
  5. A second transaction with an id already in `transaction` fails the run (COBOL abends on the duplicate key).
  6. Posting the 262 transactions that the S1 reject file does not list leaves `tran_cat_balance` with 100 rows.

### S5. Reject file and state exports

- Requirements: REQ-F-020, 037.
- Depends on: S0.
- Acceptance checks:
  1. A reject record is 430 characters: the 350 input characters unchanged, the code as four digits (`0102`), the description left-aligned and space-padded to 76.
  2. Rejects are written in input order, one per line, and stored in `daily_reject` with the run id.
  3. `export accounts`, `export tcatbal` and `export transactions` write the tables in copybook format, sorted by key; exporting straight after loading reproduces the padded input files byte for byte.
  4. `GET /runs/{id}/rejects` returns the same records as the file.

### S6. CBTRN01C card and account check report

- Requirements: REQ-F-001 to 012.
- Depends on: S0.
- Acceptance checks:
  1. `verify` on the sample file writes, per transaction, the 350-character record followed by the COBOL message lines (`SUCCESSFUL READ OF XREF`, `CARD NUMBER: `, `ACCOUNT ID : `, `CUSTOMER ID: `, `SUCCESSFUL READ OF ACCOUNT FILE`).
  2. Unknown card: `INVALID CARD NUMBER FOR XREF`, then `CARD NUMBER <n> COULD NOT BE VERIFIED. SKIPPING TRANSACTION ID-<id>`; no account lookup.
  3. Known card, missing account: `INVALID ACCOUNT NUMBER FOUND`, then `ACCOUNT <id> NOT FOUND`.
  4. No table is changed by `verify` (row counts and exports identical before and after).
  5. On the sample file the report has 1,807 lines, including the start and end lines and the repeated lookup of the last record after end of file (section 6, item 9).

### S7. Parity gate

- Requirements: all 41 in scope, end to end.
- Depends on: S1 to S6.
- Acceptance checks:
  1. A test loads the sample files, runs `post`, and compares with `parity/expected/sample/`: reject file identical; transaction export identical with bytes 305 to 330 blanked; account and category balance exports identical; counts 300 and 38; exit code 4.
  2. The same test passes on `parity/data/edge/`.
  3. `verify` output equals the expected CBTRN01C console output on both datasets.
  4. The CBTRN02C console lines (`TCATBAL record not found for key : ... .. Creating.`, 50 on the sample) match.
  5. The test runs in CI on every PR and a one-byte difference fails it with the file, record number and column.
  6. Every in-scope requirement number appears in at least one test name or tag; a script lists any that do not.

## 5. Proving the Java matches the COBOL

**Result of the check: yes, both programs compile and run here with GnuCOBOL.** So it is story S1.

What was done, on this machine, with GnuCOBOL 3.1.2 (`apt install gnucobol3`; it is not preinstalled):

- `cobc -x -std=ibm -fsign=EBCDIC -I app/cpy app/cbl/CBTRN02C.cbl` and the same for CBTRN01C. No source changes, no compile errors.
- The sample text files were loaded into indexed files by five small throwaway loader programs, and `dailytran.txt` had its line ends removed to give fixed 350-byte records. DD names were mapped with `DD_DALYTRAN`, `DD_ACCTFILE` and so on.
- Observed, CBTRN02C: 300 processed, 38 rejected, return code 4, all 38 rejects are code 102, 50 category balance records created, reject file 16,340 bytes (38 x 430).
- Observed, CBTRN01C: return code 0, 1,807 output lines, 301 cross-reference lookups, every card and account found.
- An independent 30-line model of the rules, written only to check that the signed amounts were read correctly, gave the same 262 posted and 38 rejected.

Things S1 must handle that the trial showed:

- `-fsign=EBCDIC` is required. The "ASCII" files keep mainframe sign characters (`{`, `A`-`I`, `}`, `J`-`R`); without the flag amounts are misread.
- `cardxref.txt` lines are 36 characters for a 50-byte record, and 49 of 50 lines in `tcatbal.txt` end in a carriage return.
- CBTRN01C opens the customer, card and transaction files too, so those must exist even though it never reads them. Run CBTRN02C first; it creates the transaction file.
- The trial had no program to dump the indexed files back to text after the run. S1 has to add one for the account, category balance and transaction files.
- The abend routine `CEE3ABD` does not exist in GnuCOBOL. It is only called on I/O errors, so it did not matter in the trial, but an error path would end with a "module not found" message instead of abend 999.

**How the comparison works**

1. S1 commits the COBOL output for two datasets. The sample only ever produces reject code 102 and never an unknown card, a missing account or an expired account, so a second, hand-made dataset is run through the same COBOL to cover those.
2. S7 runs the Java on the same inputs and compares files byte for byte. The one field that cannot match is the processing timestamp, which is the wall clock; those 26 bytes are blanked on both sides and the Java format is checked separately.
3. Limits: GnuCOBOL is not z/OS Enterprise COBOL. Known differences that could matter are listed in section 6 (items 6 and 11). If a mainframe run of POSTTRAN on this data is ever available, its output should replace the GnuCOBOL files.

## 6. Where the specs are unclear, missing or wrong

Checked against `CBTRN01C.cbl`, `CBTRN02C.cbl`, their copybooks and `POSTTRAN.jcl`.

**Wrong**

1. **CBTRN02C is specified twice.** Sections 2 (REQ-F-013 to 026) and 4 (REQ-F-029 to 043) describe the same program in slightly different words. The real count of distinct behaviours is under 30, not 43.
2. **Expiry check precondition (REQ-F-019, 036).** The spec says the expiry check runs "when the credit limit check passes". In the COBOL it always runs once the account is found, and 103 overwrites 102.
3. **Order of posting (REQ-F-021 to 026, 038).** The spec implies the transaction is written first. COBOL updates the category balance, then the account, then writes the transaction.
4. **Timestamp (REQ-F-021, 038, 043).** The spec says milliseconds, `SS.MIL0000`. The program takes two digits, hundredths of a second, then `0000`.
5. **Files opened by CBTRN01C (REQ-F-001).** The spec lists three. The program opens six (customer, card and transaction as well) and abends if any is missing.
6. **"Transaction archive" (REQ-F-022, 030).** This is the transaction master file, opened for OUTPUT, which under GnuCOBOL empties it at the start of every run. On z/OS, opening a loaded VSAM file this way is expected to fail unless it was defined reusable, and `TRANFILE.jcl` does not define it so. Either way the spec's word "archive" hides that the program cannot add to an existing master. The Java design appends; this needs a decision from whoever owns the batch schedule.
7. **Job dependencies.** "CBTRN02C → POSTTRAN" and "POSTTRAN → CBTRN02C" are listed as dependencies. POSTTRAN is the JCL that runs CBTRN02C; this is one job, not a cycle.
8. **Open question OQ-002** says no rule covers a failed transaction write or account rewrite. The COBOL is explicit: a failed transaction write abends the job with code 999; a failed account rewrite sets reason 109 and carries on (item 13).

**Missing**

9. **Extra lookup after end of file in CBTRN01C.** After the last record the loop runs the cross-reference and account lookup once more on the previous record: 301 lookups for 300 records, observed. The Java reproduces it so the report matches; it should be confirmed as unwanted and then dropped.
10. **Return code and counts.** CBTRN02C displays processed and rejected counts and sets return code 4 if anything was rejected. Neither is in the spec, and a scheduler depends on the return code.
11. **Working field size.** The projected balance is held in a field one digit shorter (9 digits before the decimal point) than the account amounts (10). Values of a billion or more are truncated before the limit check. Not in the spec; not reachable with the sample data.
12. **Order dependence.** Each posting changes the cycle totals that the next transaction on the same account is checked against. The spec never says the file must be processed in order, one at a time.
13. **Reason code 109.** If the account rewrite fails, the code is set to 109 with the text of 101, after the category balance is already updated, and the transaction is still written and not rejected. Absent from the spec.
14. **Abend behaviour.** Every open, read, write and close failure displays a message and abends with code 999. The spec covers only the status values 0, 12 and 16.
15. **Record layouts.** `data-model.md` is a list of dataset names and which functions use them. It has no fields, lengths, types or keys. Those have to come from the copybooks. It also omits that CBTRN01C opens the customer and card files.
16. **Reject record layout.** The spec says "original data plus trailer". The sizes (350 + 4 + 76 = 430, matching `LRECL=430` in the JCL) are only in the code.
17. **Data encoding.** Nothing says amounts are signed zoned decimals, or that the "ASCII" sample files still carry mainframe sign characters.
18. **Comparison rules are text comparisons.** The expiry check compares two 10-character strings. It works for `YYYY-MM-DD` and silently misbehaves for anything else; the spec calls it a date comparison.

**Unclear**

19. **Is CBTRN01C used at all?** No JCL in the repo runs it. It changes nothing and only prints. It may be a leftover. S6 builds it because the spec has 12 requirements for it, but it is the first candidate to drop.
20. **Traceability gaps.** Five rules for real logic (the main loops and record reads of both programs) are marked "not applicable: working storage initialization" in `traceability.yaml`. They are covered by other requirements here, but the label is wrong and the same pattern may hide logic in other functions.
21. **REQ-F-027 and 028 trace to JCL, not COBOL**, and belong more naturally with backup and archival. Left out of the first build (section 2).
22. **Global precondition "appropriate authorization".** Neither program checks any authorization. It is unclear what this was derived from.
23. **Credit and debit naming.** Positive amounts are added to "cycle credit" and negative ones to "cycle debit", and the limit check is credit minus debit plus amount. With debit held as a negative number this adds the two. The Java copies it exactly; whether it is what the business intends is a question for the owner.
