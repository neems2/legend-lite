"""STORY 9. A team brings in a new feed; a week later another team relies on it every morning. From the first file to the month-end question."""
from kit import *; import share; from lakes import *; from week import *; import inspect, kit, models as m
WHERE = os.environ.get('ON', 'postgres'); L = LAKES[WHERE](); p = L.p; THEMES = {}
DESK, RISK, READS = p + 'desk::Live', p + 'risk::Live', p + 'risk::Reads'; CSV_, ANY = m.CSV, 'meta::pure::metamodel::relation::Relation<Any>[1]'
def mine(text):
    """A schema and a package of this story's own, on a database that others use too."""
    for w in ('desk', 'risk'): text = re.sub(rf'(?<![\w:]){w}(?=::|__)', p + w, text).replace(f'datasetGroup={w} ', f'datasetGroup={p}{w} ')
    return text
def S(n, theme, rows_, what, do, want=None, needs=None, **k):
    """A step, with the theme it proves and the rows of the matrix it stands for. `needs`: what the database must have for it. Where it has not, the step counts, and does not pass."""
    if needs and needs in L.why: print(f"{'NOT HERE':17} {n:6}         [{theme}: {rows_}] {what}\n{'':31}{L.why[needs]}", flush=True); STEPS.append([n, what, 'NOT HERE', L.why[needs], 0]); THEMES[n] = theme; return None
    THEMES[n] = theme; return step(n, f'[{theme}: {rows_}] {what}', do, want, **k)
def missing(words_): raise NotImplementedError(words_)
def has(*names):
    """A command of lite's by any of the names it may be given one day: the one place to change when it is built."""
    return next((getattr(ll, n) for n in names if hasattr(ll, n)), None)

# ---- the desk's text ------------------------------------------------------------------------------------------------
def private(venue=False):
    return mine(f'''###Pure
Class desk::Evening {{ businessDate: StrictDate[1]; last: Boolean[1]; }}
###Lakehouse
Ingest desk::Trades Delta{CSV_} batchAttributesType=desk::Evening writeMode=BatchMilestoned datasetGroup=desk 
[ TRADE( ID: BigInt[1], DAY: StrictDate[1], REGION: Varchar(8)[1], SYMBOL: Varchar(12)[1], QTY: BigInt[1], PX: Decimal(18,4)[1]{', VENUE: Varchar(8)' if venue else ''} ) pk=[ ID ]; ]
Ingest desk::Prices Delta{'<Parquet>' if L.parquet else CSV_} batchAttributesType=desk::Evening writeMode=BatchMilestoned datasetGroup=desk 
[ PRICE( DAY: StrictDate[1], SYMBOL: Varchar(12)[1], CLOSE: Decimal(18,4)[1] ) pk=[ DAY, SYMBOL ]; ]
Ingest desk::Views autoTrigger=true datasetGroup=desk 
barrier={{latest|($latest->filter(r|$r.batch_attributes->to(@desk::Evening).last == true)->size() == 2) && ($latest->extend(~DAY: r|$r.batch_attributes->to(@desk::Evening).businessDate)->distinct(~[DAY])->size() == 1)}}
[
  HELD( |#I{{desk::Trades.TRADE}}#->latest()->groupBy(~[REGION, SYMBOL], ~[QTY: x|$x.QTY : y|$y->sum()])->join({m.LAST.replace('desk::Prices.PRICE', 'desk::Prices.PRICE')}, JoinKind.LEFT, {{a, b|$a.SYMBOL == $b.S}})->extend(~VALUE: x|$x.QTY->toOne() * $x.CLOSE->toOne())->select(~[REGION, SYMBOL, QTY, CLOSE, VALUE]) ) pk=[ REGION, SYMBOL ] writeMode=BatchMilestoned;
  DAYS( |#I{{desk::Prices.PRICE}}#->latest()->groupBy(~[], ~[DAY: x|$x.DAY : y|$y->max()]) ) pk=[ DAY ] writeMode=BatchMilestoned;
]
Deployment desk::Live {{ deploys: [ desk::Trades, desk::Prices, desk::Views, desk::Book ]; history: desk::Con keep [ appended: all, milestoned: versions ]; }}
###Relational
Database desk::DB ( )
###Connection
''') + L.connection(p + 'desk::Con', p + 'desk::DB')
HELD = '#I{desk::Views.HELD}#->latest()->select(~[REGION, SYMBOL, QTY, CLOSE, VALUE])'
def book(positions=HELD, more='', trades='[ID, DAY, REGION, SYMBOL, QTY, PX]'):
    return mine(f'''###DataProduct
DataProduct desk::Book {{ title: 'What the desk holds' accessPoints: [ all ('Positions, and the trades behind them') [
  positions ('What is held of each symbol in each region after the last complete evening, valued at its last close, in dollars'): LH(|{positions}),
  trades ('Every trade as it stands now'): LH(|#I{{desk::Trades.TRADE}}#->latest()->select(~{trades})),
  day ('The last business day that is complete in positions'): LH(|#I{{desk::Views.DAYS}}#->latest()->select(~[DAY])){more}
], model ('The desk\\'s classes') Model {{ mapping: desk::PositionMap; }} [ ] ] }}
''')
def public(value='VALUE'):
    """What the desk publishes to other teams: its class, and a data space over its product."""
    return mine(f'''###Pure
Class {{meta::pure::profiles::doc.doc = 'What the desk holds of one symbol in one region'}} desk::Position
{{ region: String[1]; symbol: String[1]; qty: Integer[1]; close: Decimal[1]; {{meta::pure::profiles::doc.doc = 'The quantity at the last close, in dollars'}} value: Decimal[1]; }}
function desk::positionRows(): {ANY} {{ #P{{desk::Book.positions}}# }}
###Mapping
Mapping desk::PositionMap ( *desk::Position: Relation {{ ~func desk::positionRows():Relation<Any>[1] region: REGION, symbol: SYMBOL, qty: QTY, close: CLOSE, value: {value} }} )
###DataSpace
DataSpace desk::Positions {{ executionContexts: [ {{ name: 'default'; mappingProvider: desk::Book.model; }} ]; defaultExecutionContext: 'default'; title: 'The desk\\'s positions'; }}
''')

