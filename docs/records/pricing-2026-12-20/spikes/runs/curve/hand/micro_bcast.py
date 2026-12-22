"""A 100k-row table joined to an 11-row table of 200 columns on k (every row the same k): hash join vs a cross product
and filter, which leaves the small side's columns as constants."""
import time, duckdb
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
c.execute("CREATE TABLE w AS SELECT CAST(i AS BIGINT) AS sid, 5 AS k, random() AS x FROM range(100000) t(i)")
c.execute("CREATE TABLE s AS SELECT k, " + ", ".join("random() AS c%d" % j for j in range(200)) + " FROM range(1, 12) t(k)")
use = " + ".join("s.c%d * w.x" % j for j in range(200))
for T in (1, 4):
    c.execute("SET threads = %d" % T)
    for name, join in (("hash join", "w JOIN s ON w.k = s.k"), ("cross + filter", "w JOIN s ON s.k - w.k = 0"),
                       ("cross, 1-row side", "w, (SELECT * FROM s WHERE k = 5) s")):
        sql = "SELECT sum(%s) FROM %s" % (use, join)
        best = 1e9
        for _ in range(5):
            t0 = time.perf_counter(); r = c.execute(sql).fetchone(); best = min(best, time.perf_counter() - t0)
        plan = c.execute("EXPLAIN " + sql).fetchall()[0][1]
        ops = [o for o in ("HASH_JOIN", "NESTED_LOOP_JOIN", "BLOCKWISE_NL_JOIN", "CROSS_PRODUCT", "PIECEWISE_MERGE_JOIN") if o in plan]
        print("threads %d  %-18s %.3f s  %s  %.6g" % (T, name, best, ops, r[0]))
