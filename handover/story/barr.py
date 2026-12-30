"""Trades and prices come by loads of their own; the views wait for both. The prices are refused one evening."""
from desk import *
B = """barrier={latest |
    $latest->filter(r | !$r.is_new || $r.batch_attributes->to(@desk::Info).businessDate->isEmpty())->size() == 0
 && $latest->extend(~DAY: r | $r.batch_attributes->to(@desk::Info).businessDate)->distinct(~[DAY])->size() == 1}"""
C = "CSV(parseHeader=true, quoteCharacter='\"')"
M = f"""###Pure
Class desk::Info {{ businessDate: StrictDate[1]; }}
###Lakehouse
Ingest desk::Trades Delta<{C}> writeMode=BatchMilestoned datasetGroup={G} batchAttributesType=desk::Info
[ TRADE( ID: Varchar(20)[1], SKU: Varchar(12)[1], QTY: BigInt[1] ) pk=[ ID ]; ]
Ingest desk::Prices Delta<{C}> writeMode=BatchMilestoned datasetGroup={G} batchAttributesType=desk::Info
[ PRICE( SKU: Varchar(12)[1], PX: Decimal(18,4) ) pk=[ SKU ]; ]
Ingest desk::Views datasetGroup={G} autoTrigger=true batchAttributesType=desk::Info {B}
[ VALUED( |#I{{desk::Trades.TRADE}}#->latest()->select(~[ID, SKU, QTY])->join(#I{{desk::Prices.PRICE}}#->latest()->select(~[SKU, PX])->rename(~SKU, ~PSKU), meta::pure::functions::relation::JoinKind.LEFT, {{t, p|$t.SKU == $p.PSKU}})->select(~[ID, SKU, QTY, PX]) ) pk=[ ID ] writeMode=BatchMilestoned; ]
Deployment desk::D {{ deploys: [ desk::Trades, desk::Prices, desk::Views, {G}::Desk ]; history: desk::H; }}
###DataProduct
DataProduct {G}::Desk {{ title: 'Desk' accessPoints: [ tables ('Its tables') [ valued ('Trades at their prices'): LH(|#I{{desk::Views.VALUED}}#->latest()->select(~[ID, SKU, QTY, PX])) ] ] }}
###Relational
Database desk::DB ( )
###Connection
RelationalDatabaseConnection desk::H {{ store: desk::DB; {conn} }}
"""

try:
    ll.deploy(M, "desk::D", opens=opens)
    def one(i, ing, d, text):
        t = time.time()
        r = ll.load(M, "desk::D", ing, {d: file(d.lower() + ".csv", text, folder=f"e{i}")}, attributes={"businessDate": f"2026-11-{i:02d}"}, opens=opens)
        return round(time.time() - t, 2), len(rows(r))
    for i in range(2, 9):
        try: a = one(i, "desk::Trades", "TRADE", "ID,SKU,QTY\n" + "".join(f"r{n},S1,{n*i}\n" for n in range(200)))
        except Exception as e: a = str(e)[:90]
        try: b = one(i, "desk::Prices", "PRICE", f"SKU,PX\nS1,{i}\n")
        except Exception as e: b = str(e)[:90]
        print(i, a, b, flush=True)
    print(sql(f"SELECT COUNT(*), MAX(px) FROM {G}.valued"))
finally: drop()
