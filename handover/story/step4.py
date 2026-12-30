"""Step 4 on one database: python step4.py <db>. What a person reads when a row, or a file, is wrong."""
from desk import *
H = "ID,DAY,BOOK,SKU,QTY\n"; day = "2026-11-02"
good = [f"r{i},{day},b,S{i%4},{i}" for i in range(1, 200)]
def trades(name, **at):
    rows_ = list(good)
    for n, row in at.items(): rows_[int(n[1:]) - 1] = row
    return file(name, H + "\n".join(rows_) + "\n", folder=f"f{name}{len(at)}{time.time()}")
prices = lambda: file("prices.csv", "SKU,PX\n" + "".join(f"S{i},1.5\n" for i in range(4)), folder=str(time.time()))
def says(what, m, files, **k):
    try: got = rows(ll.load(m, "desk::D", "desk::Trades", files, opens=opens, attributes={"businessDate": day}, **k))
    except Exception as e: got = f"{type(e).__name__}({getattr(e,'raise_','-')}): {e}"
    show(what, got if isinstance(got, list) else got.replace(str(D), "<folder>"))
try:
    M = model(); ll.deploy(M, "desk::D", opens=opens)
    says("a wrong date, row 117", M, {"TRADE": trades("emea.csv", r117="r117,11/02/2026,b,S1,1"), "PRICE": prices()})
    says("a wrong number in the second of three files", M, {"TRADE": [trades("emea.csv"), file("amer.csv", H + "x1,2026-11-02,b,S1,1\nx2,2026-11-02,b,S1,1.5\n", "am"), file("apac.csv", H + "y1,2026-11-02,b,S1,1\n", "ap")], "PRICE": prices()})
    says("no number at all", M, {"TRADE": trades("emea.csv", r3="r3,2026-11-02,b,S1,ten"), "PRICE": prices()})
    says("a price that is none", M, {"TRADE": trades("emea.csv"), "PRICE": file("prices.csv", "SKU,PX\nS1,1.5\nS2,n/a\n", "pp")})
    says("a missing key", M, {"TRADE": trades("emea.csv", r9=",2026-11-02,b,S1,1"), "PRICE": prices()})
    says("a text too long", M, {"TRADE": trades("emea.csv", r9="r9,2026-11-02,a book with a long name,S1,1"), "PRICE": prices()})
    says("a row cut short", M, {"TRADE": trades("emea.csv", r9="r9,2026-11-02,b"), "PRICE": prices()})
    says("all right", M, {"TRADE": trades("emea.csv"), "PRICE": prices()})
    big = file("big.csv", H + "".join(f"b{i},{day},\"a\nbook\",S1,{i if i != 899_999 else 'x'}\n" for i in range(1, 900_001)), "big")
    says(f"a large file, {os.path.getsize(big)//1_000_000} MB, row 899999 wrong", M, {"TRADE": big, "PRICE": prices()})
finally: drop()
