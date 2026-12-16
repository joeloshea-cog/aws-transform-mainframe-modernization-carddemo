# AWS Transform output

Reverse-engineered specs for the CardDemo COBOL application, one folder per business function.

Requirements are the distinct `REQ-` IDs defined in each `requirements.md`. COBOL programs are the distinct `cbl/` source paths named in each `traceability.yaml`.

| Business function folder | Requirements | COBOL programs |
| --- | ---: | ---: |
| `CustomerandAccountDataManagement` | 45 | 4 |
| `DataBackup,Archival,andIndexing` | 23 | 0 |
| `DataStoreInitializationandLifecycle` | 19 | 0 |
| `FileAccessControlandDataCoordination` | 36 | 1 |
| `InteractiveNavigationandMenuControl` | 614 | 18 |
| `Security,Validation,andApplicationSetup` | 27 | 1 |
| `StatementandReportGeneration` | 112 | 4 |
| `TransactionProcessingandValidation` | 43 | 2 |
