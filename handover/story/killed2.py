"""Six datasets on Snowflake: several loads of one ingest at once; and a load whose session, or whose text, is ended while its parts run."""
import sys, threading
sys.argv = ["x", "snowflake"]
from six import *
import six, desk
_o = six._o
M6 = M.replace("autoTrigger=true", "")
six.M = M6
def held():
    c = _o(); k = c.cursor()
    out = {d: k.execute(f'SELECT COUNT(*), COUNT_IF(LAKE_OUT_ID = 999999999), COALESCE(MAX(LAKE_IN_ID),0) FROM {G}.{d}').fetchone() for d in SIX}
    out["record"] = k.execute(f"SELECT TABLE_BATCH_ID, COUNT(*) FROM {G}.BATCH_METADATA GROUP BY 1 ORDER BY 1").fetchall(); c.close(); return out
try:
    ll.deploy(M6, "desk::D", opens=opens2)
    said = {}
    def one(e, f): said[e] = go(e, f)
    go(1, fs(1))
    before = held()
    for how in ("SYSTEM$CANCEL_QUERY", "SYSTEM$ABORT_SESSION"):
        for phase in ('"__LANDED_%', 'UPDATE%"TRADE"%', 'INSERT INTO%"RATES"%'):
            before = held(); nth = globals().get("nth", 20) + 1
            sess.clear(); f = fs(nth); t = threading.Thread(target=one, args=(nth, f)); t.start()
            while not sess: time.sleep(.05)
            c = _o(); k = c.cursor(); s = sess[0]; done = False
            while t.is_alive() and not done:
                k.execute(f"SELECT QUERY_ID, QUERY_TEXT, EXECUTION_STATUS FROM TABLE({SAID['snowflake.database']}.INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(SESSION_ID=>{s}, RESULT_LIMIT=>200)) ORDER BY START_TIME")
                r = k.fetchall(); top = [q for q, x, e in r if x.startswith("DECLARE n INTEGER; answer")]
                like = re.compile(".*".join(re.escape(p) for p in phase.split("%")), re.S)
                if top and any(like.search(x) and not x.startswith(("DECLARE", "BEGIN", "PUT", "CREATE")) for _, x, _ in r):
                    print(how, phase, k.execute(f"SELECT {how}({s})" if "SESSION" in how else f"SELECT {how}('{top[0]}')").fetchone()[0][:60], len(r), "statements by then"); done = True
            t.join(); print("   the load:", str(said[nth])[:230]); time.sleep(3)
            now = held(); print("   nothing left:", now == before, "" if now == before else now, flush=True)
            if now == before: print("   the next run:", str(go(nth, f))[:150]); print("   ", held()["record"][-1], held()["TRADE"])
finally: drop()
