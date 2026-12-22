import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:110] if out else ''}")
R="toInt64(concat('x', substring(toString(rand(2)),1,0)))"
H="(SELECT toDate32('2026-12-25') AS hd)"
def q(case, h=H, key="t12.d = t13.hd", sel="count()", settings=""):
    return f"SELECT {sel} FROM (SELECT number AS k, {case} AS d FROM numbers(10)) t12 LEFT JOIN {h} t13 ON {key} {settings}"
run("A: Date32 ELSE, Int64 raise cast to Nullable(DateTime64), outer Nullable(Date32)",
    q(f"CAST(CASE WHEN number > 100000 THEN CAST({R} AS Nullable(DateTime64(6,'UTC'))) ELSE addDays(toDate32('2026-12-01'), number) END AS Nullable(Date32))"))
run("B: no outer cast",
    q(f"CASE WHEN number > 100000 THEN CAST({R} AS Nullable(DateTime64(6,'UTC'))) ELSE addDays(toDate32('2026-12-01'), number) END"))
run("C: raise cast to Nullable(Date32)",
    q(f"CASE WHEN number > 100000 THEN CAST({R} AS Nullable(Date32)) ELSE addDays(toDate32('2026-12-01'), number) END"))
run("D: raise not cast (Int64), else toInt64 of date",
    q(f"CASE WHEN number > 100000 THEN {R} ELSE toInt64(toDayNum(addDays(toDate32('2026-12-01'), number))) END", h="(SELECT toInt64(5) AS hd)"))
run("E: A but join on k, select d",
    q(f"CAST(CASE WHEN number > 100000 THEN CAST({R} AS Nullable(DateTime64(6,'UTC'))) ELSE addDays(toDate32('2026-12-01'), number) END AS Nullable(Date32))",
      h="(SELECT toUInt64(5) AS hk)", key="t12.k = t13.hk", sel="max(d)"))
run("F: A with WHERE d = date, no join",
    f"SELECT count() FROM (SELECT number AS k, CAST(CASE WHEN number > 100000 THEN CAST({R} AS Nullable(DateTime64(6,'UTC'))) ELSE addDays(toDate32('2026-12-01'), number) END AS Nullable(Date32)) AS d FROM numbers(10)) t12 WHERE d = toDate32('2026-12-05')")
