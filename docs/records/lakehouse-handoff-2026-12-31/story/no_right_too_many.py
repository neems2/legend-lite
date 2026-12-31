"""Is any right that lite prints for a loading account on Snowflake more than it needs? Each is taken away in turn, and an evening's work is tried: a load of
prices, a load of trades, and the refresh that follows. Something must be refused every time. About seven minutes, in schemas and roles of its own, dropped after:
   STORY_WORK=<play.sh's folder> PACKAGE=<a folder that holds legend_lite> LEGENDLITE_PCT_CLOUD_PROPERTIES=<the key's file> $STORY_WORK/venv/bin/python no_right_too_many.py"""
import os; os.environ['ON'] = 'snowflake'
import lakes
lakes.Snowflake.p, lakes.Snowflake.PEOPLE = 'lite_lines_', ('desk_deploy', 'desk_load', 'desk_ann')
from s9 import *
n = [0]
def evening():
    """A new business day, every price and quantity another, so that rows are added, changed and closed."""
    n[0] += 1; day = date(2026, 1, 1) + dt.timedelta(days=n[0]); at = dict(opens=L.opens('desk_load'))
    ll.load(whole, DESK, p + 'desk::Prices', {'PRICE': pricesfile(f'lines-p{n[0]}', [(day, 'AAA', D(10 + n[0])), (day, 'BBB', D(20 + n[0]))])}, request=f'p{n[0]}', attributes={'businessDate': day.isoformat(), 'last': True}, **at)
    ll.load(whole, DESK, p + 'desk::Trades', {'TRADE': tradesfile(f'lines-t{n[0]}', [(1, day, 'EMEA', 'AAA', n[0], D(10)), (n[0] + 1, day, 'AMER', 'BBB', 5, D(20))])}, request=f't{n[0]}', attributes={'businessDate': day.isoformat(), 'last': True}, **at)
    got = L.sql('desk_ann', f'SELECT day FROM {p}desk__book.day'); return got == [(day,)] or got
whole = private() + book() + public()
try:
    L.fresh(); L.deploys('desk_deploy', whole, DESK); L.loads(p + 'desk', 'desk_load'); L.reads(p + 'desk__book', 'desk_ann')
    print('with all that is printed:', evening(), evening(), flush=True)
    rights = {}
    for a in L.lists[whole, DESK]:
        if a['account'].startswith(('loads ', 'refreshes ')):
            for r in a['rights']:
                m = re.fullmatch(r'GRANT (.+) ON (SCHEMA|TABLE) (.+) TO ROLE <.+>', r['statement'])
                if m: rights.setdefault((m[2], m[3]), set()).update(m[1].split(', '))
    each = [(r, *of) for of, rs in rights.items() for r in sorted(rs)]; print(len(each), 'rights', flush=True); spare = []
    for r, kind, name in each:
        L.give(f'REVOKE {r} ON {kind} {name} FROM {L.its("desk_load")}'); t = time.time()
        try: got = evening(); said = f'NOT REFUSED: {got}'; spare.append((r, name))
        except Exception as e: said = 'refused: ' + words(e)[:150]
        L.give(f'GRANT {r} ON {kind} {name} TO {L.its("desk_load")}'); print(f'{time.time() - t:5.1f}s without {r} on {name.split(".")[-1]}: {said}', flush=True)
    print('with all of it again:', evening(), '| more than is needed:', spare or 'none', flush=True)
finally: L.drop(); [f.unlink() for f in FILES.glob('snowflake-lines*')]; print('left over:', L.sql('admin', f"SELECT count(*) FROM information_schema.schemata WHERE startswith(schema_name, 'LITE_LINES_')"))
