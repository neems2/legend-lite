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
S="->select(~[ID, QTY])"; PLAIN=f"y: LH(|{T}->latest(){S})"; Y="|#P{t::Desk.y}#"
V=f"Ingest t::W datasetGroup=w [ V( |#P{{t::Desk.y}}# ) pk=[ ID ] writeMode=BatchMilestoned; ]"
TW="Deployment t::Two { deploys: [ t::Desk ]; history: t::Db; }"
VQ="|#I{t::W.V}#->latest()->select(~[ID, QTY])"
case("view, product in another deployment",PLAIN,VQ,ing=V,more=TW,dep="t::In, t::W",refresh=("t::On","t::W"),deploy=("t::On","t::Two"))
case("view, product in both",PLAIN,VQ,ing=V,more=TW,dep="t::In, t::W, t::Desk",refresh=("t::On","t::W"),deploy=("t::On",))
OWN="###DataProduct\nDataProduct t::Own { accessPoints: [ its ('Its') [ o: LH(|#P{t::Desk.y}#->filter(r|$r.QTY > 1)) ] ] }\n###Pure"
import re
_m=model
def model(*a,**k): return _m(*a,**k).replace("###Pure",OWN,1)
O="|#P{t::Own.o}#"
case("own point over a product of nobody",PLAIN,O,dep="t::In, t::Own")
case("own point over another's",PLAIN,O,dep="t::In, t::Own",more=TW,deploy=("t::Two","t::On"))
case("own point, both named",PLAIN,O,dep="t::In, t::Own, t::Desk")
case("nobody deploys own either",PLAIN,O,dep="t::In")
case("pivot values written",f"y: LH(|{T}->latest(){S}->pivot(~ID, ['A', 'B'], ~N: r|$r.QTY : y|$y->sum()))",Y)
F=f"function t::f(): {R} {{ {T}->latest() }}"
case("Any straight","y: LH(|t::f())",Y,fn=F)
case("a different name","y: LH(|"+T+"->latest()"+S+"->extend(~qty2: r|1))",Y)
case("timestamps as text",f"y: LH({{p: String[*]|{T}->latest()->filter(r|$r.AT->toOne()->toString()->in($p)){S}}})","|#P{t::Desk.y(['2026-11-02T00:00:00+0000'])}#")
json.dump(out,open(Path(sys.argv[1])/"out7.json","w"),indent=0)
