"""What a class with dates over a data product answers on DuckDB: python probe.py <folder> ; the library is the environment's."""
import json, sys, duckdb, legend_lite as ll
from pathlib import Path
D = Path(sys.argv[1]); D.mkdir(exist_ok=True); F = (D / "t.duckdb").as_posix(); Path(F).unlink(missing_ok=True)
CSV = "CSV(parseHeader=true, quoteCharacter='\"')"
H, C, L, N = "#I{t::Held.HELD}#", "#I{t::Cost.COST}#", "#I{t::Fill.FILL}#", "#I{t::Log.NOTE}#"
DAYS = "LAKE_FROM, LAKE_THRU"
J = "->rename(~ID, ~I2)->rename(~QTY, ~Q2)"
JD = J + "->rename(~LAKE_FROM, ~F2)->rename(~LAKE_THRU, ~T2)"
ON = "{a, b|$a.ID == $b.I2}"
# name -> the query; <h>, <c>, <l>: the latest rows of what is held, of what it costs, of what was filled
S = {
 "shows its days": "<h>->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])",
 "drops its days": "<h>->select(~[ID, QTY])",
 "filter, shows": "<h>->filter(r|$r.QTY > 10)->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])",
 "filter, drops": "<h>->filter(r|$r.QTY > 10)->select(~[ID, QTY])",
 "worked out, shows": "<h>->extend(~N: r|$r.QTY->toOne() * 2)->select(~[ID, N, LAKE_FROM, LAKE_THRU])->rename(~N, ~QTY)",
 "worked out, drops": "<h>->extend(~N: r|$r.QTY->toOne() * 2)->select(~[ID, N])->rename(~N, ~QTY)",
 "sum by id": "<h>->groupBy(~[ID], ~[S: r|$r.QTY : y|$y->sum()])->rename(~S, ~QTY)",
 "count of all": "<h>->groupBy(~[], ~[QTY: r|$r.ID : y|$y->count()])->extend(~ID: r|'all')->select(~[ID, QTY])",
 "distinct ids": "<h>->select(~[ID])->distinct()->extend(~QTY: r|1)",
 "joined to costs, shows": f"<h>->select(~[ID, QTY, {DAYS}])->join(<c>->select(~[ID, QTY]){J}, JoinKind.INNER, {ON})->extend(~V: r|$r.QTY->toOne() * $r.Q2->toOne())->select(~[ID, V, {DAYS}])->rename(~V, ~QTY)",
 "joined to costs, drops": f"<h>->select(~[ID, QTY])->join(<c>->select(~[ID, QTY]){J}, JoinKind.INNER, {ON})->extend(~V: r|$r.QTY->toOne() * $r.Q2->toOne())->select(~[ID, V])->rename(~V, ~QTY)",
 "left joined to fills, shows": f"<h>->select(~[ID, QTY, {DAYS}])->join(<l>->select(~[ID, QTY]){J}, JoinKind.LEFT, {ON})->select(~[ID, Q2, {DAYS}])->rename(~Q2, ~QTY)",
 "fills joined to held": f"<l>->select(~[ID, QTY])->join(<h>->select(~[ID, QTY]){J}, JoinKind.INNER, {ON})->select(~[ID, Q2])->rename(~Q2, ~QTY)",
 "union of two, shows": f"<h>->select(~[ID, QTY, {DAYS}])->concatenate(<c>->select(~[ID, QTY, {DAYS}]))",
 "union of two, drops": "<h>->select(~[ID, QTY])->concatenate(<c>->select(~[ID, QTY]))",
 "largest two": f"<h>->sort([~QTY->descending(), ~ID->ascending()])->limit(2)->select(~[ID, QTY])",
 "rank by quantity": f"<h>->extend(over(~QTY->descending()), ~K: {{p, w, r|$p->rank($w, $r)}})->select(~[ID, K, {DAYS}])->rename(~K, ~QTY)",
 "before, by its days": f"<h>->extend(over(~ID, ~LAKE_FROM->ascending()), ~B: {{p, w, r|$p->lag($r).QTY}})->select(~[ID, B, {DAYS}])->rename(~B, ~QTY)",
 "asks the latest day": "<h!>->select(~[ID, QTY])",
 "fills": "<l>->select(~[ID, QTY])",
 "fills, sum": "<l>->groupBy(~[], ~[QTY: r|$r.QTY : y|$y->sum()])->extend(~ID: r|'all')->select(~[ID, QTY])",
 "fills, largest": "<l>->sort([~QTY->descending(), ~ID->ascending()])->limit(1)->select(~[ID, QTY])",
 "every version of the fills": "<l?>->select(~[ID, QTY])",
 "every version of what is held": f"<h?>->select(~[ID, QTY, {DAYS}])",
 "a kept view, latest": "<k>->select(~[ID, QTY])",
 "a kept view with days": f"<kh>->select(~[ID, QTY, {DAYS}])",
 "appended": "<n>->select(~[ID, QTY])",
}
READ = {"<h>": H + "->latest()", "<c>": C + "->latest()", "<l>": L + "->latest()", "<h!>": H + "->asOf(%latest)", "<h?>": H, "<l?>": L,
        "<k>": "#I{t::Views.KEPT}#->latest()", "<kh>": "#I{t::Views.KEPTDAYS}#->latest()", "<n>": N}
