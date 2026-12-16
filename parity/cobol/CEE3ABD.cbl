      ******************************************************************
      * CEE3ABD - parity helper, not part of CardDemo.
      * Stand-in for the z/OS Language Environment abend service, which
      * GnuCOBOL does not have. CBTRN01C and CBTRN02C call it only after
      * an I/O error. It ends the run with a non-zero return code so
      * run-cobol.sh fails instead of committing partial output.
      * z/OS would end the job with user abend U0999; a process exit
      * code cannot hold 999, so 99 is used.
      ******************************************************************
       IDENTIFICATION DIVISION.
       PROGRAM-ID. CEE3ABD.
       DATA DIVISION.
       LINKAGE SECTION.
       01  ABCODE                   PIC S9(9) BINARY.
       01  TIMING                   PIC S9(9) BINARY.
       PROCEDURE DIVISION USING ABCODE TIMING.
           DISPLAY 'CEE3ABD: ABEND CODE ' ABCODE
           MOVE 99 TO RETURN-CODE
           STOP RUN.
