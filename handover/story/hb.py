from desk import *
try:
    M=model(write="BatchMilestoned",kind="Snapshot"); ll.deploy(M,"desk::D",opens=opens)
    p=lambda: file("p.csv","SKU,PX\nS1,1\n",str(time.time())); a={"businessDate":"2026-11-02"}
    H=b'ID,DAY,BOOK,SKU,QTY,"no\nte"'
    good=b'a,2026-11-02,b,S1,1,\r\nb,2026-11-02,b,S1,2,\r\n'
    say=lambda f,**k: print(load(M,"2026-11-02",{"TRADE":f,"PRICE":p()},**k)[0])
    say(file("t.csv",(b"ID,DAY,BOOK,SKU,QTY\r\n"+good.replace(b",\r\n",b"\r\n"))))
    say(file("u.csv",H+b"\r\n"+good+b"c,2026-11-02,b,S1,2,\r\n"))
    say(file("u.csv",H+b"\r\n"+good+b"c,2026-11-02,b,S1,2,\r\n"),may_be_empty=["TRADE"])
    print(sql(f"SELECT count(*) FROM {G}.TRADE WHERE LAKE_OUT_ID=999999999"))
finally: drop()
