exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/ifz/run.py').read().split("K={'MariaDB'")[0])
R="CAST((SELECT @legend_raise := 'boom' UNION ALL SELECT 0) AS DOUBLE)"
S="(SELECT 1 k, 10 x UNION ALL SELECT 2, 7)"
for d in ('mysqlx','maria'):
    k=conn(d)
    for n,q in {
      'HAVING over a sum': f"SELECT k, SUM(x) s FROM {S} t GROUP BY k HAVING CASE WHEN SUM(x) = 0 THEN {R} ELSE 10/SUM(x) END > 0",
      'the same as a level': f"SELECT k, s FROM (SELECT k, SUM(x) s FROM {S} t GROUP BY k) g WHERE CASE WHEN s = 0 THEN {R} ELSE 10/s END > 0",
      'a column over a sum': f"SELECT k, CASE WHEN SUM(x) = 0 THEN {R} ELSE 10/SUM(x) END v FROM {S} t GROUP BY k",
      'a column over a sum, as a level': f"SELECT k, CASE WHEN s = 0 THEN {R} ELSE 10/s END v FROM (SELECT k, SUM(x) s FROM {S} t GROUP BY k) g",
    }.items():
        try: k.execute(q); r=f'{len(k.fetchall())} rows'
        except Exception as x: r='RAISES '+str(x)[:60]
        print(f'{d:8}{n:36}{r}')
