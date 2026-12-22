import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:100] if out else ''}")
R="toInt64(concat('x', substring(toString(rand(2)), 1, 0)))"
base=f"SELECT sum(CASE WHEN kk > 100000 THEN {R} ELSE toInt64(kk) END) FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk"
run("base", base)
for s in ["enable_lazy_columns_replication = 0", "query_plan_merge_expressions = 0", "short_circuit_function_evaluation = 'force_enable'", "optimize_trivial_count_query=0"]:
    run(s, base + " SETTINGS " + s)
run("list settings with 'lazy' or 'replicat'", "SELECT name, value FROM system.settings WHERE name ILIKE '%replicat%' AND name ILIKE '%lazy%' OR name ILIKE '%short_circuit%'")
run("below the array join", f"SELECT sum(v) FROM (SELECT CASE WHEN a > 100000 THEN {R} ELSE toInt64(a) END AS v, a FROM (SELECT 1 AS a)) ARRAY JOIN range(10) AS kk")
