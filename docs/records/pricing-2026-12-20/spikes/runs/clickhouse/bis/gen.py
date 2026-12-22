import subprocess, sys
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
SETUP="""CREATE TABLE cals (cal String, ci Int64) ENGINE = Memory; INSERT INTO cals VALUES ('TARGET', 1);
CREATE TABLE holiday (hcal String, hd Date32) ENGINE = Memory; INSERT INTO holiday VALUES ('TARGET', '2026-12-25');
"""
RAISE="""CAST(toInt64(concat(char(31), replaceAll(toString('LG#1'), '\\'', char(29)), char(31), substring(toString(rand(2)), 1, 0))) AS Nullable(DateTime64(6, 'UTC')))"""
COND="""(toInt128(toUnixTimestamp64Micro(toDateTime64(toDate32('2026-12-01'), 6, 'UTC'))) + toInt128("t11"."k") * 86400000000) NOT BETWEEN -2208988800000000 AND 10413791999999999"""
AJ="""ARRAY JOIN arrayMap("__g" -> toInt64("__g"), range(toInt64(0), toInt64(N))) AS "t11.k\""""
def D(cast=True):
    e=f"""CASE WHEN {COND} THEN {RAISE} ELSE addDays(toDate32('2026-12-01'), "t11"."k") END"""
    return f"CAST({e} AS Nullable(Date32))" if cast else e
def run(name, q, n=9000):
    q=q.replace("toInt64(N)", f"toInt64({n})")
    r=subprocess.run([CH,"local","--multiquery"],input=SETUP+q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:150] if out else ''}")
cases = {
 "inner only": f"""SELECT count() FROM (SELECT "t9"."ci" AS ci, "t11"."k" AS k, {D()} AS d FROM cals AS t9 {AJ})""",
 "inner, no cast": f"""SELECT count() FROM (SELECT "t11"."k" AS k, {D(False)} AS d FROM cals AS t9 {AJ})""",
 "inner + left join": f"""SELECT count() FROM (SELECT "t9"."cal" AS cal, "t11"."k" AS k, {D()} AS d FROM cals AS t9 {AJ}) AS t12 LEFT OUTER JOIN holiday AS t13 ON t12.cal = t13.hcal AND t12.d = t13.hd""",
 "inner + left join + jun": f"""SELECT count() FROM (SELECT "t9"."cal" AS cal, "t11"."k" AS k, {D()} AS d FROM cals AS t9 {AJ}) AS t12 LEFT OUTER JOIN holiday AS t13 ON t12.cal = t13.hcal AND t12.d = t13.hd SETTINGS join_use_nulls = 1""",
 "join select d": f"""SELECT sum(toYear(t12.d)) FROM (SELECT "t9"."cal" AS cal, "t11"."k" AS k, {D()} AS d FROM cals AS t9 {AJ}) AS t12 LEFT OUTER JOIN holiday AS t13 ON t12.cal = t13.hcal AND t12.d = t13.hd""",
}
sel = sys.argv[1:] or cases.keys()
for k in sel: run(k, cases[k])
