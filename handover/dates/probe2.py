import json, sys, legend_lite as ll
from pathlib import Path
D=Path(sys.argv[1]); M=(D/"model.pure").read_text()
H="#I{t::Held.HELD}#"; R="meta::pure::metamodel::relation::Relation<Any>[1]"
DAYS="LAKE_FROM, LAKE_THRU"
SEL=f"->select(~[ID, QTY, {DAYS}])"
G="#I{t::Fill.FILL}#"
# mapping -> (the class's rows over the product, the same rows over the dataset, or None)
MAPS={
 "straight": ("#P{t::Desk.s0}#", H+"->latest()"+SEL),
 "over another access point": ("#P{t::Desk2.over}#", H+"->latest()->filter(r|$r.QTY > 10)"+SEL),
 "over another, drops its days": ("#P{t::Desk2.overdrop}#", H+"->latest()->select(~[ID, QTY])"),
 "a filter in the mapping's function": ("#P{t::Desk.s0}#->filter(r|$r.QTY > 10)", H+"->latest()->filter(r|$r.QTY > 10)"+SEL),
 "a date given to the access point": ("#P{t::Desk2.onday(%2026-11-12)}#", H+"->asOf(%2026-11-12)->select(~[ID, QTY])"),
 "product joined to a dataset": (f"#P{{t::Desk.s0}}#->join({G}->latest()->select(~[ID, QTY])->rename(~ID, ~I2)->rename(~QTY, ~Q2), JoinKind.LEFT, {{a, b|$a.ID == $b.I2}})->select(~[ID, QTY, {DAYS}])",
                                 H+f"->latest()->join({G}->latest()->select(~[ID, QTY])->rename(~ID, ~I2)->rename(~QTY, ~Q2), JoinKind.LEFT, {{a, b|$a.ID == $b.I2}})->select(~[ID, QTY, {DAYS}])"),
 "class access point, now": ("#P{t::Desk2.classnow}#", H+"->latest()->select(~[ID, QTY])"),
 "fills": ("#P{t::Desk.s19}#", G+"->latest()->select(~[ID, QTY])"),
}
fs=[];ms=[]
for i,(n,(p,d)) in enumerate(MAPS.items()):
    for w,t in (("p",p),("d",d)):
        fs.append(f"function t::g{w}{i}(): {R} {{ {t} }}")
        joins="".join(f"\n  t::T{k}: ModelJoin {{ {{{k.lower()}: t::{k}[1], t{k.lower()}: t::Trade1[1]|${k.lower()}.id == $t{k.lower()}.pos}} }}" for k in "PBX")
        ms.append(f"Mapping t::N{w}{i} ( "+" ".join(f"*t::{k}: Relation {{ ~func t::g{w}{i}():Relation<Any>[1] id: ID, qty: QTY }}" for k in "PBX")+" *t::Trade1: Relation { ~func t::trades():Relation<Any>[1] id: ID, pos: POS, day: DAY }"+joins+" )")
