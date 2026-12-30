import json, sys, legend_lite as ll
from pathlib import Path
D=Path(sys.argv[1]); M=(D/"model2.pure").read_text().replace("#P{t::Desk.s23}#","#P{t::Desk.s0}#")
PJ="->project(~[id: x|$x.id, qty: x|$x.qty])"
def ask(m,q,on="t::On"):
    try: return sorted(json.dumps(list(x.values()) if isinstance(x,dict) else x,default=str) for x in ll.run_query(m,q,on))
    except Exception as e: return "REFUSED "+" ".join(str(e).split())[:520]
S="#P{t::Desk.s0}#"
D1="(($r.LAKE_FROM <= %2026-11-12T00:00:00) && ($r.LAKE_THRU > %2026-11-12T00:00:00))"
A={
 "table a day":f"|{S}->filter(r|{D1})->select(~[ID, QTY])",
 "table latest day":f"|{S}->filter(r|$r.LAKE_THRU == %9999-12-31T00:00:00)->select(~[ID, QTY])",
 "table range":f"|{S}->filter(r|($r.LAKE_FROM <= %2026-11-16T00:00:00) && ($r.LAKE_THRU > %2026-11-01T00:00:00))->select(~[ID, QTY])",
 "table every version":f"|{S}->select(~[ID, QTY])",
 "table own day":f"|#I{{t::Trade.TRADE}}#->latest()->select(~[ID, POS, DAY])->rename(~ID, ~T)->join({S}, JoinKind.LEFT, {{a, b|($a.POS == $b.ID) && ($b.LAKE_FROM <= $a.DAY) && ($b.LAKE_THRU > $a.DAY)}})->select(~[T, QTY])",
 "undated class, all":f"|t::U.all(){PJ}->withMapping(t::NU)",
 "undated class, a day":f"|t::U.all()->filter(x|($x.from <= %2026-11-12T00:00:00) && ($x.thru > %2026-11-12T00:00:00)){PJ}->withMapping(t::NU)",
 "undated class, latest day":f"|t::U.all()->filter(x|$x.thru == %9999-12-31T00:00:00){PJ}->withMapping(t::NU)",
 "undated class, day only":f"|t::U.all()->filter(x|($x.from <= %2026-11-12) && ($x.thru > %2026-11-12)){PJ}->withMapping(t::NU)",
}
out={k:ask(M,q) for k,q in A.items()}
# inside the same deployment and in another one
def model(extra_dp="",extra_ingest="",deps="",more=""):
    m=M
    if extra_dp: m=m.replace("###Relational",extra_dp+"\n###Relational",1)
    if extra_ingest: m=m.replace("Deployment t::On",extra_ingest+"\nDeployment t::On",1)
    if deps: m=m.replace("t::Desk2 ]","t::Desk2, "+deps+" ]")
    if more: m=m.replace("Deployment t::On",more+"\nDeployment t::On",1)
    return m
import shutil,duckdb
def step(name,m,q,on="t::On",dep=("t::On",),refresh=None):
    try:
        for d in dep: ll.deploy(m,d)
        if refresh: ll.refresh(m,*refresh)
    except Exception as e: out[name]="DEPLOY/REFRESH REFUSED "+" ".join(str(e).split())[:520]; return
    out[name]=ask(m,q,on)
def ap(body): return f"DataProduct t::Desk3 {{ accessPoints: [ its ('Its') [ y: LH(|{body}) ] ] }}"
CL=lambda e,mp="t::Np0": f"{e}->project(~[ID: x|$x.id, QTY: x|$x.qty])->withMapping({mp})"
for n,e in (("P now","t::P.all(%latest)"),("P past","t::P.all(%2026-12-02T10:00:00)"),("B day","t::B.all(%2026-11-12)"),("B latest","t::B.all(%latest)"),("X past","t::X.all(%2026-12-02T10:00:00, %2026-11-19)")):
    step("own product's class in an access point, "+n,model(ap(CL(e)),deps="t::Desk3"),"|#P{t::Desk3.y}#")
    step("own product's class in a materialized view, "+n,model(extra_ingest=f"Ingest t::W{n.replace(' ','')} datasetGroup=w{n.replace(' ','').lower()} [ V( |{CL(e)} ) pk=[ ID ] writeMode=BatchMilestoned; ]",deps="t::W"+n.replace(' ','')),f"|#I{{t::W{n.replace(' ','')}.V}}#->latest()->select(~[ID, QTY])",refresh=("t::On","t::W"+n.replace(' ','')))
two="Ingest t::Oth Snapshot<CSV(parseHeader=true, quoteCharacter='\"')> writeMode=BatchMilestoned datasetGroup=oth [ OTH( ID: Varchar(8)[1] ) pk=[ ID ]; ]\nDeployment t::Two { deploys: [ t::Oth%s ]; history: t::Db; }"
for n,e in (("P now","t::P.all(%latest)"),("P past","t::P.all(%2026-12-02T10:00:00)"),("B day","t::B.all(%2026-11-12)"),("B latest","t::B.all(%latest)"),("undated","t::U.all()")):
    mp="t::NU" if n=="undated" else "t::Np0"
    step("another deployment asks, "+n,model(more=two%""),f"|{e}{PJ}->withMapping({mp})",on="t::Two",dep=("t::On","t::Two"))
    step("another deployment's access point, "+n,model(ap(CL(e,mp)),more=two%", t::Desk3"),"|#P{t::Desk3.y}#",on="t::Two",dep=("t::On","t::Two"))
json.dump(out,open(D/"out3.json","w"),indent=0)
