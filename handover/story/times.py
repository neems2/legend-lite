import sys; n = int(sys.argv[1]); sys.argv = ["x", "snowflake"]
from desk import *
H, P = "ID,DAY,BOOK,SKU,QTY\n", "SKU,PX\n"; day = "2026-11-02"
sess = []
_o = opens
def opens2():
    c = _o(); sess.append(c.session_id); return c
import desk; desk.opens = opens2
M = model()
try:
    ll.deploy(M, "desk::D", opens=opens2)
    per = 5
    for e in (1, 2):
        fs = [file("trades.csv", H + "".join(f"r{e}-{j}-{i},{day},b,S{i%4},{i}\n" for i in range(per)), folder=f"e{e}f{j}") for j in range(n)]
        p = file("prices.csv", P + "".join(f"S{i},{e}\n" for i in range(4)), folder=f"p{e}")
        sess.clear(); said, took = load(M, day, {"TRADE": fs, "PRICE": p}); print(e, took, str(said)[:120], flush=True)
    c = _o(); k = c.cursor()
    for s in list(sess):
        k.execute(f"SELECT query_type, total_elapsed_time/1000, compilation_time/1000, LEFT(REGEXP_REPLACE(query_text,'\\\\s+',' '),110), error_code FROM TABLE({SAID['snowflake.database']}.INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(SESSION_ID=>{s}, RESULT_LIMIT=>1000)) ORDER BY start_time")
        R = k.fetchall(); print("session", len(R), "statements,", round(float(sum(r[1] for r in R if r[0] != 'CALL')),1), "s in all")
        for r in R: print("  ", r[0][:14].ljust(14), f"{float(r[1]):6.2f} {float(r[2]):5.2f}", r[4] or "", re.sub(r"(?i)desk_\w+", "<desk>", r[3]))
finally: drop()
