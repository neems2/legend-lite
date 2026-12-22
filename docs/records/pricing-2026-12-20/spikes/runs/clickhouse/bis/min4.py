import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
SETUP="""CREATE TABLE cals (cal String, ci Int64) ENGINE = Memory; INSERT INTO cals VALUES ('TARGET', 1);
CREATE TABLE holiday (hcal String, hd Int64) ENGINE = Memory; INSERT INTO holiday VALUES ('TARGET', 5);
"""
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=SETUP+q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:100] if out else ''}")
R="toInt64(concat('x', substring(toString(rand(2)), 1, 0)))"
def q(aj, kref, join="t12.cal = t13.hcal AND t12.d = t13.hd", n=9000):
    return (f"SELECT count() FROM (SELECT t9.cal AS cal, {kref} AS k, CASE WHEN {kref} > 100000 THEN {R} ELSE toInt64({kref}) END AS d"
            f" FROM cals AS t9 ARRAY JOIN {aj.replace('N', str(n))}) AS t12 LEFT JOIN holiday AS t13 ON {join}")
run("dotted alias", q('range(N) AS "t11.k"', '"t11"."k"'))
run("plain alias", q('range(N) AS kk', 'kk'))
run("plain alias, 10 rows", q('range(N) AS kk', 'kk', n=10))
run("plain alias, join on d only", q('range(N) AS kk', 'kk', join="t12.d = t13.hd"))
run("plain alias, join on cal only", q('range(N) AS kk', 'kk', join="t12.cal = t13.hcal"))
run("plain alias, INNER", q('range(N) AS kk', 'kk').replace("LEFT JOIN", "INNER JOIN"))
run("plain alias, short_circuit force", q('range(N) AS kk', 'kk') + " SETTINGS short_circuit_function_evaluation='force_enable'")
run("plain alias, old analyzer", q('range(N) AS kk', 'kk') + " SETTINGS allow_experimental_analyzer=0")
run("plain alias, no join (WHERE d=5)", f"SELECT count() FROM (SELECT t9.cal AS cal, kk AS k, CASE WHEN kk > 100000 THEN {R} ELSE toInt64(kk) END AS d FROM cals AS t9 ARRAY JOIN range(9000) AS kk) AS t12 WHERE t12.d = 5")
run("plain alias, select sum(d)", f"SELECT sum(d) FROM (SELECT t9.cal AS cal, kk AS k, CASE WHEN kk > 100000 THEN {R} ELSE toInt64(kk) END AS d FROM cals AS t9 ARRAY JOIN range(9000) AS kk) AS t12")
