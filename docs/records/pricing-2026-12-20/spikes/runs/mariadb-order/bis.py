exec(open('real.py').read().split("go('off'")[0])
import sqlglot
from sqlglot import exp
def say():
    k.execute('SELECT @legend_raise'); v = k.fetchone()[0]; k.execute('SET @legend_raise := NULL'); return v
go('on', on); print('  raise said', repr(say()))
frm = on[on.index('FROM (\n'):on.rindex('\nWHERE CASE')]
where = on[on.rindex('\nWHERE CASE')+7:on.rindex('\nORDER BY')]
# which rows raise
k.execute('SELECT "ID" ' + frm); ids = sorted(x[0] for x in k.fetchall())
bad = []
for i in ids:
    try: k.execute(f'SELECT "t7"."ID" {frm} WHERE ({where}) AND "t7"."ID" = {i}'); k.fetchall()
    except Exception as x: bad.append((i, repr(say())))
print('rows that raise, one at a time:', bad)
try: k.execute(f'SELECT "t7"."ID", {where} AS w {frm}'); print('as a column:', len(k.fetchall()))
except Exception as x: print('as a column RAISES', say())
# the levels stored first, then the filter
k.execute('DROP TABLE IF EXISTS lv'); k.execute(f'CREATE TABLE lv AS SELECT * {frm}')
k.execute('SELECT * FROM lv ORDER BY "ID" LIMIT 3'); print([d[0] for d in k.description]); print(k.fetchall()[0])
try: k.execute(f'SELECT "t7"."ID" FROM lv AS "t7" WHERE {where}'); print('levels stored, then filtered:', len(k.fetchall()))
except Exception as x: print('levels stored, then filtered RAISES', say())
