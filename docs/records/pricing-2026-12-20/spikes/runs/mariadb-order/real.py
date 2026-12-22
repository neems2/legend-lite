import pymysql, re, sys, time
c = pymysql.connect(unix_socket='/tmp/claude-0/s/192911261376/scratchpad/probe/maria/s.sock', user='root', autocommit=True, max_allowed_packet=16777216)
k = c.cursor()
k.execute('SET GLOBAL max_allowed_packet=16777216'); c.close()
c = pymysql.connect(unix_socket='/tmp/claude-0/s/192911261376/scratchpad/probe/maria/s.sock', user='root', autocommit=True, max_allowed_packet=16777216); k = c.cursor()
for s in ["SET SESSION optimizer_switch = 'condition_pushdown_for_derived=off'", "SET SESSION sql_mode = 'ANSI_QUOTES,PIPES_AS_CONCAT,NO_BACKSLASH_ESCAPES,STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'", "SET SESSION time_zone = '+00:00'", 'SET NAMES utf8mb4 COLLATE utf8mb4_bin', 'SET SESSION group_concat_max_len = 1073741824', 'SET SESSION max_recursive_iterations = 100000000', 'SET SESSION div_precision_increment = 30', 'CREATE DATABASE IF NOT EXISTS pct', 'USE pct']: k.execute(s)
t = open('../rows906.txt').read()
k.execute('DROP TABLE IF EXISTS "EMP"')
k.execute(re.search(r'^TABLE (.*)$', t, re.M).group(1).rstrip('; '))
k.execute('INSERT INTO "EMP" VALUES ' + re.search(r'^ROWS (.*)$', t, re.M).group(1))
off, on = open('../maria116_off.sql').read(), open('../maria116_on.sql').read()
def go(name, q, show=0):
    t0 = time.time()
    try:
        k.execute(q); r = k.fetchall(); print(f'{name:60} {len(r)} rows {r[:show] if show else ""} {time.time()-t0:.2f} s', flush=True); return r
    except Exception as x: print(f'{name:60} RAISES {str(x.args)[:100]} {time.time()-t0:.2f} s', flush=True)
go('off', off, 3); go('on', on, 3)
# the rows whose v2 is 0 where v0 > 0 and b0 is false: Pure divides by zero there
inner = on[on.index('FROM (\n')+5:on.rindex('\nWHERE CASE')]
r = go('the levels alone', 'SELECT "ID", "age", "__v0"' .replace('"age", ', '') + ', "__v1", "__v2", "__v10", "__v13", "__v12", "__v9", "__v7" FROM ' + inner + ' ORDER BY "ID"', 0)
if r:
    for x in r:
        if x[2] is not None and x[3] == 0: print('   v2 = 0:', x)
