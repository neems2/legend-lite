import pymysql
c = pymysql.connect(unix_socket='/tmp/claude-0/s/192911261376/scratchpad/probe/maria/s.sock', user='root', autocommit=True)
k = c.cursor()
for s in ["SET SESSION optimizer_switch = 'condition_pushdown_for_derived=off'", "SET SESSION sql_mode = 'ANSI_QUOTES,PIPES_AS_CONCAT,NO_BACKSLASH_ESCAPES,STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'", 'CREATE DATABASE IF NOT EXISTS pct', 'USE pct', 'DROP TABLE IF EXISTS T', 'CREATE TABLE T ("ID" INT, dept VARCHAR(10), age INT)', "INSERT INTO T VALUES (1,'eng',0),(2,'ops',3),(9,'ops',0),(10,NULL,5)"]:
    k.execute(s)
RAISE = "CAST((SELECT 1 FROM JSON_TABLE(JSON_ARRAY(@legend_raise := 'boom', 0), '$[*]' COLUMNS (\"x\" LONGTEXT PATH '$')) AS __r) AS DOUBLE)"
D = "CASE WHEN dept IS NULL THEN 'none' ELSE dept END"
def go(name, q):
    try:
        k.execute(q); print(f'{name:58} {k.fetchall()}')
    except Exception as x: print(f'{name:58} RAISES {x.args[1][:60]}')
first = f"(CASE WHEN age = 0 THEN {RAISE} ELSE 5 / age END > 2.0)"
go('raise AND a plain false column', f'SELECT "ID", CASE WHEN {first} AND "ID" > 100 THEN 1 ELSE 2 END FROM T')
go('raise AND a constant false', f'SELECT "ID", CASE WHEN {first} AND FALSE THEN 1 ELSE 2 END FROM T')
go('raise AND NOT (x <=> x), written out', f'SELECT "ID", CASE WHEN {first} AND (NOT ({D} <=> {D})) THEN 1 ELSE 2 END FROM T')
go('raise AND NOT (d <=> d), a derived column', f'SELECT "ID", CASE WHEN {first} AND (NOT (d <=> d)) THEN 1 ELSE 2 END FROM (SELECT "ID", age, {D} AS d FROM T) AS a')
go('raise AND b, b = NOT (x <=> x) a derived column', f'SELECT "ID", CASE WHEN {first} AND b THEN 1 ELSE 2 END FROM (SELECT "ID", age, (NOT ({D} <=> {D})) AS b FROM T) AS a')
go('NOT (x <=> x) first, then the raise', f'SELECT "ID", CASE WHEN (NOT ({D} <=> {D})) AND {first} THEN 1 ELSE 2 END FROM T')
go('the same as a filter', f'SELECT "ID" FROM T WHERE CASE WHEN {first} AND (NOT ({D} <=> {D})) THEN 1 ELSE 2 END > 1')
go('a filter, b a derived column', f'SELECT "ID" FROM (SELECT "ID", age, (NOT ({D} <=> {D})) AS b FROM T) AS a WHERE CASE WHEN {first} AND b THEN 1 ELSE 2 END > 1')
go('a filter, a plain false column', f'SELECT "ID" FROM T WHERE CASE WHEN {first} AND "ID" > 100 THEN 1 ELSE 2 END > 1')
