"""The quote deltas' setup: a Snowflake setup plus the base bootstrap's own knots, as the curve spike's storeKnots does: deltas_setup.py SETUP.sql BOOT_DUCK.sql OUT.sql"""
import sys, re, duckdb
setup, boot, out = sys.argv[1:4]
text = open(setup).read(); d = duckdb.connect(); d.execute("SET disabled_optimizers = 'projection_pullup'")
def duck(s): return re.sub(r'\(SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 AS g FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)\)', r'(SELECT range AS g FROM range(\1))', s)
for s in [s.strip().rstrip(';') for s in text.split(';\n') if s.strip().rstrip(';').strip()]:
    try: d.execute(duck(s))
    except Exception as x: print('not on DuckDB:', s[:80].replace('\n', ' '))
r = d.execute(open(boot).read()); names = [c[0] for c in r.description]; rows = r.fetchall(); print(names, len(rows)); print(rows[:3])
i = {n: k for k, n in enumerate(names)}
base = [x for x in rows if x[i['sid']] == 0]
vals = ', '.join("('%s', '%s', DATE '%s', %r::DOUBLE)" % (x[i['curve']], x[i['label']], x[i['kd']], x[i['z']]) for x in base)
print(len(base), 'knots')
add = ["DELETE FROM knots WHERE \"curve\" IN ('EUR_D', 'EUR_3M')", 'INSERT INTO knots SELECT * FROM (VALUES %s)' % vals, 'DELETE FROM scen WHERE 1 = 1', 'INSERT INTO scen SELECT 0, "curve", "pillar", 0 FROM knots']
open(out, 'w').write(text.rstrip() + '\n' + ';\n'.join(add) + ';\n')
