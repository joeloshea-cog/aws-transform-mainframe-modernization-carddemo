      ******************************************************************
      * IDXLOAD - parity helper, not part of CardDemo.
      * Loads a text file of fixed-length lines into an indexed file,
      * so the unmodified CBTRN01C and CBTRN02C can open it.
      * @RECLEN@ and @KEYLEN@ are replaced by run-cobol.sh before
      * compiling, once per file layout.
      * The key is the first KEYLEN bytes of the record.
      * Input lines must already be padded to full length (run-cobol.sh
      * does that). Files: DD_SEQIN (in), DD_IDXOUT (out).
      ******************************************************************
       IDENTIFICATION DIVISION.
       PROGRAM-ID. IDXLOAD.
       ENVIRONMENT DIVISION.
       INPUT-OUTPUT SECTION.
       FILE-CONTROL.
           SELECT SEQ-FILE ASSIGN TO SEQIN
                  ORGANIZATION IS SEQUENTIAL
                  FILE STATUS  IS SEQ-STATUS.
           SELECT IDX-FILE ASSIGN TO IDXOUT
                  ORGANIZATION IS INDEXED
                  ACCESS MODE  IS RANDOM
                  RECORD KEY   IS IDX-KEY
                  FILE STATUS  IS IDX-STATUS.
       DATA DIVISION.
       FILE SECTION.
       FD  SEQ-FILE.
       01  SEQ-REC.
           05 SEQ-DATA              PIC X(@RECLEN@).
           05 SEQ-NEWLINE           PIC X.
       FD  IDX-FILE.
       01  IDX-REC                  PIC X(@RECLEN@).
       01  IDX-KEY-REC.
           05 IDX-KEY               PIC X(@KEYLEN@).
       WORKING-STORAGE SECTION.
       01  SEQ-STATUS               PIC XX.
       01  IDX-STATUS               PIC XX.
       01  REC-COUNT                PIC 9(9) VALUE 0.
       PROCEDURE DIVISION.
           OPEN INPUT SEQ-FILE
           IF SEQ-STATUS NOT = '00'
               DISPLAY 'IDXLOAD: OPEN INPUT FAILED, STATUS ' SEQ-STATUS
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           OPEN OUTPUT IDX-FILE
           IF IDX-STATUS NOT = '00'
               DISPLAY 'IDXLOAD: OPEN OUTPUT FAILED, STATUS ' IDX-STATUS
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           PERFORM UNTIL SEQ-STATUS NOT = '00'
               READ SEQ-FILE
               IF SEQ-STATUS = '00'
                   IF SEQ-NEWLINE NOT = X'0A'
                       DISPLAY 'IDXLOAD: LINE ' REC-COUNT
                               ' IS NOT @RECLEN@ BYTES'
                       MOVE 12 TO RETURN-CODE
                       STOP RUN
                   END-IF
                   WRITE IDX-REC FROM SEQ-DATA
                   IF IDX-STATUS NOT = '00'
                       DISPLAY 'IDXLOAD: WRITE FAILED, STATUS '
                               IDX-STATUS ' KEY ' IDX-KEY
                       MOVE 12 TO RETURN-CODE
                       STOP RUN
                   END-IF
                   ADD 1 TO REC-COUNT
               END-IF
           END-PERFORM
           IF SEQ-STATUS NOT = '10'
               DISPLAY 'IDXLOAD: READ FAILED, STATUS ' SEQ-STATUS
               MOVE 12 TO RETURN-CODE
               STOP RUN
           END-IF
           CLOSE SEQ-FILE IDX-FILE
           DISPLAY 'IDXLOAD: ' REC-COUNT ' RECORDS'
           STOP RUN.
