# transaction-posting

CardDemo daily transaction posting (COBOL `CBTRN01C` and `CBTRN02C`) as a Java 17 Spring Boot service.
This is the foundation (story S0): record formats, schema, loader, the interfaces and their stubs.

## Build and test

```
mvn verify
```

Tests use H2 in PostgreSQL mode and the sample files in `app/data/ASCII`; no Docker needed.

## Run

The jar needs PostgreSQL. Set `POSTING_DB_URL`, `POSTING_DB_USER` and `POSTING_DB_PASSWORD`
(defaults: `jdbc:postgresql://localhost:5432/carddemo`, `carddemo`, `carddemo`). Flyway creates the tables.

```
java -jar target/transaction-posting.jar load --accounts=acctdata.txt --xref=cardxref.txt --tcatbal=tcatbal.txt
java -jar target/transaction-posting.jar post --input=dailytran.txt [--rejects=dalyrejs.txt]
```

With no command the jar starts the REST service.

## Packages (`com.carddemo.posting`)

| Package | Holds |
| --- | --- |
| `record` | `ZonedDecimal`, `RecordFile`, and one Java record per copybook: `DailyTransactionRecord`, `TransactionRecord`, `AccountRecord`, `CardXrefRecord`, `TranCatBalanceRecord`, each with `parse(String)` and `format()`. |
| `store` | One repository per table and `SampleDataLoader`. Schema in `src/main/resources/db/migration`. |
| `validation` | `TransactionValidator`, `ValidationResult`, stub. |
| `posting` | `TransactionPoster`, `Clock`, stubs. |
| `output` | `RejectSink`, stub. |
| `verify` | `verify` command stub. |
| `run` | `CliCommand`, `CommandDispatcher`, `post` and `load` commands. |

## Replacing a stub

Add your implementation as a Spring bean (`@Component`) of the interface. `StubAutoConfiguration`
only supplies a stub when no other bean of that interface exists, so no shared file changes.
A command is replaced by editing its class (`PostCommand`, `VerifyCommand`) or added as a new `CliCommand` bean.
