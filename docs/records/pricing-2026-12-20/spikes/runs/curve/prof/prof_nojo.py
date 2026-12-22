"""Profile the curve spike's bootstrap SQL (as lite wrote it for DuckDB) on DuckDB 2.0.1 at S quote sets: the total,
then DuckDB's own per-operator times (JSON profiling), summed by operator type, and the recursive CTEs' share.
usage: prof.py <sql file> <S> <data dir>"""
import sys, time, json, collections
import duckdb

sql_file, S, data = sys.argv[1], int(sys.argv[2]), sys.argv[3]
c = duckdb.connect()
c.execute("SET disabled_optimizers = 'projection_pullup,join_order'")
c.execute("SET threads = 4")
ddl = [
 'CREATE TABLE cals ("cal" VARCHAR(10) NOT NULL, "ci" INTEGER NOT NULL)',
 'CREATE TABLE holiday ("hcal" VARCHAR(10) NOT NULL, "hd" DATE NOT NULL)',
 'CREATE TABLE knots ("curve" VARCHAR(10) NOT NULL, "pillar" VARCHAR(5) NOT NULL, "kd" DATE NOT NULL, "z" DOUBLE NOT NULL)',
 'CREATE TABLE curves ("curve" VARCHAR(10) NOT NULL, "cid" INTEGER NOT NULL, "interp" VARCHAR(20) NOT NULL, "extrap" VARCHAR(20) NOT NULL)',
 'CREATE TABLE legs ("trade" INTEGER NOT NULL, "leg" INTEGER NOT NULL, "dir" INTEGER NOT NULL, "kind" VARCHAR(8) NOT NULL, "ccy" VARCHAR(3) NOT NULL, "notional" DOUBLE NOT NULL, "start_d" DATE NOT NULL, "end_d" DATE NOT NULL, "months" INTEGER NOT NULL, "cal" VARCHAR(10) NOT NULL, "bdc" VARCHAR(4) NOT NULL, "eom" INTEGER NOT NULL, "paycal" VARCHAR(10) NOT NULL, "paylag" INTEGER NOT NULL, "dc" VARCHAR(10) NOT NULL, "rate" DOUBLE NOT NULL, "idx" VARCHAR(10) NOT NULL, "lookback" INTEGER NOT NULL, "lockout" INTEGER NOT NULL, "shift" INTEGER NOT NULL)',
 'CREATE TABLE indices ("idx" VARCHAR(10) NOT NULL, "tenor" INTEGER NOT NULL, "fixdays" INTEGER NOT NULL, "icl" VARCHAR(10) NOT NULL, "ibdc" VARCHAR(4) NOT NULL, "ieom" INTEGER NOT NULL, "idc" VARCHAR(10) NOT NULL, "pcurve" VARCHAR(10) NOT NULL)',
 'CREATE TABLE fras ("trade" INTEGER NOT NULL, "fidx" VARCHAR(10) NOT NULL, "fv" DATE NOT NULL, "fm" DATE NOT NULL, "k" DOUBLE NOT NULL, "notional" DOUBLE NOT NULL, "dir" INTEGER NOT NULL)',
 'CREATE TABLE deposits ("trade" INTEGER NOT NULL, "ccy" VARCHAR(3) NOT NULL, "notional" DOUBLE NOT NULL, "ds" DATE NOT NULL, "de" DATE NOT NULL, "k" DOUBLE NOT NULL, "dc" VARCHAR(10) NOT NULL)',
 'CREATE TABLE days ("n" INTEGER NOT NULL)',
 'CREATE TABLE scen ("sid" INTEGER NOT NULL, "scurve" VARCHAR(10) NOT NULL, "spillar" VARCHAR(5) NOT NULL, "dz" DOUBLE NOT NULL)',
 'CREATE TABLE cinst ("curve" VARCHAR(10) NOT NULL, "k" INTEGER NOT NULL, "kind" VARCHAR(4) NOT NULL, "trade" INTEGER NOT NULL, "label" VARCHAR(5) NOT NULL)',
 'CREATE TABLE quotes ("sid" INTEGER NOT NULL, "qcurve" VARCHAR(10) NOT NULL, "qk" INTEGER NOT NULL, "q" DOUBLE NOT NULL)',
]
for d in ddl:
    c.execute(d)
for f in ("lr_data.sql", "curve_data.sql"):
    for line in open(data + "/" + f):
        if line.strip():
            c.execute(line.strip().rstrip(";"))
c.execute("INSERT INTO days SELECT range FROM range(0, 10000)")
c.execute("INSERT INTO curves VALUES ('EUR_D', 1, 'LINEAR_ZERO', 'FLAT_FWD'), ('EUR_3M', 2, 'LINEAR_ZERO', 'FLAT_FWD'), ('USD_D', 3, 'LINEAR_ZERO', 'FLAT_FWD')")
c.execute("CREATE TABLE quotes_base AS SELECT * FROM quotes")
c.execute("""INSERT INTO quotes SELECT CAST(g AS INT), "qcurve", "qk", "q" + CAST(((g) % 11) - 5 AS DOUBLE) * CAST(0.0001220703125 AS DOUBLE)
  + CAST(((g * 7 + "qk" * 3 + CASE WHEN "qcurve" = 'EUR_D' THEN 0 ELSE 1 END) % 13) - 6 AS DOUBLE) * CAST(0.000030517578125 AS DOUBLE)
  FROM quotes_base, range(1, {S}) gen(g)""".replace("{S}", str(S)))
sql = open(sql_file).read()
t0 = time.perf_counter(); n = len(c.execute(sql).fetchall()); t1 = time.perf_counter()
print("plain run: %d rows in %.2f s" % (n, t1 - t0))
c.execute("PRAGMA enable_profiling = 'json'")
c.execute("PRAGMA profiling_output = '/tmp/claude-0/s/192911261376/scratchpad/spikes/curve/prof/out_nojo.json'")
t0 = time.perf_counter(); c.execute(sql).fetchall(); t1 = time.perf_counter()
c.execute("PRAGMA disable_profiling")
print("profiled run: %.2f s" % (t1 - t0))
p = json.load(open("/tmp/claude-0/s/192911261376/scratchpad/spikes/curve/prof/out_nojo.json"))
by = collections.Counter(); rows = collections.Counter()
under = collections.Counter()
def walk(node, rec):
    t = node.get("operator_type") or node.get("name") or "?"
    tm = node.get("operator_timing", 0.0) or 0.0
    by[t] += tm
    rows[t] += node.get("operator_cardinality", 0) or 0
    if rec:
        under[rec] += tm
    r = rec
    if t in ("RECURSIVE_CTE",):
        r = "rec%d" % id(node)
    for ch in node.get("children", []):
        walk(ch, r)
for ch in p.get("children", []):
    walk(ch, None)
tot = sum(by.values())
print("operator time %.2f s (summed over threads), latency %s" % (tot, p.get("latency")))
for t, v in by.most_common(14):
    print("  %-28s %7.2f s  %5.1f%%  rows %d" % (t, v, 100 * v / tot, rows[t]))
for r, v in under.items():
    print("  under a recursive CTE: %.2f s" % v)
