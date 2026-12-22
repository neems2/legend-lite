import subprocess
CH="/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+embedded_clickhouse+embedded_clickhouse_linux_x86_64/unpacked/usr/bin/clickhouse"
def run(name, q):
    r=subprocess.run([CH,"local","--multiquery"],input=q+";\n",capture_output=True,text=True,timeout=120)
    out=(r.stdout+r.stderr).strip().splitlines()
    print(f"== {name}: {out[0][:90] if out else ''}")
AJ="FROM (SELECT 1 AS a) ARRAY JOIN range(10) AS kk"
run("throwIf(kk>=0) in untaken branch", f"SELECT sum(if(kk > 100000, throwIf(kk >= 0), 0)) {AJ}")
run("raise from kk (not rand)", f"SELECT sum(if(kk > 100000, toInt64(concat('x', toString(kk))), toInt64(kk))) {AJ}")
run("raise from rand only", f"SELECT sum(if(kk > 100000, toInt64(concat('x', substring(toString(rand(2)), 1, 0))), toInt64(kk))) {AJ}")
run("raise from rand, numbers()", f"SELECT sum(if(number > 100000, toInt64(concat('x', substring(toString(rand(2)), 1, 0))), toInt64(number))) FROM numbers(10)")
run("raise from a (table col)", f"SELECT sum(if(kk > 100000, toInt64(concat('x', toString(a))), toInt64(kk))) {AJ}")
run("raise from rand, a real table w/o array join", "CREATE TABLE t (kk UInt64) ENGINE=Memory; INSERT INTO t SELECT number FROM numbers(10); SELECT sum(if(kk > 100000, toInt64(concat('x', substring(toString(rand(2)), 1, 0))), toInt64(kk))) FROM t")
run("explain actions", f"EXPLAIN actions = 1 SELECT sum(if(kk > 100000, toInt64(concat('x', substring(toString(rand(2)), 1, 0))), toInt64(kk))) {AJ}")
