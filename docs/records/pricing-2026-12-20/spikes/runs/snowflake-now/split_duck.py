import sys, json, time
sys.path.insert(0, '/tmp/claude-0/s/192911261376/scratchpad/pr404-wt/docs/records/pricing-2026-12-20/spikes/scripts/duckdb_speed')
import types; m = types.ModuleType('bench'); m.diff = None; sys.modules['bench'] = m
from common import session, swaps
from swaps import npv
from stored import split, discounted_last, MARKET
made, again = split(discounted_last(), lambda n: n not in MARKET)
c = session(4); swaps(c)
for q in made: c.execute(q)
import re
used = [q.split()[2] for q in made if re.search(r'\b%s\b' % q.split()[2], again)]
print('stored and read again:', {t: c.execute('SELECT COUNT(*) FROM ' + t).fetchone()[0] for t in used})
c.execute("UPDATE knots SET z = z + 0.0001 * (1 + (epoch(kd) // 86400) % 3)")
t0 = time.perf_counter(); a = c.execute(again).fetchall(); print('DuckDB again %.2f s, %d rows, sum %.6f' % (time.perf_counter() - t0, len(a), sum(r[1] for r in a)))
print(len(again), again[:1200])

import os
out = '/tmp/claude-0/s/192911261376/scratchpad/better/split'; os.makedirs(out, exist_ok=True)
for t in used + ['curves', 'knots', 'fras', 'deposits']:
    c.execute("COPY %s TO '%s/%s.parquet' (FORMAT parquet, COMPRESSION zstd)" % (t, out, t))
json.dump({t: [(r[0], r[1]) for r in c.execute('DESCRIBE ' + t).fetchall()] for t in used + ['curves', 'knots', 'fras', 'deposits']}, open(out + '/types.json', 'w'))
open(out + '/again.sql', 'w').write(again); json.dump(a, open(out + '/answer.json', 'w'))
import subprocess; print(subprocess.run(['du', '-ah', out], capture_output=True, text=True).stdout)
print(json.load(open(out + '/types.json')))
