import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:130] if out else ''}")
R="toInt64(concat('x', substring(toString(rand(2)),1,0)))"
run("join key is the guarded CASE",
    f"SELECT count() FROM (SELECT number AS k, CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END AS d FROM numbers(10)) t12 LEFT JOIN (SELECT toInt64(5) AS hd) t13 ON t12.d = t13.hd")
run("same, INNER join",
    f"SELECT count() FROM (SELECT number AS k, CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END AS d FROM numbers(10)) t12 INNER JOIN (SELECT toInt64(5) AS hd) t13 ON t12.d = t13.hd")
run("same, if() not CASE",
    f"SELECT count() FROM (SELECT number AS k, if(number > 100000, {R}, toInt64(number)) AS d FROM numbers(10)) t12 LEFT JOIN (SELECT toInt64(5) AS hd) t13 ON t12.d = t13.hd")
run("same, force_enable short circuit",
    f"SELECT count() FROM (SELECT number AS k, CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END AS d FROM numbers(10)) t12 LEFT JOIN (SELECT toInt64(5) AS hd) t13 ON t12.d = t13.hd SETTINGS short_circuit_function_evaluation = 'force_enable'")
run("same, old analyzer",
    f"SELECT count() FROM (SELECT number AS k, CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END AS d FROM numbers(10)) t12 LEFT JOIN (SELECT toInt64(5) AS hd) t13 ON t12.d = t13.hd SETTINGS allow_experimental_analyzer = 0")
run("join key on another column; select d",
    f"SELECT sum(d) FROM (SELECT number AS k, CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END AS d FROM numbers(10)) t12 LEFT JOIN (SELECT toUInt64(5) AS hk) t13 ON t12.k = t13.hk")
run("filter on d (WHERE)",
    f"SELECT count() FROM (SELECT number AS k, CASE WHEN number > 100000 THEN {R} ELSE toInt64(number) END AS d FROM numbers(10)) t12 WHERE t12.d = 5")
