import pymysql, time
c = pymysql.connect(unix_socket='/tmp/claude-0/s/192911261376/scratchpad/probe/maria/s.sock', user='root', autocommit=True); k = c.cursor()
for s in ["SET SESSION optimizer_switch = 'condition_pushdown_for_derived=off'", "SET SESSION sql_mode = 'ANSI_QUOTES,PIPES_AS_CONCAT,NO_BACKSLASH_ESCAPES,STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'", 'USE pct', 'SET SESSION max_recursive_iterations = 100000000']: k.execute(s)
k.execute("SHOW TABLES LIKE 'BIG'")
if not k.fetchone():
    k.execute('CREATE TABLE BIG ("ID" INT PRIMARY KEY, qty DOUBLE, px DOUBLE, dept VARCHAR(10), grp INT, KEY(grp))')
    k.execute("INSERT INTO BIG SELECT seq, seq % 10, seq % 97 + 0.5, CONCAT('d', seq % 50), seq % 100000 FROM seq_1_to_1000000")
    k.execute('ANALYZE TABLE BIG'); k.fetchall()
RAISE = "CAST((SELECT 1 FROM JSON_TABLE(JSON_ARRAY(@legend_raise := 'boom', 0), '$[*]' COLUMNS (\"x\" LONGTEXT PATH '$')) AS __r) AS DOUBLE)"
G = lambda a: f"CASE WHEN {a}qty = 0 THEN {RAISE} ELSE {a}px / {a}qty END > 2.0"
LIM = ' LIMIT 18446744073709551615'
def go(name, q):
    best = None
    for _ in range(3):
        t = time.time()
        try: k.execute(q); r = k.fetchall()
        except Exception as x: print(f'{name:58} RAISES'); return
        best = min(best or 9e9, time.time() - t)
    print(f'{name:58} {best:.2f} s  {r[0]}', flush=True)
IN = 'SELECT "ID", qty, px, dept, grp FROM BIG WHERE qty <> 0'
IN2 = 'SELECT "ID", qty, px, dept, grp, qty <> 0 AS "__f" FROM BIG WHERE qty <> 0'
print('one table, 900,000 rows pass the inner filter')
go('one WHERE, in order (what the fold writes)', f'SELECT COUNT(*), SUM("ID") FROM BIG WHERE qty <> 0 AND {G("")}')
go('two levels, as written today', f'SELECT COUNT(*), SUM("ID") FROM ({IN}) AS a WHERE {G("a.")}')
go('two levels, the inner with a LIMIT', f'SELECT COUNT(*), SUM("ID") FROM ({IN}{LIM}) AS a WHERE {G("a.")}')
go('two levels, the inner filter tested again first', f'SELECT COUNT(*), SUM("ID") FROM ({IN2}) AS a WHERE a."__f" AND {G("a.")}')
print('joined to itself by its key, a selective filter on the other side')
J = lambda s, f: f'SELECT COUNT(*), SUM(a."ID") FROM ({s}) AS a LEFT JOIN BIG AS b ON a."ID" = b."ID" WHERE {f}{G("a.")}'
go('today', J(IN, '')); go('LIMIT', J(IN + LIM, '')); go('tested again first', J(IN2, 'a."__f" AND '))
print('one row wanted of the filtered side, by its key')
W = lambda s, f: f'SELECT COUNT(*), SUM(a."ID") FROM ({s}) AS a WHERE {f}a."ID" = 77 AND {G("a.")}'
go('today', W(IN, '')); go('LIMIT', W(IN + LIM, '')); go('tested again first', W(IN2, 'a."__f" AND '))