M=M.replace("###Relational", f"""DataProduct t::Desk2 {{ accessPoints: [ its ('Its') [
 over: LH(|#P{{t::Desk.s0}}#->filter(r|$r.QTY > 10)->select(~[ID, QTY, {DAYS}])),
 overdrop: LH(|#P{{t::Desk.s0}}#->select(~[ID, QTY])),
 onday: LH({{day: StrictDate[1]|{H}->asOf($day)->select(~[ID, QTY])}}),
 at: LH({{at: DateTime[1]|t::P.all($at)->project(~[ID: x|$x.id, QTY: x|$x.qty])->withMapping(t::Nd0)}}),
 atday: LH({{at: DateTime[1], day: StrictDate[1]|t::X.all($at, $day)->project(~[ID: x|$x.id, QTY: x|$x.qty])->withMapping(t::Nd0)}}),
 bday: LH({{day: StrictDate[1]|t::B.all($day)->project(~[ID: x|$x.id, QTY: x|$x.qty])->withMapping(t::Nd0)}}),
 classnow: LH(|t::X.all(%latest, %latest)->project(~[ID: x|$x.id, QTY: x|$x.qty])->withMapping(t::Nd0)) ] ] }}
###Relational""",1).replace("t::Views, t::Desk ]","t::Views, t::Desk, t::Desk2 ]").replace("###Mapping","\n".join(fs)+"\n###Mapping",1)+"\n"+"\n".join(ms)
M=M.replace("Class t::Trade1","Class t::U { id: String[0..1]; qty: Integer[0..1]; from: DateTime[0..1]; thru: DateTime[0..1]; }\nClass t::Trade1",1)+f"\nMapping t::NU ( *t::U: Relation {{ ~func t::gu():Relation<Any>[1] id: ID, qty: QTY, from: LAKE_FROM, thru: LAKE_THRU }} )"
M=M.replace("function t::trades()",f"function t::gu(): {R} {{ #P{{t::Desk.s23}}# }}\nfunction t::trades()",1)
(D/"model2.pure").write_text(M)
P="->project(~[id: x|$x.id, qty: x|$x.qty])"
def nav(e): return f"|t::Trade1.all()->project(~[id: x|$x.id, qty: x|{e}])@"
QS={
 "P now":f"|t::P.all(%latest){P}@", "P past":f"|t::P.all(%2026-12-02T10:00:00){P}@", "P now()":f"|t::P.all(now()){P}@",
 "B latest":f"|t::B.all(%latest){P}@","B day":f"|t::B.all(%2026-11-12){P}@","B today()":f"|t::B.all(today()){P}@","X latest day":f"|t::X.all(%latest, %2026-11-12){P}@","X now":f"|t::X.all(%latest, %latest){P}@",
 "X past":f"|t::X.all(%2026-12-02T10:00:00, %2026-11-19){P}@",
 "B range":f"|t::B.all(%2026-11-01, %2026-11-16){P}@","P range":f"|t::P.all(%2026-12-01T10:00:00, %2026-12-02T10:00:00){P}@",
 "B range2":f"|t::B.allVersionsInRange(%2026-11-01, %2026-11-16){P}@","P range2":f"|t::P.allVersionsInRange(%2026-12-01T10:00:00, %2026-12-02T10:00:00){P}@",
 "B allVersions":f"|t::B.allVersions(){P}@","P allVersions":f"|t::P.allVersions(){P}@","X allVersions":f"|t::X.allVersions(){P}@",
 "nav p latest":nav("$x.p(%latest).qty"),"nav p past":nav("$x.p(%2026-12-02T10:00:00).qty"),
 "nav b latest":nav("$x.b(%latest).qty"),"nav b day":nav("$x.b(%2026-11-12).qty"),"nav b its own day":nav("$x.b($x.day->toOne()).qty"),
 "nav x its own day":nav("$x.x(%latest, $x.day->toOne()).qty"),"nav x now":nav("$x.x(%latest, %latest).qty"),
 "nav pAllVersions":nav("$x.pAllVersions.qty"),"nav bAllVersions":nav("$x.bAllVersions.qty"),
 "nav filter b":"|t::Trade1.all()->filter(x|$x.b(%2026-11-12).qty > 5)->project(~[id: x|$x.id])@","nav exists":"|t::Trade1.all()->filter(x|$x.b(%2026-11-12)->isEmpty())->project(~[id: x|$x.id])@",
 "back B day":"|t::B.all(%2026-11-12)->project(~[id: x|$x.id, qty: x|$x.tb.id])@","back P now":"|t::P.all(%latest)->project(~[id: x|$x.id, qty: x|$x.tp.id])@",
 "B businessDate":"|t::B.all(%2026-11-12)->project(~[id: x|$x.id, d: x|$x.businessDate])@","P processingDate":"|t::P.all(%2026-12-02T10:00:00)->project(~[id: x|$x.id, d: x|$x.processingDate])@",
 "P processingDate latest":"|t::P.all(%latest)->project(~[id: x|$x.id, d: x|$x.processingDate])@",
 "B milestoning":"|t::B.all(%2026-11-12)->project(~[id: x|$x.id, d: x|$x.milestoning.from])@","P milestoning":"|t::P.all(%latest)->project(~[id: x|$x.id, d: x|$x.milestoning.in])@",
 "B graph":"|t::B.all(%2026-11-12)->graphFetch(#{t::B{id, qty}}#)->serialize(#{t::B{id, qty}}#)@","P graph now":"|t::P.all(%latest)->graphFetch(#{t::P{id, qty}}#)->serialize(#{t::P{id, qty}}#)@",
 "B let":"|let d = %2026-11-12; t::B.all($d)->project(~[id: x|$x.id, qty: x|$x.qty])@;",
 "P let":"|let d = %2026-12-02T10:00:00; t::P.all($d)->project(~[id: x|$x.id, qty: x|$x.qty])@;",
 "nav b range":nav("$x.bAllVersionsInRange(%2026-11-01, %2026-11-16).qty"),
 "B if-empty":"|t::B.all(%2026-11-12)->filter(x|$x.qty > 50)->project(~[id: x|$x.id])->size()@",
 "B sum":"|t::B.all(%2026-11-12)->project(~[id: x|$x.id, qty: x|$x.qty])->groupBy(~[], ~[s: r|$r.qty : y|$y->sum()])@",
}
ll.deploy(M,"t::On")
def ans(q):
    try:
        r=ll.run_query(M,q,"t::On"); return sorted(json.dumps(list(x.values()) if isinstance(x,dict) else x,default=str) for x in (r if isinstance(r,list) else [r]))
    except Exception as e: return "REFUSED "+" ".join(str(e).split())[:420]
