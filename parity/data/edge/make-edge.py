#!/usr/bin/env python3
"""Writes the hand-made "edge" dataset in this directory.

The sample data in app/data/ASCII only ever produces reject code 102.
This dataset covers the other outcomes of CBTRN02C. All values are made
up. The files use the same layouts as app/data/ASCII (copybooks
CVACT01Y, CVACT03Y, CVTRA01Y, CVTRA06Y).

cases.tsv holds the outcome each transaction was designed to give.
parity/check-expected.sh compares it with what the COBOL actually did.

Run from anywhere: python3 parity/data/edge/make-edge.py
"""
from decimal import Decimal
from pathlib import Path

HERE = Path(__file__).resolve().parent
POS = "{ABCDEFGHI"
NEG = "}JKLMNOPQR"


def zoned(amount, digits):
    """Signed zoned decimal with two decimal places: 504.77 -> 0000005047G."""
    cents = int((Decimal(amount) * 100).to_integral_exact())
    text = f"{abs(cents):0{digits}d}"
    assert len(text) == digits, amount
    return text[:-1] + (NEG if cents < 0 else POS)[int(text[-1])]


def account(acct_id, limit, expiry, balance="0", cyc_credit="0", cyc_debit="0"):
    rec = (
        f"{acct_id:011d}" + "Y"
        + zoned(balance, 12) + zoned(limit, 12) + zoned(limit, 12)
        + "2015-01-01" + expiry + expiry
        + zoned(cyc_credit, 12) + zoned(cyc_debit, 12)
        + "A000000000"
    )
    return rec.ljust(300)


def xref(card, acct_id):
    return f"{card}{acct_id:09d}{acct_id:011d}"


def tcatbal(acct_id, type_cd, cat_cd, balance):
    return f"{acct_id:011d}{type_cd}{cat_cd:04d}" + zoned(balance, 11) + "0" * 22


def tran(seq, card, amount, type_cd="01", cat_cd=1, orig_ts="2022-06-10 19:27:53.000000"):
    desc = "Return item at Edge Store" if Decimal(amount) < 0 else "Purchase at Edge Store"
    rec = (
        f"{seq:016d}" + type_cd + f"{cat_cd:04d}" + "POS TERM".ljust(10)
        + desc.ljust(100) + zoned(amount, 11) + "800000000"
        + "Edge Store".ljust(50) + "Edgeville".ljust(50) + "00000".ljust(10)
        + card + orig_ts.ljust(26) + " " * 26 + " " * 20
    )
    assert len(rec) == 350
    return rec


def card(n):
    return f"40000000000000{n:02d}"


UNKNOWN_CARD = "4999999999999999"

ACCOUNTS = [
    # id, credit limit, expiry, balance, cycle credit, cycle debit
    account(1, "1000.00", "2030-12-31", balance="100.00"),
    account(2, "5000.00", "2022-06-09"),            # expired the day before
    account(3, "100.00", "2020-01-01"),             # expired and low limit
    account(4, "500.00", "2030-12-31"),             # limit boundary
    account(5, "5000.00", "2022-06-10"),            # expires on the transaction date
    account(6, "100.00", "2030-12-31"),             # order dependence
    account(7, "300.00", "2030-12-31", balance="150.00",
            cyc_credit="200.00", cyc_debit="-50.00"),  # cycle totals already set
]

# Card 99 points at account 99, which has no account record.
XREFS = [xref(card(n), n) for n in (1, 2, 3, 4, 5, 6, 7, 99)]

TCATBALS = [
    tcatbal(1, "01", 1, "25.00"),
    tcatbal(4, "01", 1, "0.00"),
    tcatbal(5, "01", 1, "0.00"),
    tcatbal(6, "01", 1, "0.00"),
    tcatbal(7, "01", 1, "150.00"),
]

# (transaction record, expected reject code or 0 when posted, what it shows)
CASES = [
    (tran(1, card(1), "50.00"), 0,
     "Posted. Category balance (1, 01, 0001) exists and is updated."),
    (tran(2, UNKNOWN_CARD, "10.00"), 100,
     "Card is not in the cross-reference file."),
    (tran(3, card(99), "10.00"), 101,
     "Card is known but its account 99 has no account record."),
    (tran(4, card(4), "500.00"), 0,
     "Posted. Exactly equal to the credit limit."),
    (tran(5, card(4), "0.01"), 102,
     "One cent over the limit after transaction 4."),
    (tran(6, card(2), "10.00"), 103,
     "Account expired the day before; well within the limit."),
    (tran(7, card(3), "500.00"), 103,
     "Over the limit and after expiry: 103 overwrites 102."),
    (tran(8, card(3), "10.00"), 103,
     "After expiry only, same account as 7."),
    (tran(9, card(5), "10.00"), 0,
     "Posted. Transaction date equals the expiry date."),
    (tran(10, card(5), "10.00", orig_ts="2022-06-11 00:00:00.000000"), 103,
     "One day after the expiry date."),
    (tran(11, card(1), "-20.00", type_cd="03"), 0,
     "Posted. Negative amount goes to cycle debit; category balance (1, 03, 0001) is created."),
    (tran(12, card(1), "0.00", cat_cd=2), 0,
     "Posted. Zero amount; category balance (1, 01, 0002) is created with zero."),
    (tran(13, card(6), "60.00"), 0,
     "Posted. Limit 100, first purchase."),
    (tran(14, card(6), "60.00"), 102,
     "60 + 60 is over 100: depends on transaction 13 being posted first."),
    (tran(15, card(6), "-30.00"), 0,
     "Posted. A return on account 6."),
    (tran(16, card(6), "60.00"), 102,
     "Credit 60 minus debit -30 plus 60 is 150: the return made the check stricter (plan section 6, item 23)."),
    (tran(17, card(6), "10.00"), 0,
     "Posted. 60 minus -30 plus 10 is exactly 100."),
    (tran(18, card(7), "50.00"), 0,
     "Posted. Starting cycle totals 200 and -50: 200 minus -50 plus 50 is exactly 300."),
    (tran(19, card(7), "0.01"), 102,
     "One cent over on account 7."),
    (tran(20, card(4), "-500.00"), 0,
     "Posted. Return of the full amount on account 4."),
    (tran(21, card(4), "0.01"), 102,
     "Balance is back to zero but credit 500 minus debit -500 plus 0.01 is over 500."),
    (tran(22, card(1), "50.00"), 0,
     "Posted. Same category balance as transaction 1, updated a second time."),
    (tran(23, card(2), "-5.00"), 103,
     "A return on an expired account is rejected too."),
]


def write(name, lines):
    (HERE / name).write_text("".join(line + "\n" for line in lines), encoding="ascii")


write("acctdata.txt", ACCOUNTS)
write("cardxref.txt", XREFS)
write("tcatbal.txt", TCATBALS)
write("dailytran.txt", [c[0] for c in CASES])
write("cases.tsv", ["transaction_id\texpected_code\twhat_it_shows"]
      + [f"{c[0][:16]}\t{c[1]:04d}\t{c[2]}" for c in CASES])
