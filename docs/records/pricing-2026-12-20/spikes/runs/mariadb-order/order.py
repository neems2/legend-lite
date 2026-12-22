import pymysql, sys
sock = sys.argv[1]; which = sys.argv[2]
c = pymysql.connect(unix_socket=sock, user='root', autocommit=True); k = c.cursor()
mode = "SET SESSION sql_mode = 'ANSI_QUOTES,PIPES_AS_CONCAT,NO_BACKSLASH_ESCAPES,STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'"
for s in [mode, 'CREATE DATABASE IF NOT EXISTS pct', 'USE pct', 'DROP TABLE IF EXISTS T', 'CREATE TABLE T ("ID" INT, dept VARCHAR(10), age INT)', "INSERT INTO T VALUES (1,'eng',4),(2,'ops',3),(9,'ops',NULL),(10,NULL,5)"]: k.execute(s)
RAISE = "CAST((SELECT 1 FROM JSON_TABLE(JSON_ARRAY(@legend_raise := 'boom', 0), '$[*]' COLUMNS (\"x\" LONGTEXT PATH '$')) AS __r) AS DOUBLE)"
G = f"CASE WHEN coalesce(age, 0) = 0 THEN {RAISE} ELSE 5 / age END > 0"
def go(name, q):
    try: k.execute(q); print(f'{which:8} {name:62} {len(k.fetchall())} rows')
    except Exception as x: print(f'{which:8} {name:62} RAISES {str(x.args[1])[:50]}')
go('one WHERE: age is not null AND the guard', f'SELECT "ID" FROM T WHERE age IS NOT NULL AND {G}')
go('one WHERE: the guard AND age is not null', f'SELECT "ID" FROM T WHERE {G} AND age IS NOT NULL')
go('filter in a level below', f'SELECT "ID" FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS a WHERE {G}')
go('filter two levels below', f'SELECT "ID" FROM (SELECT "ID", age FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS b) AS a WHERE {G}')
go('guard in the columns, filter in the same select', f'SELECT "ID", {G} FROM T WHERE age IS NOT NULL')
go('guard in the columns, filter in a level below', f'SELECT "ID", {G} FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS a')
go('guard in the columns below, filter above on a plain column', f'SELECT "ID", g FROM (SELECT "ID", age, {G} AS g FROM T) AS a WHERE age IS NOT NULL')
go('filter below, repeated first above', f'SELECT "ID" FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS a WHERE age IS NOT NULL AND {G}')
go('filter below, ORDER BY above', f'SELECT "ID" FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS a WHERE {G} ORDER BY "ID"')
go('filter below a join', f'SELECT a."ID" FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS a JOIN T AS b ON a."ID" = b."ID" WHERE {G.replace("age", "a.age")}')
go('filter in a CTE', f'WITH a AS (SELECT "ID", age FROM T WHERE age IS NOT NULL) SELECT "ID" FROM a WHERE {G}')
k.execute('EXPLAIN FORMAT=JSON ' + f'SELECT "ID" FROM (SELECT "ID", age FROM T WHERE age IS NOT NULL) AS a WHERE {G}'); 
import re
print('   condition:', re.findall(r'"attached_condition": "(.*)"', k.fetchone()[0])[:2])
