"""Run N shards of the 100,000 quote sets side by side, each its own DuckDB process with T threads, started together.
usage: run_shards.py <sql> <data> <total> <N> <T> [staged]"""
import sys, os, subprocess, time, glob, tempfile
sql, data, total, N, T = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4]), int(sys.argv[5])
staged = sys.argv[6:7]
py = "/tmp/claude-0/s/192911261376/scratchpad/venv2/bin/python"
d = tempfile.mkdtemp(dir=os.path.dirname(os.path.abspath(__file__)))
go = os.path.join(d, "go")
bounds = [total * i // N for i in range(N + 1)]
procs = [subprocess.Popen([py, "-I", os.path.join(os.path.dirname(os.path.abspath(__file__)), "shard.py"), sql, data,
                           str(bounds[i]), str(bounds[i + 1]), str(T)] + staged,
                          env=dict(os.environ, SHARD_GO=go), stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
         for i in range(N)]
while len(glob.glob(go + ".ready.*")) < N:
    if any(p.poll() is not None for p in procs):
        break
    time.sleep(0.05)
t0 = time.perf_counter()
open(go, "w").close()
outs = [p.communicate()[0] for p in procs]
wall = time.perf_counter() - t0
for o in outs:
    print("   ", o.strip().splitlines()[-1] if o.strip() else "(no output)")
print("%d shards x %d threads%s: %.2f s from the go to the last shard's end" % (N, T, " staged" if staged else "", wall))