def put(text, by):
    for k in sorted(READ, key=len, reverse=True): text = text.replace(k, by(k))
    return text
names = list(S)
points = {f"s{i}": put(S[n], READ.__getitem__) for i, n in enumerate(names)}
R = "meta::pure::metamodel::relation::Relation<Any>[1]"
BM = "writeMode=BatchMilestonedBusinessTemporal businessTemporalField=AS_OF"
MODEL = f"""###Lakehouse
Ingest t::Held Delta<{CSV}> businessTemporalField=AS_OF deleteIndicator=DeleteIndicator(deleteField='GONE', deleteValues=['Y']) writeMode=BatchMilestonedBusinessTemporal datasetGroup=held [ HELD( ID: Varchar(8)[1], AS_OF: StrictDate[1], QTY: Int, GONE: Varchar(1) ) pk=[ ID ]; ]
Ingest t::Cost Delta<{CSV}> businessTemporalField=AS_OF writeMode=BatchMilestonedBusinessTemporal datasetGroup=cost [ COST( ID: Varchar(8)[1], AS_OF: StrictDate[1], QTY: Int ) pk=[ ID ]; ]
Ingest t::Fill Snapshot<{CSV}> writeMode=BatchMilestoned datasetGroup=fill [ FILL( ID: Varchar(8)[1], QTY: Int ) pk=[ ID ]; ]
Ingest t::Trade Snapshot<{CSV}> writeMode=BatchMilestoned datasetGroup=trade [ TRADE( ID: Varchar(8)[1], POS: Varchar(8), DAY: StrictDate ) pk=[ ID ]; ]
Ingest t::Log Delta<{CSV}> writeMode=AppendOnly datasetGroup=log [ NOTE( ID: Varchar(8), QTY: Int ); ]
Ingest t::Views datasetGroup=views [ KEPT( |{L}->latest()->select(~[ID, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned;
  KEPTDAYS( |{H}->latest()->select(~[ID, QTY, {DAYS}])->rename(~LAKE_FROM, ~SINCE)->rename(~LAKE_THRU, ~UNTIL)->select(~[ID, QTY, SINCE, UNTIL])->rename(~SINCE, ~F)->rename(~UNTIL, ~T) ) pk=[ ID, F ] writeMode=BatchMilestoned; ]
Deployment t::On {{ deploys: [ t::Held, t::Cost, t::Fill, t::Trade, t::Log, t::Views, t::Desk ]; history: t::Db; }}
###DataProduct
DataProduct t::Desk {{ accessPoints: [ its ('Its') [
POINTS ] ] }}
###Relational
Database t::DB ( )
###Connection
RelationalDatabaseConnection t::Db {{ store: t::DB; type: DuckDB; specification: DuckDB {{ path: '{F}'; }}; auth: Test; }}
###Pure
Class <<temporal.processingtemporal>> t::P {{ id: String[0..1]; qty: Integer[0..1]; }}
Class <<temporal.businesstemporal>> t::B {{ id: String[0..1]; qty: Integer[0..1]; }}
Class <<temporal.bitemporal>> t::X {{ id: String[0..1]; qty: Integer[0..1]; }}
Class t::Trade1 {{ id: String[1]; pos: String[0..1]; day: StrictDate[0..1]; }}
Association t::TP {{ p: t::P[0..1]; tp: t::Trade1[*]; }}
Association t::TB {{ b: t::B[0..1]; tb: t::Trade1[*]; }}
Association t::TX {{ x: t::X[0..1]; tx: t::Trade1[*]; }}
function t::trades(): {R} {{ #I{{t::Trade.TRADE}}#->latest() }}
FUNCTIONS
###Mapping
MAPPINGS"""
MODEL = MODEL.replace("KEPTDAYS( |" + H + f"->latest()->select(~[ID, QTY, {DAYS}])->rename(~LAKE_FROM, ~SINCE)->rename(~LAKE_THRU, ~UNTIL)->select(~[ID, QTY, SINCE, UNTIL])->rename(~SINCE, ~F)->rename(~UNTIL, ~T) ) pk=[ ID, F ] writeMode=BatchMilestoned;", "")
del S["a kept view with days"]; names.remove("a kept view with days")
points = {f"s{i}": put(S[n], READ.__getitem__) for i, n in enumerate(names)}
fs, ms = [], []
for i in range(len(names)):
    fs.append(f"function t::f{i}(): {R} {{ #P{{t::Desk.s{i}}}# }}")
    joins = "".join(f"\n  t::T{k}: ModelJoin {{ {{{k.lower()}: t::{k}[1], t{k.lower()}: t::Trade1[1]|${k.lower()}.id == $t{k.lower()}.pos}} }}" for k in "PBX")
    ms.append(f"Mapping t::M{i} ( " + " ".join(f"*t::{k}: Relation {{ ~func t::f{i}():Relation<Any>[1] id: ID, qty: QTY }}" for k in "PBX")
              + " *t::Trade1: Relation { ~func t::trades():Relation<Any>[1] id: ID, pos: POS, day: DAY }" + (joins if i == 0 else "") + " )")
