"""Load the linear-rates spike's tables into DuckDB and run pieces of lite's SQL. usage: lrdb.py <sql file> [cte...]"""
import re, sys, time, duckdb
DDL = [
 'CREATE TABLE cals ("cal" VARCHAR(10) NOT NULL, "ci" INTEGER NOT NULL)',
 'CREATE TABLE holiday ("hcal" VARCHAR(10) NOT NULL, "hd" DATE NOT NULL)',
 'CREATE TABLE knots ("curve" VARCHAR(10) NOT NULL, "pillar" VARCHAR(5) NOT NULL, "kd" DATE NOT NULL, "z" DOUBLE NOT NULL)',
 'CREATE TABLE curves ("curve" VARCHAR(10) NOT NULL, "cid" INTEGER NOT NULL, "interp" VARCHAR(20) NOT NULL, "extrap" VARCHAR(20) NOT NULL)',
 'CREATE TABLE legs ("trade" INTEGER NOT NULL, "leg" INTEGER NOT NULL, "dir" INTEGER NOT NULL, "kind" VARCHAR(8) NOT NULL, "ccy" VARCHAR(3) NOT NULL, "notional" DOUBLE NOT NULL, "start_d" DATE NOT NULL, "end_d" DATE NOT NULL, "months" INTEGER NOT NULL, "cal" VARCHAR(10) NOT NULL, "bdc" VARCHAR(4) NOT NULL, "eom" INTEGER NOT NULL, "paycal" VARCHAR(10) NOT NULL, "paylag" INTEGER NOT NULL, "dc" VARCHAR(10) NOT NULL, "rate" DOUBLE NOT NULL, "idx" VARCHAR(10) NOT NULL, "lookback" INTEGER NOT NULL, "lockout" INTEGER NOT NULL, "shift" INTEGER NOT NULL)',
 'CREATE TABLE indices ("idx" VARCHAR(10) NOT NULL, "tenor" INTEGER NOT NULL, "fixdays" INTEGER NOT NULL, "icl" VARCHAR(10) NOT NULL, "ibdc" VARCHAR(4) NOT NULL, "ieom" INTEGER NOT NULL, "idc" VARCHAR(10) NOT NULL, "pcurve" VARCHAR(10) NOT NULL)',
 'CREATE TABLE fras ("trade" INTEGER NOT NULL, "fidx" VARCHAR(10) NOT NULL, "fv" DATE NOT NULL, "fm" DATE NOT NULL, "k" DOUBLE NOT NULL, "notional" DOUBLE NOT NULL, "dir" INTEGER NOT NULL)',
 'CREATE TABLE deposits ("trade" INTEGER NOT NULL, "ccy" VARCHAR(3) NOT NULL, "notional" DOUBLE NOT NULL, "ds" DATE NOT NULL, "de" DATE NOT NULL, "k" DOUBLE NOT NULL, "dc" VARCHAR(10) NOT NULL)',
]
def connect(data, interp="LINEAR_ZERO", extrap="FLAT_FWD"):
    c = duckdb.connect()
    c.execute("SET max_temp_directory_size = '2GB'")
    c.execute("SET memory_limit = '3GB'")
    for d in DDL:
        c.execute(d)
    for line in open(data):
        if line.strip():
            c.execute(line.strip().rstrip(";"))
    c.execute("INSERT INTO curves VALUES ('EUR_D', 1, '%s', '%s'), ('EUR_3M', 2, '%s', '%s'), ('USD_D', 3, '%s', '%s')"
              % (interp, extrap, interp, extrap, interp, extrap))
    return c

def ctes(sql):
    """Split 'WITH a AS (...), b AS (...) SELECT ...' into [(name, body)] and the final select."""
    assert sql.startswith("WITH ")
    i, out = 5, []
    while True:
        m = re.match(r"\s*(__let\d+) AS \(", sql[i:])
        if not m:
            break
        name = m.group(1)
        j = i + m.end()
        depth, k = 1, j
        while depth:
            ch = sql[k]
            if ch == "(":
                depth += 1
            elif ch == ")":
                depth -= 1
            elif ch == "'":
                k = sql.index("'", k + 1)
            k += 1
        out.append((name, sql[j:k - 1]))
        i = k
        if sql[i] == ",":
            i += 1
    return out, sql[i:].strip()

if __name__ == "__main__":
    sql = open(sys.argv[1]).read().strip()
    c = connect(sys.argv[2])
    parts, final = ctes(sql)
    print("ctes:", [p[0] for p in parts])
    for n in range(len(parts)):
        w = "WITH " + ", ".join("%s AS (%s)" % p for p in parts[:n + 1])
        t0 = time.time()
        try:
            cnt = c.execute(w + " SELECT count(*) FROM " + parts[n][0]).fetchone()[0]
            print("%s: %d rows, %.2f s" % (parts[n][0], cnt, time.time() - t0))
        except Exception as e:
            print("%s: FAILED %s" % (parts[n][0], str(e)[:300]))
            break
