"""A delivery taken back by hand, as one more batch that puts the rows back as they were before it."""
from desk import *
day=lambda d:{"businessDate":d}
H="ID,DAY,BOOK,SKU,QTY\n"
def T(*r): return file("t.csv",H+"\n".join(r)+"\n",str(time.time()))
def P(**r): return file("p.csv","SKU,PX\n"+"\n".join(f"{k},{v}" for k,v in r.items())+"\n",str(time.time()))
Q=lambda t,c,w="LAKE_OUT_ID=999999999": sorted(map(str,sql(f"SELECT {c} FROM {G}.{t} WHERE {w}")))
def state(w): 
    print("-",w); 
    for t,c in (("TRADE","ID,QTY"),("PRICE","SKU,PX"),("VALUED","ID,QTY,PX")): print("   ",t,Q(t,c),flush=True)
try:
    M=model(); ll.deploy(M,"desk::D",opens=opens)
    print(load(M,"2026-12-21",{"TRADE":T("a,2026-12-21,b,S1,1","b,2026-12-21,b,S2,2"),"PRICE":P(S1=10,S2=20)}))
    state("Monday"); good=[Q(t,c) for t,c in (("TRADE","ID,QTY"),("PRICE","SKU,PX"),("VALUED","ID,QTY,PX"))]
    print(load(M,"2026-12-22",{"TRADE":T("a,2026-12-21,b,S1,1","c,2026-12-22,b,S1,3"),"PRICE":P(S1=1000,S3=5)}))
    state("Tuesday, wrong")
    cols={"TRADE":"ID,DAY,BOOK,SKU,QTY","PRICE":"SKU,PX"}
    print([ (r[0],r[1]) for r in sql(f"SELECT column_name, data_type FROM information_schema.columns WHERE lower(table_schema)=lower('{G}') AND lower(table_name)='batch_metadata' ORDER BY ordinal_position")])
    for t in ("TRADE","PRICE"):
        allc=[r[0] for r in sql(f"SELECT column_name FROM information_schema.columns WHERE lower(table_schema)=lower('{G}') AND lower(table_name)=lower('{t}') ORDER BY ordinal_position")]
        keep=[c for c in allc if c.upper() not in("LAKE_IN_ID","LAKE_OUT_ID")]
        k=",".join(keep)
        sql(f"UPDATE {G}.{t} SET LAKE_OUT_ID=2 WHERE LAKE_IN_ID=2 AND LAKE_OUT_ID=999999999")
        sql(f"INSERT INTO {G}.{t} ({k},LAKE_IN_ID,LAKE_OUT_ID) SELECT {k},3,999999999 FROM {G}.{t} WHERE LAKE_OUT_ID=1")
    mc=[r[0] for r in sql(f"SELECT column_name FROM information_schema.columns WHERE lower(table_schema)=lower('{G}') AND lower(table_name)='batch_metadata' ORDER BY ordinal_position")]
    sel=",".join("3" if c.upper()=="TABLE_BATCH_ID" else "'taken back'" if c.upper()=="INGEST_REQUEST_ID" else c for c in mc)
    sql(f"INSERT INTO {G}.BATCH_METADATA ({','.join(mc)}) SELECT {sel} FROM {G}.BATCH_METADATA WHERE TABLE_BATCH_ID=1 AND lower(CAST(TABLE_NAME AS VARCHAR)) NOT LIKE '%valued%'")
    try: sql(f"UPDATE {G}.BATCH_LOCK SET BATCH_ID=3 WHERE INGEST='desk::Trades'")
    except Exception as e: print(type(e).__name__, str(e)[:200])
    state("taken back, before the view")
    print(rows(ll.refresh(M,"desk::D","desk::Views",opens=opens)))
    state("taken back, and refreshed")
    print("as before:",good==[Q(t,c) for t,c in (("TRADE","ID,QTY"),("PRICE","SKU,PX"),("VALUED","ID,QTY,PX"))])
    print("Tuesday as it was known then:",Q("VALUED","ID,QTY,PX","LAKE_IN_ID<=2 AND LAKE_OUT_ID>=2"))
    print(load(M,"2026-12-22",{"TRADE":T("a,2026-12-21,b,S1,7"),"PRICE":P(S1=11)})); state("the right one")
    # what a later delivery said again leaves no trace
    print(load(M,"2026-12-23",{"TRADE":T("a,2026-12-21,b,S1,7"),"PRICE":P(S1=11)}, request="wednesday"))
    print("versions of a:",Q("TRADE","ID,QTY,LAKE_IN_ID,LAKE_OUT_ID","ID='a'"))
finally: drop()
