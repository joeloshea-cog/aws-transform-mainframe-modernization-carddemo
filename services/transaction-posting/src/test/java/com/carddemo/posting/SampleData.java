package com.carddemo.posting;

import java.nio.file.Path;

/** The sample files in app/data/ASCII. Tests run with the module directory as working directory. */
public final class SampleData {

    public static final Path DIR = Path.of(System.getProperty("carddemo.sampleDir", "../../app/data/ASCII"));
    public static final Path DAILY_TRANSACTIONS = DIR.resolve("dailytran.txt");
    public static final Path ACCOUNTS = DIR.resolve("acctdata.txt");
    public static final Path CARD_XREF = DIR.resolve("cardxref.txt");
    public static final Path TRAN_CAT_BALANCES = DIR.resolve("tcatbal.txt");

    private SampleData() {
    }
}
