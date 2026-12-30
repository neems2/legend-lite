import json, sys, legend_lite as ll
from pathlib import Path
D=Path(sys.argv[1])/"p4"; D.mkdir(exist_ok=True)
R="meta::pure::metamodel::relation::Relation<Any>[1]"
T="#I{t::In.T}#"
def model(f,dp,dep="t::In, t::Desk",fn="",more="",ing=""):
    return f"""###Lakehouse
Ingest t::In Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned datasetGroup=g [ T( ID: Varchar(8)[1], QTY: Int, TXT: Varchar(20), AT: Timestamp ) pk=[ ID ]; ]
{ing}
Deployment t::On {{ deploys: [ {dep} ]; history: t::Db; }}
{more}
###DataProduct
DataProduct t::Desk {{ accessPoints: [ its ('Its') [ {dp} ] ] }}
###Relational
Database t::DB ( )
###Connection
RelationalDatabaseConnection t::Db {{ store: t::DB; type: DuckDB; specification: DuckDB {{ path: '{f}'; }}; auth: Test; }}
###Pure
Enum t::E {{ A, B }}
{fn}"""
n=0; out={}
CSV="ID,QTY,TXT,AT\nA,1,5,2026-11-01T00:00:00\nB,3,x,2026-11-02T00:00:00\nC,2,7,2026-11-03T00:00:00\n"
def case(name,dp,q,deploy=("t::On",),on="t::On",order=False,after=None,refresh=None,**k):
    global n; n+=1
    f=(D/f"d{n}.duckdb"); f.unlink(missing_ok=True); m=model(f.as_posix(),dp,**k); note=[]
    p=D/"t.csv"; p.write_text(CSV)
    def do(w,g):
        try: g()
        except Exception as e: note.append(w+" REFUSED "+" ".join(str(e).split())[:420])
    for d in deploy: do("deploy "+d,lambda: ll.deploy(m,d))
    do("load",lambda: ll.load(m,"t::On","t::In",{"T":p}))
    if refresh: do("refresh",lambda: ll.refresh(m,*refresh))
    if after: m=model(f.as_posix(),after,**k)
    def ask():
        r=[json.dumps(list(x.values()),default=str) for x in ll.run_query(m,q,on)]
        note.append("ROWS "+str(r if order else sorted(r)))
    do("ask",ask); out[name]=note
S="->select(~[ID, QTY])"; PLAIN=f"y: LH(|{T}->latest(){S})"; Y="|#P{t::Desk.y}#"
SH={"sorted by a hidden column":f"y: LH(|{T}->latest()->sort(~QTY->descending())->select(~[ID]))",
"pivot of whatever values it meets":f"y: LH(|{T}->latest(){S}->pivot(~[ID], ~[N: r|$r.QTY : y|$y->sum()]))",
"two columns but for case":f"y: LH(|{T}->latest(){S}->extend(~qty: r|1))",
"two points but for case":PLAIN+f", Y: LH(|{T}->latest()->select(~[ID]))",
"a function of Any reworked":"y: LH(|t::f()->limit(2))","another engine's":f"y: LH(Deephaven, |{T}->latest(){S})",
"a raise over a written value":f"y: LH(|{T}->latest()->extend(~N: r|$r.TXT->toOne()->cast(@String)->parseInteger() + 'q'->length())->select(~[ID, N]))"}
F=f"function t::f(): {R} {{ {T}->latest() }}"
for k,dp in SH.items(): case("nobody names it: "+k,dp,Y,dep="t::In",fn=F); case("named: "+k,dp,Y,fn=F)
for ty,val in (("LatestDate[1]","%latest"),("StrictTime[1]","%10:00:00"),("Float[*]","[1.0, 2.0]"),("Decimal[*]","[1.0d]"),("Number[*]","[1, 2.0]"),("DateTime[*]","[%2026-11-02T00:00:00]"),("Boolean[*]","[true]"),("Integer[2]","[1, 2]"),("String[1..3]","['A']"),("Any[1]","1")):
    case("nobody names it: takes a "+ty,f"y: LH({{p: {ty}|{T}->latest(){S}}})",f"|#P{{t::Desk.y({val})}}#",dep="t::In")
case("shown instead",f"y: LH(|{T}->latest()->sort(~QTY->descending())->select(~[ID, QTY]))",Y,order=True)
case("sorted by the asker",f"y: LH(|{T}->latest(){S})","|#P{t::Desk.y}#->sort(~QTY->descending())->select(~[ID])",order=True)
case("pivot values written",f"y: LH(|{T}->latest(){S}->pivot(~[ID], ['A', 'B'], ~[N: r|$r.QTY : y|$y->sum()]))",Y)
case("function says its columns","y: LH(|t::f()->limit(2))",Y,fn=f"function t::f(): meta::pure::metamodel::relation::Relation<(ID:String[1], QTY:Integer[0..1])>[1] {{ {T}->latest(){S} }}")
json.dump(out,open(Path(sys.argv[1])/"out6.json","w"),indent=0)