# ---- RISK's text ----------------------------------------------------------------------------------------------------
OVER = 'desk::Position.all()->filter(q|$q.value > $q.limit.most)->project(~[REGION: q|$q.region, SYMBOL: q|$q.symbol, VALUE: q|$q.value, MOST: q|$q.limit.most->toOne()])->withMapping(risk::Composed)'
def risk(kept, copy=False):
    """`kept`: with the view of its own that keeps the answer, a product on it, and a data space on that; `copy`: with a feed of copied rows in the view's place."""
    views = f'''Ingest risk::Views autoTrigger=true datasetGroup=risk 
[ OVER( |{OVER} ) pk=[ REGION, SYMBOL ] writeMode=BatchMilestoned; DAYS( |#P{{desk::Book.day}}# ) pk=[ DAY ] writeMode=BatchMilestoned; ]
''' if not copy else f'''Ingest risk::Views Snapshot{CSV_} writeMode=BatchMilestoned datasetGroup=risk 
[ OVER( REGION: Varchar(8)[1], SYMBOL: Varchar(12)[1], VALUE: Decimal(38,4)[1], MOST: Decimal(18,2)[1] ) pk=[ REGION, SYMBOL ]; DAYS( DAY: StrictDate[1] ) pk=[ DAY ]; ]
'''
    return mine(f'''###Pure
Class risk::Limit {{ region: String[1]; symbol: String[1]; most: Decimal[1]; }}
Association risk::Position_Limit {{ position: desk::Position[0..1]; limit: risk::Limit[0..1]; }}
function risk::limitRows(): {ANY} {{ #I{{risk::Limits.LIMIT}}#->latest() }}
###Mapping
Mapping risk::LimitMap ( *risk::Limit: Relation {{ ~func risk::limitRows():Relation<Any>[1] region: REGION, symbol: SYMBOL, most: MOST }} )
Mapping risk::Composed
(
  include dataspace desk::Positions
  include mapping risk::LimitMap
  risk::Position_Limit: ModelJoin {{ {{position: desk::Position[1], limit: risk::Limit[1]|($position.region == $limit.region) && ($position.symbol == $limit.symbol)}} }}
)
###Lakehouse
Ingest risk::Limits Snapshot{CSV_} writeMode=BatchMilestoned datasetGroup=risk 
[ LIMIT( REGION: Varchar(8)[1], SYMBOL: Varchar(12)[1], MOST: Decimal(18,2)[1] ) pk=[ REGION, SYMBOL ]; ]
{views if kept else ''}Deployment risk::Live {{ deploys: [ risk::Limits{', risk::Views, risk::Watch' if kept else ''} ]; history: risk::Con keep [ appended: all, milestoned: versions ]; }}
Deployment risk::Reads {{ deploys: [ risk::Limits, desk::Book ]; history: risk::Con keep [ appended: all, milestoned: versions ]; }}
###Relational
Database risk::DB ( )
###Connection
''') + L.connection(p + 'risk::Con', p + 'risk::DB') + (mine(f'''###DataProduct
DataProduct risk::Watch {{ title: 'Limits' accessPoints: [ all ('Limits') [
  breaches ('Positions above their limit, after the last complete day of the desk'): LH(|#I{{risk::Views.OVER}}#->latest()->select(~[REGION, SYMBOL, VALUE, MOST])),
  day ('The desk\\'s business day that breaches is of'): LH(|#I{{risk::Views.DAYS}}#->latest()->select(~[DAY]))
], model ('RISK\\'s classes') Model {{ mapping: risk::BreachMap; }} [ ] ] }}
###Pure
Class risk::Breach {{ region: String[1]; symbol: String[1]; value: Decimal[1]; most: Decimal[1]; }}
function risk::breachRows(): {ANY} {{ #P{{risk::Watch.breaches}}# }}
###Mapping
Mapping risk::BreachMap ( *risk::Breach: Relation {{ ~func risk::breachRows():Relation<Any>[1] region: REGION, symbol: SYMBOL, value: VALUE, most: MOST }} )
###DataSpace
DataSpace risk::Breaches {{ executionContexts: [ {{ name: 'default'; mappingProvider: risk::Watch.model; }} ]; defaultExecutionContext: 'default'; }}
''') if kept else '')

# ---- files ----------------------------------------------------------------------------------------------------------
def tradesfile(name, its, cols=COLS): return csv(f'{WHERE}-{name}.csv', cols, its)
def pricesfile(name, its):
    if not L.parquet: return csv(f'{WHERE}-{name}.csv', PRICE, its)
    import duckdb; f = FILES / f'{WHERE}-{name}.parquet'; c = duckdb.connect(); c.execute('CREATE TABLE t ("DAY" DATE, "SYMBOL" VARCHAR, "CLOSE" DECIMAL(18,4))')
    if its: c.executemany('INSERT INTO t VALUES (?, ?, ?)', [list(i) for i in its])
    c.execute(f"COPY t TO '{f}' (FORMAT parquet)"); return str(f)

