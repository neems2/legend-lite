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
case("plain",PLAIN,Y)
case("never deployed",PLAIN,Y,deploy=())
case("no deployment names it",PLAIN,Y,dep="t::In")
case("its deployment names it, model changed since",PLAIN,Y,after=f"y: LH(|{T}->latest()->select(~[ID, QTY, TXT]))")
case("an access point added since",PLAIN,"|#P{t::Desk.z}#",after=PLAIN+f", z: LH(|{T}->latest()->select(~[ID]))")
case("filter changed since, same columns",PLAIN,Y,after=f"y: LH(|{T}->latest(){S}->filter(r|$r.QTY > 1))")
case("sorted by a hidden column",f"y: LH(|{T}->latest()->sort(~QTY->descending())->select(~[ID]))",Y,order=True)
case("sorted, then distinct",f"y: LH(|{T}->latest()->sort(~QTY->descending())->select(~[ID, QTY])->distinct())",Y,order=True)
case("sorted, then grouped",f"y: LH(|{T}->latest()->sort(~QTY->descending())->groupBy(~[ID], ~[S: r|$r.QTY : y|$y->sum()]))",Y)
case("sorted by a shown column",f"y: LH(|{T}->latest(){S}->sort(~QTY->descending()))",Y,order=True)
for ty,val in (("LatestDate[1]","%latest"),("StrictDate[1]","%2026-11-02"),("Date[1]","%2026-11-02"),("DateTime[1]","%2026-11-02T00:00:00"),("StrictTime[1]","%10:00:00"),("Float[*]","[1.0, 2.0]"),("Decimal[*]","[1.0d]"),("DateTime[*]","[%2026-11-02T00:00:00]"),("Boolean[*]","[true]"),("String[*]","['A']"),("Integer[2]","[1, 2]"),("String[1..3]","['A']"),("t::E[1]","t::E.A"),("Number[*]","[1, 2.0]")):
    case("takes a "+ty,f"y: LH({{p: {ty}|{T}->latest(){S}}})",f"|#P{{t::Desk.y({val})}}#")
case("latestdate used",f"y: LH({{p: LatestDate[1]|{T}->asOf($p){S}}})","|#P{t::Desk.y(%latest)}#")
F=f"function t::f(): {R} {{ {T}->latest() }}"
case("a function that says Relation<Any>, reworked",f"y: LH(|t::f()->filter(r|$r->eval(~QTY)->isNotEmpty()))",Y,fn=F)
case("a function that says Relation<Any>, straight",f"y: LH(|t::f())","|#P{t::Desk.y}#",fn=F)
case("a function that says Relation<Any>, limited",f"y: LH(|t::f()->limit(2))",Y,fn=F)
case("a let",f"y: LH({{|let a = 1; {T}->latest()->filter(r|$r.QTY > $a){S};}})",Y)
case("pivot",f"y: LH(|{T}->latest(){S}->pivot(~[ID], ~[N: r|$r.QTY : y|$y->sum()]))",Y)
case("a raise, toOne",f"y: LH(|{T}->latest()->extend(~N: r|$r.QTY->toOne() * 2)->select(~[ID, N]))",Y)
case("a raise, parse",f"y: LH(|{T}->latest()->filter(r|$r.ID == 'A')->extend(~N: r|$r.TXT->toOne()->parseInteger())->select(~[ID, N]))",Y)
case("a raise, match or cast",f"y: LH(|{T}->latest()->extend(~N: r|$r.TXT->toOne()->substring(0, 1))->select(~[ID, N]))",Y)
case("assert in it",f"y: LH(|{T}->latest()->extend(~N: r|if($r.QTY->toOne() > 100, |fail('no'), |1))->select(~[ID, N]))",Y)
case("toOne with message",f"y: LH(|{T}->latest()->extend(~N: r|$r.QTY->toOne('none') + 1)->select(~[ID, N]))",Y)
case("division by written zero",f"y: LH(|{T}->latest()->extend(~N: r|$r.QTY->toOne() / 2)->select(~[ID, N]))",Y)
case("today",f"y: LH(|{T}->latest()->extend(~N: r|today() > %2020-01-01)->select(~[ID, N]))",Y)
case("a time past the microsecond",f"y: LH(|{T}->latest()->filter(r|$r.AT > %2026-11-01T00:00:00.1234567){S})",Y)
case("two names in one but for case",PLAIN+f", Y: LH(|{T}->latest()->select(~[ID]))","|#P{t::Desk.y}#")
case("two columns in one but for case",f"y: LH(|{T}->latest()->select(~[ID, QTY])->extend(~qty: r|1))",Y)
case("a long name",f"{'y'*300}: LH(|{T}->latest(){S})",f"|#P{{t::Desk.{'y'*300}}}#")
case("TDS rows in it",f"y: LH(|#TDS\nID, V\nA, 1\n#)",Y)
case("random",f"y: LH(|{T}->latest()->extend(~N: r|generateGuid()->length())->select(~[ID, N]))",Y)
V=f"Ingest t::W datasetGroup=w [ V( |#P{{t::Desk.y}}# ) pk=[ ID ] writeMode=BatchMilestoned; ]"
case("a view over an own product",PLAIN,"|#I{t::W.V}#->latest()->select(~[ID, QTY])",ing=V,dep="t::In, t::W, t::Desk",refresh=("t::On","t::W"))
case("a view over a product no deployment names",PLAIN,"|#I{t::W.V}#->latest()->select(~[ID, QTY])",ing=V,dep="t::In, t::W",refresh=("t::On","t::W"))
TW="Deployment t::Two { deploys: [ t::W ]; history: t::Db; }"
case("a view over another deployment's product",PLAIN,"|#I{t::W.V}#->latest()->select(~[ID, QTY])",ing=V,more=TW,refresh=("t::Two","t::W"),deploy=("t::On","t::Two"),on="t::Two")
TW="Deployment t::Two { deploys: [ t::Desk ]; history: t::Db; }"
case("a product deployed beside its data's deployment, asked there",PLAIN,Y,dep="t::In",more=TW,deploy=("t::On","t::Two"),on="t::Two")
case("a product deployed beside its data's deployment, asked on the data's",PLAIN,Y,dep="t::In",more=TW,deploy=("t::On","t::Two"),on="t::On")
json.dump(out,open(Path(sys.argv[1])/"out4.json","w"),indent=0)
