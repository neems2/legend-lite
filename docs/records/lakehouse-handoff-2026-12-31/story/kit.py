"""What the story uses: the package under trial, the accounts, the administrator, and a line for each step a person takes."""
import datetime as dt, decimal, json, os, pathlib, re, sys, time, traceback
D, date = decimal.Decimal, dt.date
HERE = pathlib.Path(__file__).resolve().parent; WORK = pathlib.Path(os.environ.get('STORY_WORK', '/tmp/legend-lite-story')); PORT = int(os.environ.get('STORY_PG_PORT', '15499'))
PACKAGE = os.environ['PACKAGE']; sys.path.insert(0, PACKAGE)
import legend_lite as ll, psycopg
assert ll.__file__.startswith(str(pathlib.Path(PACKAGE).resolve())), ll.__file__
DB = os.environ.get('PEOPLE_DB', 'lake_people'); FILES = WORK / 'files'; FILES.mkdir(parents=True, exist_ok=True); STEPS = []; HIDE = []  # texts that no line and no file of this story's may show: an account's, a login's, a database's name
ACCOUNTS = ['security', 'desk_deploy', 'desk_load', 'desk_ann', 'risk_deploy', 'risk_load', 'risk_bob', 'fin_deploy', 'fin_load', 'fin_cat', 'dan', 'emea_eva', 'amer_al']
def on(who, db=None):
    """What hands lite a session as `who`: psycopg, as the README says."""
    return lambda: psycopg.connect(host='127.0.0.1', port=PORT, dbname=db or DB, user=who, password='x')
def sql(who, text, *args, db=None):
    with psycopg.connect(host='127.0.0.1', port=PORT, dbname=db or DB, user=who, password='x', autocommit=True) as c:
        got = c.execute(text, args or None); return [tuple(r) for r in got.fetchall()] if got.description else []
def admin(text, db=None): return sql('postgres', text, db=db)
def rows(r): return [tuple(x.values()) if isinstance(x, dict) else tuple(x) if isinstance(x, (list, tuple)) else (x,) for x in r]
def ask(who, model, query, at, params=None, **k): return rows(ll.run_query(model, query, at, params, opens=on(who), **k))
def csv(name, columns, lines):
    f = FILES / name; f.write_text(','.join(columns) + '\n' + ''.join(','.join('' if c is None else str(c) for c in l) + '\n' for l in lines)); return str(f)
def shown(text):
    for h in HIDE: text = re.sub(re.escape(h), '<...>', text, flags=re.I)
    return text
class Hiding:
    def __init__(self, to): self.to = to
    def write(self, text): return self.to.write(shown(text))
    def __getattr__(self, name): return getattr(self.to, name)
sys.stdout, sys.stderr = Hiding(sys.stdout), Hiding(sys.stderr)
def words(e): return f'{type(e).__name__}: {e}'.replace('\n', ' ')
def step(n, what, do, want=None, ordered=False, refused=False, show=0, way=False, wish=False, copy=False):
    """One thing a person does: `want`, the right answer worked out apart from lite; `refused`, where being told no is right: a word that the refusal says.
    PASS or FAIL is counted. A way round (`way`) is tried because the obvious way may fail, and a `wish` is what a person would like and lite never said it does: neither is counted.
    `copy`: what the step shows stands on a copy made by hand. It is played, and it counts as not passed."""
    t = time.time(); got = None; said = ''
    try:
        got = do(); its = [tuple(r) for r in got] if isinstance(got, list) and got and isinstance(got[0], (tuple, list)) else got
        if refused: ok, said = False, 'not refused: ' + repr(got)[:200]
        elif want is None: ok, said = True, repr(got)[:show] if show else ''
        elif callable(want): ok = bool(want(got)); said = '' if ok else 'the answer: ' + repr(got)[:400]
        else: ok = alike(its, want, ordered) if isinstance(want, list) and isinstance(its, list) else its == want; said = '' if ok else f'the answer: {str(its)[:350]}, not {str(want)[:350]}'
    except Exception as e:
        said, got = words(e), e; ok = bool(refused) and (refused is True or refused.lower() in said.lower())
        if refused and not ok: said = f'refused, and not for {refused!r}: ' + said
        if os.environ.get('TRACE'): traceback.print_exc()
    kind = 'way round, ' + ('works' if ok else 'no') if way else 'wish, ' + ('there' if ok else 'not there') if wish else 'FAIL' if not ok else 'BY A COPY' if copy else 'PASS'
    STEPS.append([n, what, kind, said, round(time.time() - t, 1)])
    print(f'{kind:17} {n:6} {time.time() - t:5.1f}s  {what}' + (f'\n{"":31}{said[:900]}' if said else ''), flush=True)
    return got
def cell(a, b): return a == b or a is not None and b is not None and isinstance(a, (float, int, D)) and isinstance(b, (float, int, D)) and (isinstance(a, float) or isinstance(b, float)) and abs(float(a) - float(b)) <= 1e-9 * max(1, abs(float(b)))
def alike(got, want, ordered):
    one = lambda g, w: len(g) == len(w) and all(cell(x, y) for x, y in zip(g, w))
    if len(got) != len(want): return False
    if ordered: return all(one(g, w) for g, w in zip(got, want))
    left = list(got)
    for w in want:
        i = next((i for i, g in enumerate(left) if one(g, w)), None)
        if i is None: return False
        left.pop(i)
    return True
def note(text): print(f'{"":25}-- {text}', flush=True); STEPS.append(['', text, 'note', '', 0])
def fresh(db=None):
    """An empty database, and the accounts with what an administrator gives before anything is made."""
    db = db or DB
    for a in ACCOUNTS: admin(f"DO $$ BEGIN CREATE ROLE {a} LOGIN PASSWORD 'x'; EXCEPTION WHEN duplicate_object THEN NULL; END $$", 'postgres')
    admin(f'DROP DATABASE IF EXISTS {db} WITH (FORCE)', 'postgres'); admin(f'CREATE DATABASE {db}', 'postgres')
def recorded(at, db=None):
    """The trial's own clock: what has landed since the last call was recorded at `at` (a day, 18:00 UTC)."""
    for (s,) in sql('postgres', "SELECT table_schema FROM information_schema.tables WHERE table_name = 'batch_metadata'", db=db):
        admin(f"UPDATE {s}.batch_metadata SET batch_start_ts_utc = TIMESTAMP '{at} 17:59:00', batch_end_ts_utc = TIMESTAMP '{at} 18:00:00' WHERE batch_end_ts_utc > TIMESTAMP '2026-12-20'", db)
def ok(): return STEPS[-1][2] in ('PASS', 'BY A COPY', 'way round, works', 'wish, there')
def played(name, main):
    """The story, to its end or to where it stopped, its count, and an exit code: 0 where every counted step passed."""
    try: main()
    except Exception as e: STEPS.append(['stop', 'the story could not go on', 'FAIL', words(e), 0]); print(f'FAIL              the story could not go on: {words(e)[:900]}'); traceback.print_exc()
    of = lambda k: [s[0] for s in STEPS if s[2] == k]; every = sum(len(of(k)) for k in ('PASS', 'FAIL', 'BY A COPY', 'NOT HERE')); (WORK / f'{name}.steps.json').write_text(shown(json.dumps(STEPS, indent=0)))
    print(f"\n{name}: {len(of('PASS'))} of {every} passed" + ''.join(f'; {said}: ' + ' '.join(of(k)) for k, said in (('FAIL', 'failed'), ('BY A COPY', 'only by a copy made by hand'), ('NOT HERE', 'cannot be done here')) if of(k)), flush=True); sys.exit(len(of('PASS')) < every)
