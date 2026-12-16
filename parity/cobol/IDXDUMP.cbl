      ******************************************************************
      * IDXDUMP - parity helper, not part of CardDemo.
      * Writes an indexed file to text, one record per line, in key
      * order. Trailing spaces are kept, so every line is full length.
      * @RECLEN@ and @KEYLEN@ are replaced by run-cobol.sh before
      * compiling, once per file layout.
      * Files: DD_IDXIN (in), DD_SEQOUT (out).
      ******************************************************************
       IDENTIFICATION DIVISION.
       PROGRAM-ID. IDXDUMP.
       ENVIRONMENT DIVISION.
       INPUT-OUTPUT SECTION.
       FILE-CONTROL.
           SELECT IDX-FILE ASSIGN TO IDXIN
                  ORGANIZATION IS INDEXED
                  ACCESS MODE  IS SEQUENTIAL
                  RECORD KEY   IS IDX-KEY
                  FILE STATUS  IS IDX-STATUS.
           SELECT SEQ-FILE ASSIGN TO SEQOUT
                  ORGANIZATION IS SEQUENTIAL
                  FILE STATUS  IS SEQ-STATUS.
       DATA DIVISION.
       FILE SECTION.
       FD  IDX-FILE.
       01  IDX-REC                  PIC X(@RECLEN@).
       01  IDX-KEY-REC.
           05 IDX-KEY               PIC X(@KEYLEN@).
       FD  SEQ-FILE.
       01  SEQ-REC.
           05 SEQ-DATA              PIC X(@RECLEN@).
           05 SEQ-NEWLINE           PIC X.
       WORKING-STORAGE SECTION.
       01  SEQ-STATUS               PIC XX.
       01  IDX-STATUS               PIC XX.
       01  REC-COUNT                PIC 9(9) VALUE 0.
       PROCEDURE DIVISION.
           OPEN INPUT IDX-FILE
           IF IDX-STATUS NOT = '00'
               DISPLAY 'IDXDUMP: OPEN INPUT FAILED, STATUS ' IDX-STATUS
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           OPEN OUTPUT SEQ-FILE
           IF SEQ-STATUS NOT = '00'
               DISPLAY 'IDXDUMP: OPEN OUTPUT FAILED, STATUS ' SEQ-STATUS
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           PERFORM UNTIL IDX-STATUS NOT = '00'
               READ IDX-FILE NEXT RECORD
               IF IDX-STATUS = '00'
                   MOVE IDX-REC TO SEQ-DATA
                   MOVE X'0A'   TO SEQ-NEWLINE
                   WRITE SEQ-REC
                   ADD 1 TO REC-COUNT
               END-IF
           END-PERFORM
           IF IDX-STATUS NOT = '10'
               DISPLAY 'IDXDUMP: READ FAILED, STATUS ' IDX-STATUS
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           CLOSE SEQ-FILE IDX-FILE
           DISPLAY 'IDXDUMP: ' REC-COUNT ' RECORDS'
           STOP RUN.
