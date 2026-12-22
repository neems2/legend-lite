"""The quote deltas on DuckDB over a Snowflake setup's tables."""
import sys, re, time, duckdb
setup, sql = sys.argv[1:3]
text = open(setup).read()
d = duckdb.connect(); d.execute("SET disabled_optimizers = 'projection_pullup'")
def duck(s):
    s = re.sub(r'\(SELECT ROW_NUMBER\(\) OVER \(ORDER BY SEQ4\(\)\) - 1 AS g FROM TABLE\(GENERATOR\(ROWCOUNT => (\d+)\)\)\)', r'(SELECT range AS g FROM range(\1))', s)
    return s
for s in [s.strip().rstrip(';') for s in text.split(';\n') if s.strip().rstrip(';').strip()]:
    try: d.execute(duck(s))
    except Exception as x: print('not on DuckDB:', s[:90].replace('\n', ' '), str(x)[:100])
print(d.execute('SELECT curve, COUNT(*), MIN(kd), MAX(kd) FROM knots GROUP BY 1 ORDER BY 1').fetchall())
print(d.execute("SELECT * FROM knots WHERE curve = 'EUR_3M' ORDER BY kd LIMIT 4").fetchall())
try:
    t = time.time(); r = d.execute(open(sql).read()).fetchall(); print(len(r), 'rows in %.2f s' % (time.time() - t)); print(r[:5]); print(r[-3:])
except Exception as x: print('RAISES', str(x)[:300])
