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
    many = {e: fs(e) for e in range(1, 6)}
    for turn in ("five at once", "the same five again, at once"):
        t = [threading.Thread(target=one, args=(e, f)) for e, f in many.items()]
        [x.start() for x in t]; [x.join() for x in t]
        print(turn, {e: (s[0].split('dataset=ACCOUNTS ')[1] if isinstance(s, list) else s[:200], took) for e, (s, took) in said.items()}, flush=True)
        print("   ", held(), flush=True)
    before = held()
    for how in ("SYSTEM$ABORT_SESSION", "SYSTEM$CANCEL_QUERY"):
        for phase in ('"__LANDED_%', 'UPDATE%"TRADE"%', 'INSERT INTO%"RATES"%'):
            sess.clear(); f = fs(9); t = threading.Thread(target=one, args=(9, f)); t.start()
            while not sess: time.sleep(.05)
            c = _o(); k = c.cursor(); s = sess[0]; done = False
            while t.is_alive() and not done:
                k.execute(f"SELECT QUERY_ID, QUERY_TEXT, EXECUTION_STATUS FROM TABLE({SAID['snowflake.database']}.INFORMATION_SCHEMA.QUERY_HISTORY_BY_SESSION(SESSION_ID=>{s}, RESULT_LIMIT=>200)) ORDER BY START_TIME")
                r = k.fetchall(); top = [q for q, x, e in r if x.startswith("DECLARE n INTEGER; answer")]
                like = re.compile(".*".join(re.escape(p) for p in phase.split("%")), re.S)
                if top and any(like.search(x) and not x.startswith(("DECLARE", "BEGIN", "PUT", "CREATE")) for _, x, _ in r):
                    print(how, phase, k.execute(f"SELECT {how}({s})" if "SESSION" in how else f"SELECT {how}('{top[0]}')").fetchone()[0][:60], len(r), "statements by then"); done = True
            t.join(); print("   the load:", str(said[9])[:230]); time.sleep(3)
            now = held(); print("   nothing left:", now == before, "" if now == before else now, flush=True)
    print("the next run:", str(go(9, fs(9)))[:200]); print("   ", held())
finally: drop()