MODEL = MODEL.replace("POINTS", ",\n".join(f"{k}: LH(|{v})" for k, v in points.items())).replace("FUNCTIONS", "\n".join(fs)).replace("MAPPINGS", "\n".join(ms))
(D / "model.pure").write_text(MODEL)
ON_ = "t::On"
ll.deploy(MODEL, ON_)
LOADS = [
 ("Held", "HELD", "ID,AS_OF,QTY,GONE\nAAA,2026-11-01,100,N\nBBB,2026-11-01,11,N\nCCC,2026-11-01,7,N\n"),
 ("Cost", "COST", "ID,AS_OF,QTY\nAAA,2026-11-01,10\nBBB,2026-11-05,5\n"),
 ("Fill", "FILL", "ID,QTY\nAAA,8\nBBB,3\n"), ("Log", "NOTE", "ID,QTY\nn1,1\n"), ("Trade", "TRADE", "ID,POS,DAY\nx1,AAA,2026-11-02\nx2,AAA,2026-11-20\nx3,CCC,2026-11-20\n"), None,
 ("Held", "HELD", "ID,AS_OF,QTY,GONE\nAAA,2026-11-15,120,N\nCCC,2026-11-10,,Y\n"), ("Cost", "COST", "ID,AS_OF,QTY\nAAA,2026-11-20,12\n"),
 ("Fill", "FILL", "ID,QTY\nAAA,9\nDDD,4\n"), ("Log", "NOTE", "ID,QTY\nn2,2\n"), None,
 ("Held", "HELD", "ID,AS_OF,QTY,GONE\nAAA,2026-11-15,125,N\nBBB,2026-11-18,60,N\n"), ("Cost", "COST", "ID,AS_OF,QTY\nBBB,2026-11-01,6\n"),
 ("Fill", "FILL", "ID,QTY\nAAA,9\nDDD,5\n"), ("Log", "NOTE", "ID,QTY\nn3,3\n"), None]