def main():
    L.fresh(); known, shown = Known(), None; whole = private() + book() + public(); live = {'desk': whole}
    BOOK, WATCH = p + 'desk__book', p + 'risk__watch'
    dep = L.deploys
    def put(feed, path, day, last=True, name=None, model=None):
        return ll.load(model or live['desk'], DESK, p + f'desk::{feed}', {dict(Trades='TRADE', Prices='PRICE')[feed]: path}, request=name, attributes={'businessDate': day.isoformat(), 'last': last}, opens=L.opens('desk_load'))
    def region(day, r, last, name=None):
        its, cols = traded(day, r), COLS; known.take(its)
        if live.get('venue'): its, cols = [(*t, 'XLON') for t in its], COLS + ['VENUE']
        return put('Trades', tradesfile(f'trades-{r}-{day}', its, cols), day, last, name or f'trades-{r}-{day}')
    def prices(day, its=None, name=None): its = priced(day) if its is None else its; known.take(prices=its); return put('Prices', pricesfile(name or f'prices-{day}', its), day, True, name or f'prices-{day}')
    def evening(day, regions=REGIONS): prices(day); return [region(day, r, r == regions[-1]) for r in regions][-1]
    sees = lambda who='desk_ann': L.sql(who, f'SELECT region, symbol, qty, close, value FROM {BOOK}.positions')
    def fresh_of(who, schema):
        """The business day that a product's rows are of, as LITE says it: a view of the product's own schema that names the day and when it was refreshed (the signed design of 2026-12-29, rule 4)."""
        its = L.columns(who, schema); point = 'positions' if schema == BOOK else 'breaches'
        if (f'{point}_refreshed', 'batch_attributes') in [(x.lower(), y.lower()) for x, y in its]:
            said = L.sql(who, f'SELECT batch_attributes FROM {schema}.{point}_refreshed WHERE direct IS NULL')[0][0]
            said = json.loads(said) if isinstance(said, str) else said or {}
            day = next((v for k, v in said.items() if re.search('business_?da', k.lower())), None)
            return day and type(MON23).fromisoformat(day)
        day = next(((t, c) for t, c in its if re.search('business_?da', c)), None)
        if not day: raise LookupError(f'nothing in {schema} says when it was refreshed or which business day it is of: it has {", ".join(sorted({t for t, _ in its}))}')
        return L.sql(who, f'SELECT max({day[1]}) FROM {schema}.{day[0]}')[0][0]
    mornings = []
    def morning(at, desks, risks):
        """What lite tells the two who wait, on one morning: RISK of the desk's product, the third person of RISK's."""
        for who, schema, day in (('risk_load', BOOK, desks), ('fin_cat', WATCH, risks)):
            try: got = fresh_of(who, schema)
            except LookupError: got = 'nothing'
            mornings.append((at, who.split('_')[0], got, day))
    by_day = lambda who, schema: L.sql(who, f'SELECT day FROM {schema}.day')[0][0]

    print(f'\n-- {L.name}. Monday 23 November: the desk brings in its feed: three files of trades and one of prices every evening, and four weeks of them to begin with', flush=True)
    S('9.1', 'rights', 'E4', "the administrator asks lite what rights the desk's two service accounts need", lambda: (has('rights', 'grants', 'needed_rights') or missing('lite has no command that says it: the rights are found by trial, one refusal after another'))(whole, DESK), lambda r: all(any(a['account'].startswith(d) and a['rights'] for a in r['accounts']) for d in ('deploys ', 'loads ', 'refreshes ', 'reads ')) if L.accounts else r)
    S('9.2', 'products', 'I1 P1', "the desk's service account deploys: two feeds, a view that joins them, a product", lambda: dep('desk_deploy', whole, DESK), lambda r: {x['access_point'].split('.')[-1] for x in r if x.get('access_point')} >= {'positions', 'trades', 'day'})
    L.loads(p + 'desk', 'desk_load'); L.reads(BOOK, 'desk_ann')
    S('9.3', 'rights', 'I21 E2 I17', 'the loading account may load, and cannot make a table of its own', lambda: L.sql('desk_load', f'CREATE TABLE {p}desk.mine (x int)'), refused='insufficient privileges' if WHERE == 'snowflake' else 'permission denied', needs='accounts')
    month = lambda f, ext: [f(d, ext) for d in HISTORY]
    old = [tradesfile(f'trades-{r}-{d}', traded(d, r)) for d in HISTORY for r in REGIONS]; past = [pricesfile(f'prices-{d}', priced(d)) for d in HISTORY]
    S('9.4', 'ingest', 'I10 I18', f'four weeks of trades: {len(old)} CSV files, given to one load', lambda: put('Trades', old, HISTORY[-1], True, 'history'), lambda r: r[0]['inserted'] == 240)
    if not ok(): S('9.4b', 'ingest', 'I10', '... joined into one file by hand', lambda: put('Trades', tradesfile('history', [t for d in HISTORY for r in REGIONS for t in traded(d, r)]), HISTORY[-1], True, 'history'), lambda r: r[0]['inserted'] == 240, way=True)
    if not L.parquet: note(L.why['parquet'])
    S('9.5', 'ingest', 'I10 I18', f'four weeks of prices: {len(past)} {"Parquet" if L.parquet else "CSV"} files, given to one load', lambda: put('Prices', past, HISTORY[-1], True, 'history-prices'), lambda r: r[0]['inserted'] == 60)
    if not ok(): S('9.5b', 'ingest', 'I10', '... joined into one file by hand', lambda: put('Prices', pricesfile('history-prices', [x for d in HISTORY for x in priced(d)]), HISTORY[-1], True, 'history-prices'), lambda r: r[0]['inserted'] == 60, way=True)
    for d in HISTORY: [known.take(traded(d, r)) for r in REGIONS]; known.take(prices=priced(d))
    S('9.6', 'matviews', 'M1 M2 M7', 'the view that joins the two feeds has followed by itself, and the product is right', sees, known.picture()); shown = known.picture()
    # the first evening
    prices(MON23); three = [tradesfile(f'trades-{r}-{MON23}', traded(MON23, r)) for r in REGIONS]
    S('9.7', 'ingest', 'I10', "Monday evening: the evening's three files of trades, given to one load", lambda: put('Trades', three, MON23, True, f'trades-{MON23}'), lambda r: r[0]['inserted'] == 12)
    whole_evening = ok()
    if whole_evening: [known.take(traded(MON23, r)) for r in REGIONS]
    else:
        [region(MON23, r, False) for r in REGIONS[:2]]
        S('9.8', 'availability', 'A1 A11 Q16', '... one after another: with two of the three in, readers still have Friday, whole', sees, shown, way=True)
        S('9.9', 'ingest', 'I2 I3', '... the third says that it is the last (an attribute of the desk\'s own, which its view\'s barrier waits for)', lambda: region(MON23, 'AMER', True), way=True)
    S('9.10', 'products', 'M7 P5 Q1', '... and the product has Monday', sees, known.picture()); shown = known.picture()
    S('9.11', 'ingest', 'I6', "the evening's job is run a second time by mistake: nothing lands twice", lambda: put('Trades', three, MON23, True, f'trades-{MON23}') if whole_evening else region(MON23, 'AMER', True), lambda r: r[0]['already_landed'])
    def landed():
        said = repr(L.ask('desk_load', live['desk'], f'|#I{{{p}desk::Trades.TRADE|metadata}}#', DESK)).lower(); say = {'when': 'datetime' in said, 'from which file': f'trades-amer-{MON23}' in said, 'how many rows': bool(re.search(r'row_?count|_rows|inserted|incoming', said))}
        return {**say, 'by which account': L.login('desk_load').lower() in said} if L.accounts else say
    S('9.12', 'ingest', 'I19 E6', 'the desk looks at what has landed: when, from which file, how many rows, by which account', landed, lambda r: all(r.values()), needs='accounts')
    if not L.accounts: S('9.12b', 'ingest', 'I19', '... all of it but the account', landed, lambda r: all(r.values()), way=True)

    print('\n-- Tuesday 24 November, morning: RISK, a second team, wants to rely on it', flush=True)
    L.reads(BOOK, 'risk_deploy', 'risk_load', 'risk_bob')
    S('9.13', 'products', 'P10', 'RISK finds the product and what each of its columns means, in the database', lambda: L.sql('risk_bob', {'postgres': f"SELECT attname, col_description(attrelid, attnum) FROM pg_attribute WHERE attrelid = '{BOOK}.positions'::regclass AND attnum > 0", 'duckdb': f"SELECT column_name, comment FROM duckdb_columns() WHERE lower(schema_name) = '{BOOK}' AND table_name = 'positions'", 'snowflake': f"SELECT column_name, comment FROM information_schema.columns WHERE lower(table_schema) = '{BOOK}' AND table_name = 'POSITIONS'"}[WHERE]), lambda r: r and all(x[1] for x in r))
    ALLP = mine('|desk::Position.all()->project(~[REGION: q|$q.region, SYMBOL: q|$q.symbol, QTY: q|$q.qty, CLOSE: q|$q.close, VALUE: q|$q.value])->withMapping(desk::PositionMap)')
    handed = lambda value='VALUE', b=None: public(value) + (b or book()) + mine('###Relational\nDatabase desk::DB ( )\n###Connection\n') + L.connection(p + 'desk::Con', p + 'desk::DB')  # when lite can write a product's public face, it goes here
    alone = PUB = hasattr(ll, 'publish')
    if PUB:
        file = ll.publish(whole); live['handed'] = share.MARK + file
        S('9.14', 'query', 'P8 Q10 C8', "RISK holds the desk's public file and nothing else, and asks the class", lambda: L.ask('risk_bob', live['handed'], ALLP.replace(mine('->withMapping(desk::PositionMap)'), mine('->from(desk::Positions)')), None), shown)
        S('9.14c', 'products', 'P8', "... a file with none of the desk's feeds, views or rules in it", lambda: [w for w in ('Ingest', 'TRADE(', 'PRICE', 'groupBy', 'join', '#I{', 'barrier', 'password', 'desk::Trades', 'desk::Views') if w in file], [])
        strip = lambda text: '\n'.join(l for l in text.split('\n') if not l.startswith(mine('Deployment risk::Reads')))
    else: live['handed'] = whole; strip = lambda text: text; S('9.14', 'query', 'P8 Q10 C8', "RISK holds what the desk publishes alone, and asks the class", lambda: missing('nothing writes a public file'), shown); S('9.14c', 'products', 'P8', "... a file with none of the desk's feeds, views or rules in it", lambda: missing('nothing writes a public file'))
    S('9.15', 'query', 'Q10 P8', '... by the name of the data space alone', lambda: L.ask('risk_bob', live['handed'], ALLP.replace(mine('->withMapping(desk::PositionMap)'), mine('->from(desk::Positions)')), None), shown)
    S('9.16', 'rights', 'Q2 P19 E1', "RISK cannot read the desk's own tables, by SQL", lambda: L.sql('risk_bob', f'SELECT count(*) FROM {p}desk.trade'), refused='not authorized' if WHERE == 'snowflake' else 'permission denied', needs='accounts')
    S('9.17', 'rights', 'Q2', "... or by lite", lambda: L.ask('risk_bob', whole, f'|#I{{{p}desk::Trades.TRADE}}#->latest()', DESK), refused='not authorized' if WHERE == 'snowflake' else 'permission denied', needs='accounts')
    lone = strip(risk(False)); limits = lambda model: ll.load(model, RISK, p + 'risk::Limits', {'LIMIT': tradesfile('limits', [(r, s, x) for (r, s), x in LIMITS.items()], ['REGION', 'SYMBOL', 'MOST'])}, request='limits-1', opens=L.opens('risk_load'))
    S('9.18', 'ingest', 'I1 C8', "RISK deploys and loads its own limits, its text beside the desk's published model", lambda: (dep('risk_deploy', lone + live['handed'], RISK), L.loads(p + 'risk', 'risk_load'), limits(lone + live['handed']))[2], lambda r: r[0]['inserted'] == 9)
    L.reads(p + 'risk', 'risk_bob')
    S('9.19', 'query', 'Q10 P9 C8', "RISK includes the desk's data space, relates its own class to the desk's by a model join, and asks what is over its limit, on its own deployment", lambda: L.ask('risk_bob', lone + live['handed'], '|' + mine(OVER), RISK), breaches(shown)); at = RISK
    if not ok(): at = READS; S('9.19b', 'query', 'Q10 P9', '... on another deployment, written for reading, that names its limits and the desk\'s product', lambda: L.ask('risk_bob', lone + live['handed'], '|' + mine(OVER), READS), breaches(shown), way=True)
    kept = strip(risk(True)); why = S('9.20', 'matviews', 'M5 M6 M15 P9', "RISK keeps that answer as a view of its own, and publishes a product and a data space on it", lambda: dep('risk_deploy', kept + live['handed'], RISK), lambda r: {x['access_point'].split('.')[-1] for x in r if x.get('access_point')} >= {'breaches', 'day'}); real = ok()
    if not real:
        kept = strip(risk(True, copy=True)); S('9.20b', 'matviews', 'M5', "... a copy in its place: a feed of RISK's own that its job fills from the product, and the product and data space on that", lambda: dep('risk_deploy', kept + live['handed'], RISK), way=True)
    L.loads(p + 'risk', 'risk_load'); L.reads(WATCH, 'risk_bob', 'fin_cat'); last = [None]
    def job():
        """RISK's own job, which its scheduler runs every few minutes: it goes when the desk has a new complete day, else it does nothing."""
        if real: return ll.refresh(kept + live['handed'], RISK, p + 'risk::Views', opens=L.opens('risk_load'))
        raise LookupError(f'RISK has no view on the desk\'s product to refresh: {words(why)}')
    def bring():
        """The same by the copy: RISK asks the desk's `day`, and where it has moved writes the answer to files and loads them."""
        if real: return job()
        day = by_day('risk_load', BOOK); its = L.ask('risk_load', kept + live['handed'], '|' + mine(OVER), at)
        if (day, its) == last[0]: return 'nothing new'
        last[0] = (day, its); return ll.load(kept + live['handed'], RISK, p + 'risk::Views', {'OVER': tradesfile('over', its, ['REGION', 'SYMBOL', 'VALUE', 'MOST']), 'DAYS': tradesfile('days', [(day,)], ['DAY'])}, may_be_empty=['OVER'], request=f'{day}-{time.time()}', opens=L.opens('risk_load'))
    S('9.21', 'availability', 'A3 A4', 'RISK asks, by what lite says of the product, whether Monday is complete and it may start', lambda: fresh_of('risk_load', BOOK), MON23)
    S('9.21b', 'availability', 'A3', "... by an access point that the desk wrote for it, over a view of the last day", lambda: by_day('risk_load', BOOK), MON23, way=True)
    S('9.22', 'availability', 'A4 A16 M16', "RISK's scheduled job brings its view up to date", job, lambda r: r)
    if not ok(): S('9.22b', 'availability', 'A4', '... by copying the answer', bring, way=True)
    says = lambda who='fin_cat': L.sql(who, f'SELECT region, symbol, value, most FROM {WATCH}.breaches')
    S('9.23', 'products', 'P2 P13 Q13', "a third person asks RISK's product, in SQL", says, breaches(shown), copy=not real)
    BR = mine('|risk::Breach.all()->filter(b|$b.value > 6000)->project(~[REGION: b|$b.region, SYMBOL: b|$b.symbol, VALUE: b|$b.value, MOST: b|$b.most])'); big = [r for r in breaches(shown) if r[2] > 6000]
    S('9.24', 'query', 'Q10 P8', "... and its data space, by RISK's class, in Python", lambda: L.ask('fin_cat', kept + live['handed'], BR + mine('->from(risk::Breaches)'), None), big, copy=not real)
    if not ok(): S('9.24b', 'query', 'Q10', '... naming the mapping and the deployment', lambda: L.ask('fin_cat', kept + live['handed'], BR + mine('->withMapping(risk::BreachMap)'), RISK), big, way=True)
    S('9.25', 'availability', 'A2 A3', '... and asks, by what lite says, whether the number is of Monday', lambda: fresh_of('fin_cat', WATCH), MON23, copy=not real)
    S('9.26', 'rights', 'Q2 P11', "the third person cannot read the desk's product, which nobody gave them", lambda: L.sql('fin_cat', f'SELECT count(*) FROM {BOOK}.positions'), refused='not authorized' if WHERE == 'snowflake' else 'permission denied', needs='accounts')
    L.reads(BOOK, 'fin_cat')

    print("\n-- Tuesday evening: New York's file does not come. It comes on Wednesday morning", flush=True)
    prices(TUE24); region(TUE24, 'EMEA', False); held_back = shown
    S('9.27', 'availability', 'A7 O1', 'the desk\'s last load of the evening says what the day still waits for', lambda: [x['waits_for'] for x in region(TUE24, 'APAC', False) if x.get('waits_for')], lambda r: r and 'Trades' in ' '.join(r))
    S('9.28', 'availability', 'A3 A7', 'Wednesday, 06:00: RISK is told that the last complete day is Monday, so it does not start', lambda: fresh_of('risk_load', BOOK), MON23)
    S('9.28b', 'availability', 'A3', "... by the desk's own access point", lambda: by_day('risk_load', BOOK), MON23, way=True)
    S('9.29', 'availability', 'A11 Q16', '... and nobody reads half of Tuesday', sees, held_back)
    def six_o_clock():
        """The desk's own job of 06:00, which its scheduler tells people of when it fails: it says which day it expects, so that it fails too where nothing at all has come."""
        if 'expects' not in inspect.signature(ll.refresh).parameters: missing('a refresh cannot be told which day to expect: where some of the evening has come it fails, and says that its views wait; where none has, it ends well, and nobody is told')
        try: ll.refresh(live['desk'], DESK, p + 'desk::Views', expects={'businessDate': TUE24.isoformat()}, opens=L.opens('desk_load'))
        except Exception as e: return words(e)
        raise LookupError('the job ended well, and nobody is told')
    S('9.30', 'availability', 'A7 O2', 'somebody is told that New York is late', six_o_clock, lambda r: 'desk::Trades' in r and TUE24.isoformat() in r)
    region(TUE24, 'AMER', True); shown = known.picture()
    S('9.31', 'availability', 'A4 A9', "09:10: the file lands: the desk's product, RISK's and the third's number are of Tuesday, and right", lambda: (bring(), sees('risk_bob'), says())[1:], lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    S('9.32', 'availability', 'A3', '... and lite says that it is Tuesday\'s', lambda: fresh_of('fin_cat', WATCH), TUE24, copy=not real)

    print('\n-- Wednesday evening: the file of prices is empty', flush=True)
    got = S('9.33', 'ingest', 'I8', 'the load of a file with no rows is stopped, unless the desk says that it may be empty', lambda: put('Prices', pricesfile('prices-empty', []), WED25, True, 'prices-empty'), refused='empty')
    [region(WED25, r, r == 'AMER') for r in REGIONS]
    S('9.34', 'availability', 'I8 A11 I23', 'nobody is shown Wednesday\'s trades at Tuesday\'s prices as if the day were complete', sees, shown)
    S('9.34b', 'availability', 'A3', "... the desk's own access point says that the day is still Tuesday", lambda: by_day('risk_load', BOOK), TUE24, way=True)
    morning('Thursday, before the right file', TUE24, TUE24); prices(WED25, name='prices-again'); shown = known.picture()
    S('9.35', 'availability', 'A8 A9', 'the right file comes: every number is of Wednesday, and right', lambda: (bring(), sees('risk_bob'), says())[1:], lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    morning('Thursday, after it', WED25, WED25)

    print('\n-- Thursday 26 November: New York is shut, and sends nothing', flush=True)
    prices(THU26); [region(THU26, r, False) for r in ('EMEA', 'APAC')]
    S('9.36', 'availability', 'A17 A7', 'the day is complete without New York, since it is a holiday there: nobody has to do anything', lambda: by_day('risk_load', BOOK), THU26, wish=True)
    if not ok(): S('9.36b', 'availability', 'A17', "... the desk's job knows the calendar, and says of London's or Tokyo's file that it is the last (here: Tokyo's sent again so, with an id of its own)", lambda: (put('Trades', tradesfile(f'trades-APAC-{THU26}', traded(THU26, 'APAC')), THU26, True, 'holiday'), by_day('risk_load', BOOK))[1], THU26, way=True)
    shown = known.picture(); S('9.37', 'availability', 'A4 A5', '... and every number is of Thursday, and right', lambda: (bring(), sees('risk_bob'), says())[1:], lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    morning('Friday', THU26, THU26)

    print("\n-- Friday evening: London's file is cut in half on its way", flush=True)
    prices(FRI27); full = pathlib.Path(tradesfile('cut', traded(FRI27, 'EMEA'))).read_text(); half = FILES / f'{WHERE}-cut.csv'; half.write_text(full[:len(full) // 2 + 3])
    S('9.38', 'ingest', 'I7', 'the file is refused whole, by its name and the line', lambda: put('Trades', str(half), FRI27, False, 'cut'), refused='line')
    if not L.parquet: S('9.38b', 'ingest', 'I7', '... and so is a Parquet file cut in half, as a broken file', None, needs='parquet')
    else:
        whole_ = pathlib.Path(pricesfile('cutprices', priced(FRI27))).read_bytes(); hp = FILES / f'{WHERE}-cutprices.parquet'; hp.write_bytes(whole_[:len(whole_) // 2])
        def broken():
            try: put('Prices', str(hp), FRI27, True, 'cutprices')
            except Exception as e:
                if 'no column' in str(e): raise LookupError(f'refused, but it sends the desk to its model, where nothing is wrong, and not to the broken file: {e}')
                return words(e)
            raise LookupError('half a file landed')
        S('9.38b', 'ingest', 'I7', '... and so is a Parquet file cut in half, as a broken file', broken, lambda r: 'cutprices' in r)
    S('9.39', 'ingest', 'I7 Q16', '... and readers go on with Thursday', sees, shown)
    half.write_text(''.join(full.splitlines(True)[:3]))
    def counted():
        if 'rows' not in inspect.signature(ll.load).parameters: missing('a load cannot be told how many rows were sent: two rows of four would land, and nobody would know')
        try: ll.load(live['desk'], DESK, p + 'desk::Trades', {'TRADE': str(half)}, rows={'TRADE': 4}, request='short', attributes={'businessDate': FRI27.isoformat(), 'last': False}, opens=L.opens('desk_load'))
        except Exception as e: return words(e)
        raise LookupError('half a file landed')
    S('9.40', 'ingest', 'I8 I23', 'cut between two lines, so that it looks whole: the load can be told how many rows were sent, and stops', counted, lambda r: '2 rows' in r and '4 were sent' in r, wish=True)
    [region(FRI27, r, r == 'AMER') for r in REGIONS]; shown = known.picture()
    S('9.41', 'availability', 'A8 I15', 'the file is sent again, whole: every number is of Friday, and right', lambda: (bring(), sees('risk_bob'), says())[1:], lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    morning('Monday', FRI27, FRI27)

    print('\n-- Monday 30 November, month end: AAA comes at ten times its price. It is seen on Tuesday, after the morning report', flush=True)
    def number(who, schema, point):
        """The number of a product's state, which goes up when its rows change: None where lite keeps none."""
        return L.sql(who, f'SELECT number FROM {schema}.{point}_refreshed WHERE direct IS NULL')[0][0] if (f'{point}_refreshed', 'number') in L.columns(who, schema) else None
    numbers = lambda: [number('risk_load', BOOK, 'positions'), number('fin_cat', WATCH, 'breaches')]
    before = [(d, s, c) for (d, s), c in known.prices.items()]; right_prices = priced(MON30); wrong = [(d, s, c * 10 if s == 'AAA' else c) for d, s, c in right_prices]
    prices(MON30, wrong); [region(MON30, r, r == 'AMER') for r in REGIONS]; reported = known.picture(); bring(); time.sleep(3); told = dt.datetime.now(dt.timezone.utc).replace(tzinfo=None); time.sleep(2)
    S('9.42', 'products', 'P2', "what was reported on Tuesday morning, with the wrong price in it", lambda: (sees('fin_cat'), says()), lambda r: alike(r[0], reported, False) and alike(r[1], breaches(reported), False), copy=not real)
    read = numbers()
    def taken_back():
        (has('take_back', 'undo', 'withdraw', 'unload') or missing('lite has no command that takes a delivery back: a corrected file must be made and sent'))(live['desk'], DESK, p + 'desk::Prices', request=f'prices-{MON30}', opens=L.opens('desk_load'))
        return L.ask('desk_load', live['desk'], f'|#I{{{p}desk::Prices.PRICE}}#->latest()->select(~[DAY, SYMBOL, CLOSE])', DESK)
    S('9.43', 'ingest', 'I9', 'the desk takes the delivery back: the prices are as they were before it', taken_back, before)
    prices(MON30, name='prices-right'); shown = known.picture()
    S('9.44', 'availability', 'A9 I5', "a corrected file goes through everything: the desk's product, RISK's, the third's number", lambda: (bring(), sees('risk_bob'), says())[1:], lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    morning('Tuesday', MON30, MON30)
    S('9.45', 'availability', 'A2 A9', '... and RISK and the third are told that Monday has changed since they read it (a number that went up)', lambda: (read, numbers()) if None not in read else missing(f'nothing in {WATCH} says that its rows have changed'), lambda r: all(was < now for was, now in zip(*r)), copy=not real)

    print("\n-- Tuesday 1 December: the desk's files have a column more, VENUE", flush=True)
    prices(TUE1); more = COLS + ['VENUE']; known_before = shown
    def wide(r, last, model=None, name=None): return put('Trades', tradesfile(f'wide-{r}', [(*t, 'XLON') for t in traded(TUE1, r)], more), TUE1, last, name or f'wide-{r}', model)
    S('9.46', 'ingest', 'I16', 'the evening goes on: the columns that lite knows are read, and it says that there is one more', lambda: [wide(r, r == 'AMER') for r in REGIONS], lambda r: all('VENUE' in str(its[0].get('not_read')) for its in r)); went = ok()
    texts = dict(private=private(True), book=book(trades='[ID, DAY, REGION, SYMBOL, QTY, PX, VENUE]')); wider = texts['private'] + texts['book'] + public()
    S('9.47', 'ingest', 'I16 C4', "the desk adds VENUE to its feed and its product, and deploys", lambda: dep('desk_deploy', wider, DESK), lambda r: r); added = ok()
    if not added:
        def altered(): L.ddl(f'ALTER TABLE {p}desk.trade ADD COLUMN venue varchar(8)'); return dep('desk_deploy', wider, DESK)
        S('9.47b', 'ingest', 'I16', '... after the administrator has added it to the table by hand', altered, lambda r: r, way=True); added = ok()
    if added: live['venue'] = True; live['desk'] = wider; live['handed'] = live['handed'] if alone else wider
    if not went:
        for r in REGIONS: (wide(r, r == 'AMER') if added else put('Trades', tradesfile(f'narrow-{r}', traded(TUE1, r)), TUE1, r == 'AMER', f'narrow-{r}'))
    [known.take(traded(TUE1, r)) for r in REGIONS]; shown = known.picture()
    S('9.48', 'products', 'P3 E5 I16', 'the files are in, nobody was given a right again, and every number is of Tuesday, and right', lambda: (bring(), sees('risk_bob'), says())[1:], lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    morning('Wednesday', TUE1, TUE1)

    print("\n-- Wednesday 2 December: the desk wants its column VALUE to be named USD", flush=True)
    evening(WED2); shown = known.picture(); feed = private(added); tr = '[ID, DAY, REGION, SYMBOL, QTY, PX, VENUE]' if added else '[ID, DAY, REGION, SYMBOL, QTY, PX]'
    plain = feed + book(HELD.replace(', VALUE])', ', VALUE])->rename(~VALUE, ~USD)'), trades=tr) + public('USD')
    S('9.49', 'products', 'P4 C4', 'renamed as one would: the deploy is refused, since others read it', lambda: dep('desk_deploy', plain, DESK), refused='with a column')
    if not ok():
        def broken():
            try: sees('risk_bob'); return 'nothing: it still reads'
            except Exception as e: return words(e)[:330]
        note('it went out. What RISK and the third person see now: ' + broken()); dep('desk_deploy', live['desk'], DESK)
        S('9.49b', 'rights', 'E5 C3 P3', '... the desk puts its product back as it was: RISK can read', lambda: sees('risk_bob'), shown); L.reads(BOOK, 'risk_deploy', 'risk_load', 'risk_bob', 'fin_cat', 'desk_ann')
    both_ = book(HELD + '->extend(~USD: x|$x.VALUE)', trades=tr); both = feed + both_ + public('USD')
    S('9.50', 'products', 'P4 C4', 'the new name beside the old, and the class moved to it: deployed', lambda: dep('desk_deploy', both, DESK), lambda r: r)
    if ok(): live['desk'] = both; live['handed'] = live['handed'] if alone else both
    S('9.51', 'products', 'P9 C8', "RISK, whose text names the desk's class and no column of its product, changes nothing: its question, the desk's product by the old name, and the third's number", lambda: (bring(), L.ask('risk_bob', lone + live['handed'], '|' + mine(OVER), at), sees('risk_bob'), says())[1:], lambda r: alike(r[0], breaches(shown), False) and alike(r[1], shown, False) and alike(r[2], breaches(shown), False), copy=not real)
    morning('Thursday 3 December', WED2, WED2)
    S('9.52', 'products', 'P18 O3', 'the desk asks who still reads VALUE, before it takes it away', lambda: (has('readers', 'used_by', 'usage', 'lineage') or missing('lite cannot say who reads a product or a column of it: the desk must ask around'))(live['desk'], BOOK), lambda r: r)

    print("\n-- Thursday 3 December: 'the positions at 30 November, as we reported them on 1 December'", flush=True)
    L.reads(BOOK, 'fin_cat'); L.reads(WATCH, 'fin_cat'); stamp = told.isoformat(timespec='seconds'); T = lambda f: L.call(f, f"'{stamp}'::TIMESTAMP{'_NTZ' if WHERE == 'snowflake' else ''}")
    S('9.53', 'query', 'P6 P7 Q5', "the third person asks the desk's product as it stood at that hour, in Python", lambda: L.ask('fin_cat', live['desk'], f'|#P{{{p}desk::Book.positions_as_of(%{stamp})}}#->select(~[REGION, SYMBOL, QTY, CLOSE, VALUE])', DESK), reported)
    S('9.54', 'query', 'P6 Q5', '... in SQL', lambda: L.sql('fin_cat', f"SELECT region, symbol, qty, close, value FROM {T(BOOK + '.positions_as_of')}"), reported)
    S('9.55', 'query', 'P6 M9', "... and RISK's, as it stood then", lambda: L.sql('fin_cat', f"SELECT region, symbol, value, most FROM {T(WATCH + '.breaches_as_of')}"), breaches(reported), copy=not real)
    then = mine(f'''###Pure
Class <<temporal.processingtemporal>> desk::Then {{ region: String[1]; symbol: String[1]; qty: Integer[1]; close: Decimal[1]; value: Decimal[1]; }}
function desk::heldRows(): {ANY} {{ #I{{desk::Views.HELD}}# }}
###Mapping
Mapping desk::ThenMap ( *desk::Then: Relation {{ ~func desk::heldRows():Relation<Any>[1] region: REGION, symbol: SYMBOL, qty: QTY, close: CLOSE, value: VALUE }} )
''')
    known_ = ",\n  positions_known ('... as they were known at a time'): LH({known: DateTime[1]|desk::Then.all($known)->project(~[REGION: x|$x.region, SYMBOL: x|$x.symbol, QTY: x|$x.qty, CLOSE: x|$x.close, VALUE: x|$x.value])->withMapping(desk::ThenMap)})"
    written = feed + book(HELD + '->extend(~USD: x|$x.VALUE)', known_, tr) + public('USD') + then
    if not all(s[2] == 'PASS' for s in STEPS if s[0] in ('9.53', '9.54')):
        def by_hand(): dep('desk_deploy', written, DESK); L.reads(BOOK, 'fin_cat'); return L.sql('fin_cat', f"SELECT region, symbol, qty, close, value FROM {T(BOOK + '.positions_known')}")
        S('9.56', 'query', 'P6', '... by an access point that the desk writes for it: a class with a processing date, a mapping, and a function that takes the time', by_hand, reported, way=True)
    S('9.57', 'products', 'Q5 P2', "today's numbers are still today's", lambda: (sees('fin_cat'), says()), lambda r: alike(r[0], shown, False) and alike(r[1], breaches(shown), False), copy=not real)
    S('9.58', 'availability', 'A3 A5', f'on every other morning too lite told RISK whether it may start, and the third person which day the number is of ({len(mornings)} questions)', lambda: [f'{at}: {who} was told {got}, not {day}' for at, who, got, day in mornings if got != day], [], copy=not real)

def end():
    try: main()
    finally:
        if os.environ.get('KEEP') is None: L.drop()
        for f in FILES.glob(f'{WHERE}-*'): f.unlink()
        print(f'\n-- by theme, on {L.name}')
        for t in ('ingest', 'matviews', 'availability', 'products', 'query', 'rights'):
            of = [s for s in STEPS if THEMES.get(s[0]) == t]; c = collections.Counter('way' if 'way' in s[2] else 'wish' if 'wish' in s[2] else s[2] for s in of)
            print(f"   {t:13} {c['PASS']:2} pass, {c['FAIL']:2} fail" + (f", {c['BY A COPY']} only by a copy" if c['BY A COPY'] else '') + (f", {c['NOT HERE']} cannot be done here" if c['NOT HERE'] else '') + (': ' + ' '.join(s[0] for s in of if s[2] == 'FAIL') if c['FAIL'] else ''), flush=True)
if __name__ == '__main__': played(f's9.{WHERE}', end)
