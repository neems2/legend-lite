import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
SETUP="""CREATE TABLE cals (cal String, ci Int64) ENGINE = Memory; INSERT INTO cals VALUES ('TARGET', 1);
CREATE TABLE holiday (hcal String, hd Date32) ENGINE = Memory; INSERT INTO holiday VALUES ('TARGET', '2026-12-25');
"""
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=SETUP+q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:110] if out else ''}")
RAISE="""CAST(toInt64(concat(char(31), replaceAll(toString('LG#1'), '\\'', char(29)), char(31), substring(toString(rand(2)), 1, 0))) AS Nullable(DateTime64(6, 'UTC')))"""
R2="""CAST(toInt64(concat('x', substring(toString(rand(2)), 1, 0))) AS Nullable(DateTime64(6, 'UTC')))"""
COND="""(toInt128(toUnixTimestamp64Micro(toDateTime64(toDate32('2026-12-01'), 6, 'UTC'))) + toInt128(K) * 86400000000) NOT BETWEEN -2208988800000000 AND 10413791999999999"""
C2="K > 100000"
AJ="""ARRAY JOIN arrayMap("__g" -> toInt64("__g"), range(toInt64(0), toInt64(9000))) AS "t11.k\""""
def case(cond, raise_, kref):
    return f"""CAST(CASE WHEN {cond.replace('K', kref)} THEN {raise_} ELSE addDays(toDate32('2026-12-01'), {kref}) END AS Nullable(Date32))"""
def outer(inner):
    return f"SELECT count() FROM ({inner}) AS t12 LEFT OUTER JOIN holiday AS t13 ON t12.cal = t13.hcal AND t12.d = t13.hd"
k='"t11"."k"'
run("1 failing: arrayjoin, real cond, real raise", outer(f"""SELECT "t9"."cal" AS cal, {k} AS k, {case(COND, RAISE, k)} AS d FROM cals AS t9 {AJ}"""))
run("2 simple raise", outer(f"""SELECT "t9"."cal" AS cal, {k} AS k, {case(COND, R2, k)} AS d FROM cals AS t9 {AJ}"""))
run("3 simple cond", outer(f"""SELECT "t9"."cal" AS cal, {k} AS k, {case(C2, RAISE, k)} AS d FROM cals AS t9 {AJ}"""))
run("4 simple both", outer(f"""SELECT "t9"."cal" AS cal, {k} AS k, {case(C2, R2, k)} AS d FROM cals AS t9 {AJ}"""))
run("5 numbers cross cals, real", outer(f"""SELECT "t9"."cal" AS cal, toInt64(number) AS k, {case(COND, RAISE, 'toInt64(number)')} AS d FROM cals AS t9 CROSS JOIN numbers(9000)"""))
run("6 numbers only, real", outer(f"""SELECT 'TARGET' AS cal, toInt64(number) AS k, {case(COND, RAISE, 'toInt64(number)')} AS d FROM numbers(9000)"""))
run("7 arrayJoin() in select, real", outer(f"""SELECT "t9"."cal" AS cal, arrayJoin(range(toInt64(0), toInt64(9000))) AS kk, {case(COND, RAISE, 'kk')} AS d FROM cals AS t9"""))
