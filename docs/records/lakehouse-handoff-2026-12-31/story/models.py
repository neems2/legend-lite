"""The three teams' models, each a text of its own, as each would keep in its own repository."""
import os
PORT = int(os.environ.get('STORY_PG_PORT', '15499'))
CSV = "<CSV(parseHeader=true, quoteCharacter='\"')>"
def connection(name, store, db): return f'''###Connection
RelationalDatabaseConnection {name}
{{ store: {store}; type: Postgres; specification: Static {{ name: '{db}'; host: '127.0.0.1'; port: {PORT}; }}; auth: Test; }}
'''
DESK_INGESTS = f'''###Lakehouse
Ingest desk::Trades Delta{CSV} deleteIndicator=DeleteIndicator(deleteField='GONE', deleteValues=['Y']) writeMode=BatchMilestoned datasetGroup=desk
[ TRADE( ID: BigInt[1], DAY: StrictDate[1], REGION: Varchar(8)[1], SYMBOL: Varchar(12)[1], TRADER: Varchar(20), QTY: BigInt[1], PX: Decimal(18,4)[1] ) pk=[ ID ]; ]
Ingest desk::Prices Delta{CSV} writeMode=BatchMilestoned datasetGroup=desk
[ PRICE( DAY: StrictDate[1], SYMBOL: Varchar(12)[1], CLOSE: Decimal(18,4)[1] ) pk=[ DAY, SYMBOL ]; ]
Ingest desk::Views datasetGroup=desk autoTrigger=true
[
  DAILY( |#I{{desk::Trades.TRADE}}#->latest()->groupBy(~[DAY, REGION, SYMBOL], ~[QTY: x|$x.QTY : y|$y->sum()]) ) pk=[ DAY, REGION, SYMBOL ] writeMode=BatchMilestoned;
]
'''
LAST = "#I{desk::Prices.PRICE}#->latest()->select(~[DAY, SYMBOL, CLOSE])->extend(over(~SYMBOL, [~DAY->descending()]), ~N: {p, w, r|$p->rowNumber($r)})->filter(x|$x.N == 1)->select(~[SYMBOL, CLOSE])->rename(~SYMBOL, ~S)"
POSITIONS = "#I{desk::Views.DAILY}#->latest()->groupBy(~[REGION, SYMBOL], ~[QTY: x|$x.QTY : y|$y->sum()])->join(" + LAST + ", JoinKind.LEFT, {a, b|$a.SYMBOL == $b.S})->extend(~VALUE: x|$x.QTY->toOne() * $x.CLOSE->toOne())->select(~[REGION, SYMBOL, QTY, CLOSE, VALUE])"
TRADES = "#I{desk::Trades.TRADE}#->latest()->select(~[ID, DAY, REGION, SYMBOL, TRADER, QTY, PX])"
ON_DAY = "#I{desk::Views.DAILY}#->latest()->filter(x|$x.DAY <= $day)->groupBy(~[REGION, SYMBOL], ~[QTY: x|$x.QTY : y|$y->sum()])"
def points(**more):
    its = {'positions': ("What is held of each symbol in each region now, valued at its last close, in dollars", f'|{POSITIONS}'),
           'trades': ('Every trade as it stands now', f'|{TRADES}'),
           'positions_on': ('What was held at the end of a day, as known now', f'{{day: StrictDate[1]|{ON_DAY}}}'), **more}
    quoted = lambda d: d.replace("'", "\\'"); return ',\n    '.join(f"{n} ('{quoted(d)}'): LH({f})" for n, (d, f) in its.items() if f)
def product(**more): return f'''###DataProduct
DataProduct desk::Book
{{
  title: 'The desk''s book'
  accessPoints: [ all ('Trades and positions') [
    {points(**more)}
  ] ]
}}
'''.replace("desk''s", 'desk')
def desk(db, ingests=DESK_INGESTS, product_=None, extra=''):
    return ingests + 'Deployment desk::Live { deploys: [ desk::Trades, desk::Prices, desk::Views, desk::Book ]; history: desk::Pg keep [ appended: all, milestoned: versions ]; }\n' \
        + (product_ or product()) + '###Relational\nDatabase desk::DB ( )\n' + connection('desk::Pg', 'desk::DB', db) + extra
RISK_INGEST = f'''###Lakehouse
Ingest risk::Limits Snapshot{CSV} writeMode=BatchMilestoned datasetGroup=risk
[ LIMIT( REGION: Varchar(8)[1], SYMBOL: Varchar(12)[1], MOST: Decimal(18,2)[1] ) pk=[ REGION, SYMBOL ]; ]
'''
KNOWN = '''###Pure
Class <<temporal.processingtemporal>> desk::Flow { day: StrictDate[1]; region: String[1]; symbol: String[1]; qty: Integer[1]; }
Class <<temporal.processingtemporal>> desk::Trade { id: Integer[1]; day: StrictDate[1]; region: String[1]; symbol: String[1]; qty: Integer[1]; px: Decimal[1]; }
Class <<temporal.processingtemporal>> desk::Close { day: StrictDate[1]; symbol: String[1]; close: Decimal[1]; }
function desk::flows(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{desk::Views.DAILY}# }
function desk::tradeRows(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{desk::Trades.TRADE}# }
function desk::closeRows(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{desk::Prices.PRICE}# }
###Mapping
Mapping desk::Known
(
  *desk::Flow: Relation { ~func desk::flows():Relation<Any>[1] day: DAY, region: REGION, symbol: SYMBOL, qty: QTY }
  *desk::Trade: Relation { ~func desk::tradeRows():Relation<Any>[1] id: ID, day: DAY, region: REGION, symbol: SYMBOL, qty: QTY, px: PX }
  *desk::Close: Relation { ~func desk::closeRows():Relation<Any>[1] day: DAY, symbol: SYMBOL, close: CLOSE }
)
'''
QTY_KNOWN = 'desk::Flow.all($known)->filter(x|$x.day <= $day)->project(~[REGION: x|$x.region, SYMBOL: x|$x.symbol, QTY: x|$x.qty])->groupBy(~[REGION, SYMBOL], ~[QTY: x|$x.QTY : y|$y->sum()])'
CLOSE_KNOWN = 'desk::Close.all($known)->filter(x|$x.day <= $day)->project(~[DAY: x|$x.day, S: x|$x.symbol, CLOSE: x|$x.close])->extend(over(~S, [~DAY->descending()]), ~N: {p, w, r|$p->rowNumber($r)})->filter(x|$x.N == 1)->select(~[S, CLOSE])'
AS_KNOWN = dict(
    positions_known=('What was held at the end of a day, as it was known at a time', '{day: StrictDate[1], known: DateTime[1]|' + QTY_KNOWN + '->withMapping(desk::Known)}'),
    values_known=('... valued at the last close of that day, as it was known then', '{day: StrictDate[1], known: DateTime[1]|' + QTY_KNOWN + '->join(' + CLOSE_KNOWN + ', JoinKind.LEFT, {a, b|$a.SYMBOL == $b.S})->extend(~VALUE: x|$x.QTY->toOne() * $x.CLOSE->toOne())->select(~[REGION, SYMBOL, QTY, CLOSE, VALUE])->withMapping(desk::Known)}'),
    trades_known=('Every trade as it was known at a time', '{known: DateTime[1]|desk::Trade.all($known)->project(~[ID: x|$x.id, DAY: x|$x.day, REGION: x|$x.region, SYMBOL: x|$x.symbol, QTY: x|$x.qty, PX: x|$x.px])->withMapping(desk::Known)}'))
