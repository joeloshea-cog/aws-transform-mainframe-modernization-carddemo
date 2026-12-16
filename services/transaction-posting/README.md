# transaction-posting

CardDemo daily transaction posting (COBOL `CBTRN01C` and `CBTRN02C`) as a Java 17 Spring Boot service.

## Build and test

```
mvn verify
```

Tests use H2 in PostgreSQL mode and the sample files in `app/data/ASCII`; no Docker needed.

### Parity gate

`ParityTest` runs `load`, `post`, `export` and `verify` on two datasets (`app/data/ASCII` and
`parity/data/edge`) and compares each output byte for byte with the COBOL output committed in
`parity/expected/` (see `parity/README.md`). Only the processing timestamp, bytes 305 to 330 of a
transaction record, is blanked on both sides. A difference fails the build with the file, record
number and column, for example `sample/dalyrejs.txt: record 17, column 354: COBOL has '2', Java has '3'`.
When it fails, the COBOL is right: change the Java, not `parity/expected/`.

```
mvn test -Dtest='ParityTest,RestParityTest'    # the gate alone
../../parity/check-requirements.sh             # lists in-scope requirements no test names or tags
```

## Run

The jar needs PostgreSQL. Set `POSTING_DB_URL`, `POSTING_DB_USER` and `POSTING_DB_PASSWORD`
(defaults: `jdbc:postgresql://localhost:5432/carddemo`, `carddemo`, `carddemo`). Flyway creates the tables.

```
java -jar target/transaction-posting.jar load --accounts=acctdata.txt --xref=cardxref.txt --tcatbal=tcatbal.txt
java -jar target/transaction-posting.jar post --input=dailytran.txt [--rejects=dalyrejs.txt]
java -jar target/transaction-posting.jar export accounts|tcatbal|transactions --output=<file>
java -jar target/transaction-posting.jar verify --input=dailytran.txt [--output=report.txt]
```

`post` exits 0, 4 if any transaction was rejected, 16 if the run stopped on a failure.
`post` adds to the `transaction` table; COBOL starts each run with an empty transaction file.

With no command the jar starts the REST service: `POST /runs` (multipart field `file`), `GET /runs/{id}`, `GET /runs/{id}/rejects`.

## Packages (`com.carddemo.posting`)

| Package | Holds |
| --- | --- |
| `record` | `ZonedDecimal`, `RecordFile`, and one Java record per copybook: `DailyTransactionRecord`, `TransactionRecord`, `AccountRecord`, `CardXrefRecord`, `TranCatBalanceRecord`, each with `parse(String)` and `format()`. |
| `store` | One repository per table and `SampleDataLoader`. Schema in `src/main/resources/db/migration`. |
| `validation` | `TransactionValidator`, `ValidationResult`, `CobolTransactionValidator`. |
| `posting` | `TransactionPoster`, `Clock`, `DatabaseTransactionPoster`. |
| `output` | `RejectSink`, `FileAndTableRejectSink`, `RejectsController`, `TableExporter`, `export` command. |
| `verify` | `VerifyReport` and the `verify` command (CBTRN01C). |
| `run` | `PostingRunner` (the CBTRN02C loop), `RunController`, `CliCommand`, `CommandDispatcher`, `post` and `load` commands. |

## Replacing a stub

Add your implementation as a Spring bean (`@Component`) of the interface. `StubAutoConfiguration`
only supplies a stub when no other bean of that interface exists, so no shared file changes.
A command is replaced by editing its class (`PostCommand`, `VerifyCommand`) or added as a new `CliCommand` bean.
