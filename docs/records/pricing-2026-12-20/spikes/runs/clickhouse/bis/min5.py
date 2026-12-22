import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:100] if out else ''}")
R="toInt64(concat('x', substring(toString(rand(2)), 1, 0)))"
run("ARRAY JOIN clause", f"SELECT sum(CASE WHEN kk > 100000 THEN {R} ELSE toInt64(kk) END) FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk")
run("ARRAY JOIN clause, if()", f"SELECT sum(if(kk > 100000, {R}, toInt64(kk))) FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk")
run("ARRAY JOIN clause, raise is plain toInt64('x')", f"SELECT sum(if(kk > 100000, toInt64('x'), toInt64(kk))) FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk")
run("ARRAY JOIN clause, raise is throwIf", f"SELECT sum(if(kk > 100000, throwIf(kk > 100000, 'LG#1'), 0) + kk) FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk")
run("arrayJoin() fn", f"SELECT sum(CASE WHEN kk > 100000 THEN {R} ELSE toInt64(kk) END) FROM (SELECT arrayJoin(range(10)) AS kk)")
run("numbers", f"SELECT sum(CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END) FROM numbers(10)")
run("ARRAY JOIN clause, subquery then case", f"SELECT sum(CASE WHEN kk > 100000 THEN {R} ELSE toInt64(kk) END) FROM (SELECT kk FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk)")
run("version", "SELECT version()")
