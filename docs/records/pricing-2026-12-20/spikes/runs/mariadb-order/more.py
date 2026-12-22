import pymysql
c = pymysql.connect(unix_socket='/tmp/claude-0/s/192911261376/scratchpad/probe/maria/s.sock', user='root', autocommit=True); k = c.cursor()
for s in ["SET SESSION optimizer_switch = 'condition_pushdown_for_derived=off'", "SET SESSION sql_mode = 'ANSI_QUOTES,PIPES_AS_CONCAT,NO_BACKSLASH_ESCAPES,STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'", 'USE pct', 'DROP TABLE IF EXISTS A', 'DROP TABLE IF EXISTS B', 'CREATE TABLE A (i INT, q INT)', 'CREATE TABLE B (i INT, q INT)', 'INSERT INTO A VALUES (1,1),(2,0),(3,5)', 'INSERT INTO B VALUES (1,1),(2,0),(3,5),(5,2)']: k.execute(s)
R = "CAST((SELECT 1 FROM JSON_TABLE(JSON_ARRAY(@legend_raise := 'boom', 0), '$[*]' COLUMNS (\"x\" LONGTEXT PATH '$')) AS __r) AS DOUBLE)"
g = lambda t: f"CASE WHEN {t}.q = 0 THEN {R} ELSE 5 / {t}.q END"
FA, FB = '(SELECT i, q FROM A WHERE q <> 0)', '(SELECT i, q FROM B WHERE q <> 0)'
def go(name, q):
    try: k.execute(q); print(f'{name:72} {k.fetchall()}')
    except Exception as x: print(f'{name:72} RAISES')
go('INNER JOIN, the ON raises on the left side', f'SELECT a.i, b.i FROM {FA} a JOIN B b ON {g("a")} = b.i')
go('INNER JOIN, the ON raises on the right side', f'SELECT a.i, b.i FROM A a JOIN {FB} b ON {g("b")} = a.i')
go('LEFT JOIN, the ON raises on the left side', f'SELECT a.i, b.i FROM {FA} a LEFT JOIN B b ON {g("a")} = b.i')
go('LEFT JOIN, the ON raises on the right (padded) side', f'SELECT a.i, b.i FROM A a LEFT JOIN {FB} b ON {g("b")} = a.i')
go('LEFT JOIN, a WHERE that raises on the right (padded) side', f'SELECT a.i, b.i FROM A a LEFT JOIN {FB} b ON a.i = b.i WHERE {g("b")} > 0')
go('RIGHT JOIN, the ON raises on the left (padded) side', f'SELECT a.i, b.i FROM {FA} a RIGHT JOIN B b ON {g("a")} = b.i')
go('EXISTS over a filtered level, its condition raises', f'SELECT a.i FROM A a WHERE EXISTS (SELECT 1 FROM {FB} b WHERE b.i = a.i AND {g("b")} > 0)')
go('IN over a filtered level', f'SELECT a.i FROM A a WHERE a.i IN (SELECT b.i FROM {FB} b WHERE {g("b")} > 0)')
go('an inner join whose ON filters, a WHERE that raises', f'SELECT a.i FROM A a JOIN B b ON a.i = b.i AND a.q <> 0 WHERE {g("a")} > 0')
go('a filter below an aggregate, HAVING raises', f'SELECT a.i, SUM(a.q) q FROM {FA} a GROUP BY a.i HAVING SUM(CASE WHEN a.q = 0 THEN {R} ELSE 5 / a.q END) > 0')
go('a filter below a GROUP BY level, a WHERE above it raises', f'SELECT a.i FROM (SELECT i, MAX(q) q FROM A WHERE q <> 0 GROUP BY i) a WHERE {g("a")} > 0')
go('a filter below a DISTINCT level', f'SELECT a.i FROM (SELECT DISTINCT i, q FROM A WHERE q <> 0) a WHERE {g("a")} > 0')
go('a filter below a window level', f'SELECT a.i FROM (SELECT i, q, ROW_NUMBER() OVER (ORDER BY i) n FROM A WHERE q <> 0) a WHERE {g("a")} > 0')
go('a filter in a UNION ALL branch', f'SELECT a.i FROM (SELECT i, q FROM A WHERE q <> 0 UNION ALL SELECT i, q FROM B WHERE q <> 0) a WHERE {g("a")} > 0')
go('a filter with LIMIT', f'SELECT a.i FROM (SELECT i, q FROM A WHERE q <> 0 LIMIT 10) a WHERE {g("a")} > 0')
go('a filter with ORDER BY only', f'SELECT a.i FROM (SELECT i, q FROM A WHERE q <> 0 ORDER BY i) a WHERE {g("a")} > 0')
go('a level whose column is a subquery, filtered', f'SELECT a.i FROM (SELECT i, q, (SELECT MAX(q) FROM B) m FROM A WHERE q <> 0) a WHERE {g("a")} > 0')
go('one WHERE holding a subquery filter first', f'SELECT a.i FROM A a WHERE a.i IN (SELECT i FROM B WHERE q <> 0) AND {g("a")} > 0')
go('one WHERE holding EXISTS first', f'SELECT a.i FROM A a WHERE EXISTS (SELECT 1 FROM B b WHERE b.i = a.i AND b.q <> 0) AND {g("a")} > 0')
