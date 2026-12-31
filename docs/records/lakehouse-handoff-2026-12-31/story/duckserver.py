"""The rights between teams on lite's own DuckDB server (//warehouse), over the file that the story deployed and loaded: duckserver.sh starts both.
The server knows an owner, who may do anything, and readers, who read what they are given. Neither Python nor lite's server can open it yet (a page can), so
lite's SQL for each question is sent to it here as the person who asks."""
import os; os.environ['ON'] = 'duckdb'
import urllib.request, urllib.error
from s9 import *
BASE = 'http://127.0.0.1:' + os.environ.get('WAREHOUSE_PORT', '18765'); TOKENS = {}
def http(path, body, who=None):
    r = urllib.request.Request(BASE + path, json.dumps(body).encode(), {'Content-Type': 'application/json', **({'Authorization': 'Bearer ' + TOKENS[who]} if who else {})})
    try: return json.loads(urllib.request.build_opener(urllib.request.ProxyHandler({})).open(r, timeout=30).read())
    except urllib.error.HTTPError as e: raise RuntimeError(f'{e.code} ' + e.read().decode()[:300]) from None
for u, pw in (('platform', 'p1'), ('risk_bob', 'p2'), ('fin_cat', 'p3'), ('risk_load', 'p4')): TOKENS[u] = http('/sql/v1/login', {'user': u, 'password': pw})['token']
def told(who, text, params=()):
    r = http('/sql/v1/statements', {'sql': text, 'catalog': 'lake', 'parameters': list(params), 'waitMs': 20000, 'resultFormat': 'json'}, who)
    if r.get('state') != 'succeeded': raise RuntimeError(json.dumps(r.get('error') or r)[:300])
    return [tuple(x) for x in (r.get('firstChunk') or {}).get('rows', [])]
def ask(who, model, query, at): return told(who, ll.plan(model, ll.parse(query), at).sql)
def text(rs): return sorted(tuple(str(D(str(v)).normalize()) if re.fullmatch(r'-?\d+(\.\d+)?', str(v)) else str(v) for v in r) for r in rs)
tr = '[ID, DAY, REGION, SYMBOL, QTY, PX, VENUE]'; desk = private(True) + book(HELD + '->extend(~USD: x|$x.VALUE)', trades=tr) + public('USD')
handed = book(HELD + '->extend(~USD: x|$x.VALUE)', trades=tr) + public('USD')
right = text(told('platform', 'SELECT region, symbol, qty, close, value FROM desk__book.positions')); print('the desk\'s positions, as the platform reads them:', len(right), 'rows')
S('9.16', 'rights', '-', "before anybody is given anything, RISK's person reads nothing", lambda: told('risk_bob', 'SELECT * FROM desk__book.positions'), refused='FORBIDDEN')
told('platform', 'GRANT SELECT ON SCHEMA desk__book TO risk_bob'); told('platform', 'GRANT SELECT ON SCHEMA risk TO risk_bob'); told('platform', 'GRANT SELECT ON SCHEMA risk__watch TO fin_cat')
q = ALLP = mine("|desk::Position.all()->project(~[REGION: q|$q.region, SYMBOL: q|$q.symbol, QTY: q|$q.qty, CLOSE: q|$q.close, VALUE: q|$q.value])->withMapping(desk::PositionMap)")
S('9.14', 'query', '-', "given the desk's product, RISK's person asks the desk's class, by lite's own SQL", lambda: text(ask('risk_bob', desk, q, DESK)), right)
lone = risk(False)
S('9.19', 'query', '-', "... and its own limits joined to it", lambda: len(ask('risk_bob', lone + desk, '|' + mine(OVER), RISK)), lambda n: n > 0, show=60)
S('9.16', 'rights', '-', "RISK cannot read the desk's own tables, by SQL", lambda: told('risk_bob', 'SELECT count(*) FROM desk.trade'), refused='FORBIDDEN')
S('9.17', 'rights', '-', '... or by lite', lambda: ask('risk_bob', desk, '|#I{desk::Trades.TRADE}#->latest()', DESK), refused='FORBIDDEN')
S('9.23', 'products', '-', "a third person asks RISK's product", lambda: told('fin_cat', 'SELECT * FROM risk__watch.breaches'), lambda r: len(r) > 0)
S('9.26', 'rights', '-', "the third person cannot read the desk's product, which nobody gave them", lambda: told('fin_cat', 'SELECT count(*) FROM desk__book.positions'), refused='FORBIDDEN')
told('platform', 'GRANT SELECT ON SCHEMA risk TO risk_load')
S('9.3', 'rights', '-', "RISK's loading account can write its own table (it cannot: only an owner writes)", lambda: told('risk_load', 'INSERT INTO risk."limit" SELECT * FROM risk."limit" LIMIT 0'))
who = ll.plan(desk, ll.parse('|#I{desk::Trades.TRADE}#->latest()->filter(t|$t.SYMBOL == currentUserId())->select(~[ID])'), DESK).sql; print('lite writes who is asking as:', re.findall(r'(?i)[a-z_.]*user[a-z_.()]*', who))
told('platform', "CREATE TABLE desk.held_by (trader VARCHAR, n INT)"); told('platform', "INSERT INTO desk.held_by VALUES ('risk_bob', 1), ('fin_cat', 2), ('risk_bob', 3)")
told('platform', 'CREATE VIEW desk__book.mine AS SELECT n FROM desk.held_by WHERE trader = current_user'); told('platform', 'GRANT SELECT ON VIEW desk__book.mine TO fin_cat')
S('rows', 'rights', '-', "a view that asks who reads it, as lite writes one: RISK's person gets their own rows", lambda: sorted(told('risk_bob', 'SELECT * FROM desk__book.mine')), lambda r: [int(x[0]) for x in r] == [1, 3])
S('rows', 'rights', '-', '... and the third person theirs', lambda: told('fin_cat', 'SELECT * FROM desk__book.mine'), lambda r: [int(x[0]) for x in r] == [2])
print('whom that view sees:', told('fin_cat', 'SELECT current_user')); told('platform', 'DROP VIEW desk__book.mine'); told('platform', 'DROP TABLE desk.held_by')