def rows(q, m=None, on=ON_):
    return [list(r.values()) for r in ll.run_query(m or MODEL, q, on)]
known, n, k = {}, 0, 0
for l in LOADS:
    if l:
        n += 1; p = D / f"l{n}.csv"; p.write_text(l[2]); ll.load(MODEL, ON_, f"t::{l[0]}", {l[1]: p}); continue
    ll.refresh(MODEL, ON_, "t::Views"); k += 1
    with duckdb.connect(F) as c:
        for (s, t) in c.execute("select table_schema, table_name from information_schema.tables where table_name like '%batch_metadata%'").fetchall():
            c.execute(f'update "{s}"."{t}" set batch_end_ts_utc = TIMESTAMP \'2026-12-0{k} 09:00:00\' where batch_end_ts_utc > TIMESTAMP \'2026-12-09 00:00:00\' ')
    known[k] = {r: [[str(v) if v is not None and not isinstance(v, (int, str)) else v for v in row] for row in rows(f"|{q}->latest()->select(~[ID, QTY{', ' + DAYS if d else ''}])")] for r, q, d in (("h", H, 1), ("c", C, 1), ("l", L, 0))} | {"k": rows("|#I{t::Views.KEPT}#->latest()->select(~[ID, QTY])"), "n": rows(f"|{N}->select(~[ID, QTY])")}
def tds(rs, days):
    head = "#TDS\nID:String[0..1], QTY:Integer[0..1]" + (", LAKE_FROM:DateTime[0..1], LAKE_THRU:DateTime[0..1]" if days else "")
    return head + "".join("\n" + ", ".join("" if v is None else str(v).replace(" ", "T")[:19] if i > 1 else str(v) for i, v in enumerate(r)) for r in rs) + "\n#"
K = {"%latest": 3, "%2026-12-02": 1, "%2026-12-02T10:00:00": 2, "%2026-11-01": 0, "%2026-12-03T10:00:00": 3}
T = ["%latest", "%2026-11-12", "%2026-11-15", "%2026-11-19", "%2026-10-01"]
def then(kind, at, day):
    """The rows of each read, known at ``at``, and true on ``day`` where the class asks for one."""
    ks = known.get(K[at], {"h": [], "c": [], "l": [], "k": [], "n": []})
    def on(rs, d): return [r for r in rs if (str(r[3]).startswith("9999") if d == "%latest" else str(r[2])[:10] <= d[1:11] < str(r[3])[:10])]
    def by(x):
        key = x.strip("<>!?"); rs = ks.get(key, [])
        if key in "hc":
            if day is not None: rs = on(rs, day)
            elif x == "<h!>": rs = on(rs, "%latest")
            return tds(rs, True)
        return tds(rs, False)
    return by
Q = [(f"t::P.all({a})", ("P", a, None)) for a in K] + [(f"t::B.all({d})", ("B", "%latest", d)) for d in T] + [(f"t::X.all({a}, {d})", ("X", a, d)) for a in ("%latest", "%2026-12-02", "%2026-12-02T10:00:00") for d in T[:4]]
def answer(f):
    try: return sorted(json.dumps(r, default=str) for r in f())
    except Exception as e: return "REFUSED " + " ".join(str(e).split())[:420]
out = {}
for i, n in enumerate(names):
    for q, how in Q:
        a = answer(lambda: rows(f"|{q}->project(~[id: x|$x.id, qty: x|$x.qty])->withMapping(t::M{i})"))
        o = answer(lambda: rows("|" + put(S[n], then(*how)) + "->select(~[ID, QTY])"))
        out[f"{n} | {q}"] = [a, o]
json.dump({"out": out, "known": known, "points": {n: points[f's{i}'] for i, n in enumerate(names)}}, open(D / "out.json", "w"), default=str, indent=0)
print(len(out), "asked")
