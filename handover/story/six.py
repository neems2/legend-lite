"""an ingest of six datasets, and four views over it: python six.py <db> [quiet]"""
import sys
from desk import *
import desk
sess = []; _o = opens
def opens2(**k):
    c = _o(**k)
    if ON == "snowflake": sess.append(c.session_id)
    return c
desk.opens = opens2
SIX = ["TRADE", "PRICE", "BOOKS", "ACCOUNTS", "SITES", "RATES"]
M = f"""###Pure
Profile lake::landing {{ tags: [keepAtLeast]; }}
###Lakehouse
Ingest desk::Trades Snapshot<CSV(parseHeader=true, quoteCharacter='\"')> writeMode=BatchMilestoned datasetGroup={G}
[ {'; '.join(f"{d}( ID: Varchar(20)[1], SKU: Varchar(12)[1], QTY: BigInt[1] ) pk=[ ID ]" for d in SIX)}; ]
Ingest desk::Views datasetGroup={G} autoTrigger=true
[ V1( |#I{{desk::Trades.TRADE}}#->latest()->select(~[ID, SKU, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned;
  V2( |#I{{desk::Trades.BOOKS}}#->latest()->select(~[ID, SKU, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned;
  V3( |#I{{desk::Trades.SITES}}#->latest()->select(~[ID, SKU, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned;
  V4( |#I{{desk::Views.V1}}#->latest()->select(~[ID, SKU, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned; ]
Deployment desk::D {{ deploys: [ desk::Trades, desk::Views, {G}::Desk ]; history: desk::H; }}
###DataProduct
DataProduct {G}::Desk {{ title: 'Desk' accessPoints: [ tables ('Its tables') [ valued ('All'): LH(|#I{{desk::Views.V4}}#->latest()) ] ] }}
###Relational
Database desk::DB ( )
###Connection
RelationalDatabaseConnection desk::H {{ store: desk::DB; {conn} }}
"""
def go(day, fs, **k):
    t = time.time()
    try: said = rows(ll.load(M, "desk::D", "desk::Trades", fs, opens=opens2, **k))
    except Exception as e: said = f"{type(e).__name__}: {str(e)[:400]}"
    return said, round(time.time() - t, 2)
def fs(e, bad={}): return {d: file(f"{d.lower()}.csv", bad.get(d, "ID,SKU,QTY\n" + "".join(f"r{i},S{i%4},{i*e}\n" for i in range(5))), folder=f"e{e}{len(bad)}") for d in SIX}
if __name__ == "__main__":
  try:
    ll.deploy(M, "desk::D", opens=opens2); 
    for e in (1, 2):
        sess.clear(); said, took = go(e, fs(e)); print("load", e, took, str(said)[:3000 if e == 2 and "quiet" not in sys.argv else 90], flush=True)
    if "line" not in sys.argv: print("two wrong:", go(3, fs(3, {"BOOKS": "ID,SKU,QTY\nr1,S1,x\n", "SITES": "ID,SKU\nr1,S1\n"})))
    print("two wrong:", go(3, fs(3, {"BOOKS": "ID,SKU,QTY\nr1,S1,1\nr1,S2,2\n", "RATES": "ID,SKU,QTY\nr2,S1,1\nr2,S2,2\n"})))
    print("one empty:", go(3, fs(3, {"RATES": "ID,SKU,QTY\n"})))
    print("the same again:", go(2, fs(2)))
    print(sql(f"SELECT COUNT(*), SUM(QTY) FROM {G}.V4 WHERE LAKE_OUT_ID > 1000"), sql(f"SELECT TABLE_NAME, COUNT(*) FROM {G}.BATCH_METADATA GROUP BY 1 ORDER BY 1"))
    if ON == "snowflake":
      c = _o(); k = c.cursor()
      for s in list(dict.fromkeys(sess[:3])):
        k.execute(f"SELECT query_type, total_elapsed_time/1000, start_time FROM TABLE({SAID['snowflake.database']}.INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(SESSION_ID=>{s}, RESULT_LIMIT=>1000)) ORDER BY start_time")
        R = k.fetchall(); print("session", len(R), "statements; the longest text", max([float(r[1]) for r in R if r[0] == 'CALL'] or [0]), "s; first to last", (R[-1][2]-R[0][2]).total_seconds() if R else '')
        if 'line' in sys.argv:
          k.execute(f"SELECT query_type, start_time, total_elapsed_time/1000, compilation_time/1000, LEFT(REGEXP_REPLACE(query_text,'\\\\s+',' '),90) FROM TABLE({SAID['snowflake.database']}.INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(SESSION_ID=>{s}, RESULT_LIMIT=>1000)) ORDER BY start_time")
          R = k.fetchall()
          for r in R: print('  ', f"{(r[1]-R[0][1]).total_seconds():6.2f} {float(r[2]):6.2f} {float(r[3]):5.2f}", r[0][:12].ljust(12), re.sub(r'(?i)desk_\\w+', '<desk>', r[4]))
  finally: drop()