out={}
for i,n in enumerate(MAPS):
    for k,q in QS.items():
        out[f"{n} | {k}"]=[ans(q.replace("@",f"->withMapping(t::Np{i})" if "serialize" not in q else f"->withMapping(t::Np{i})")),ans(q.replace("@",f"->withMapping(t::Nd{i})"))]
R2={"P#->latest()":"|#P{t::Desk.s0}#->latest()->select(~[ID, QTY])","P#->asOf(day)":"|#P{t::Desk.s0}#->asOf(%2026-11-12)->select(~[ID, QTY])","P#->asOf(latest)":"|#P{t::Desk.s0}#->asOf(%latest)->select(~[ID, QTY])",
 "P#->asOf(time)":"|#P{t::Desk.s0}#->asOf(%2026-12-02T10:00:00)->select(~[ID, QTY])",
 "alt onday 11-12":"|#P{t::Desk2.onday(%2026-11-12)}#","alt bday 11-12":"|#P{t::Desk2.bday(%2026-11-12)}#","alt at 12-02T10":"|#P{t::Desk2.at(%2026-12-02T10:00:00)}#","alt atday":"|#P{t::Desk2.atday(%2026-12-02T10:00:00, %2026-11-19)}#",
 "alt nav own day":"|#I{t::Trade.TRADE}#->latest()->select(~[ID, POS, DAY])->rename(~ID, ~T)->join(#P{t::Desk.s23}#, JoinKind.LEFT, {a, b|$a.POS == $b.ID && $b.LAKE_FROM <= $a.DAY && $b.LAKE_THRU > $a.DAY})->select(~[T, QTY])",
 "alt range":"|#P{t::Desk.s23}#->filter(r|$r.LAKE_FROM <= %2026-11-16 && $r.LAKE_THRU > %2026-11-01)->select(~[ID, QTY])",
 "P now undated":"|t::U.all()->project(~[id: x|$x.id, qty: x|$x.qty])->withMapping(t::NU)",
 "U a day":"|t::U.all()->filter(x|$x.from <= %2026-11-12T00:00:00 && $x.thru > %2026-11-12T00:00:00)->project(~[id: x|$x.id, qty: x|$x.qty])->withMapping(t::NU)",
 "own filter on days":"|#P{t::Desk.s23}#->filter(r|$r.LAKE_FROM <= %2026-11-12T00:00:00 && $r.LAKE_THRU > %2026-11-12T00:00:00)->select(~[ID, QTY])"}
out|={f"table | {k}":[ans(q),[]] for k,q in R2.items()}
json.dump({"out":out},open(D/"out2.json","w"),indent=0)
