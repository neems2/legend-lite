"""A class with no dates over a table that keeps history: which rows does each way of reading it give? On a new DuckDB file, in seconds.

    PACKAGE=<a folder that holds legend_lite> python plain-class.py <an empty folder>

The Python is the story's (story/play.sh makes it at /tmp/legend-lite-story/venv). Two loads: trade 1 is 10 and then 15, trade 2 stays 5."""
import os, pathlib, sys
sys.path.insert(0, os.environ['PACKAGE'])
import legend_lite as ll
W = pathlib.Path(sys.argv[1]); W.mkdir(parents=True, exist_ok=True)
BODY = '|t::Plain.all()->project(~[ID: x|$x.id, QTY: x|$x.qty])->withMapping(t::M)'
MODEL = f'''###Lakehouse
Ingest t::Trades Delta<CSV(parseHeader=true)> writeMode=BatchMilestoned datasetGroup=t
[ TRADE( ID: BigInt[1], SYMBOL: Varchar(12)[1], QTY: BigInt[1] ) pk=[ ID ]; ]
Ingest t::Views datasetGroup=t autoTrigger=true [ KEPT( {BODY} ) pk=[ ID ] writeMode=BatchMilestoned; ]
Deployment t::Live {{ deploys: [ t::Trades, t::Views, t::Book ]; history: t::Duck keep [ appended: all, milestoned: versions ]; }}
###DataProduct
DataProduct t::Book
{{
  title: 'x'
  accessPoints: [ all ('all') [ plain ('over the class'): LH({BODY}) ] ]
}}
###Relational
Database t::DB ( )
###Connection
RelationalDatabaseConnection t::Duck {{ store: t::DB; type: DuckDB; specification: DuckDB {{ path: '{W / "plain.duckdb"}'; }}; auth: Test; }}
###Pure
Class t::Plain {{ id: Integer[1]; qty: Integer[1]; }}
function t::rows(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #I{{t::Trades.TRADE}}# }}
###Mapping
Mapping t::M ( *t::Plain: Relation {{ ~func t::rows():Relation<Any>[1] id: ID, qty: QTY }} )
'''
def rows(text): return sorted(tuple(x.values()) for x in ll.run_query(MODEL, '|' + text, 't::Live'))
ll.deploy(MODEL, 't::Live')
for n, lines in enumerate(('1,IBM,10\n2,AAPL,5\n', '1,IBM,15\n')):
    f = W / f'day{n}.csv'; f.write_text('ID,SYMBOL,QTY\n' + lines); ll.load(MODEL, 't::Live', 't::Trades', {'TRADE': str(f)})
print('the current rows are [(1, 15), (2, 5)]')
print('a query of the class            ', rows(BODY[1:]))
print('a data product over the class   ', rows('#P{t::Book.plain}#'))
print('a kept view over the class      ', rows('#I{t::Views.KEPT}#->latest()->select(~[ID, QTY])'))
