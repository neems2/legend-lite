import json, sys, legend_lite as ll
from pathlib import Path
D=Path(sys.argv[1]); M=(D/"model2.pure").read_text().replace("#P{t::Desk.s23}#","#P{t::Desk.s0}#")
PJ="->project(~[id: x|$x.id, qty: x|$x.qty])"
def ask(m,q,on="t::On"):
    try: return sorted(json.dumps(list(x.values()) if isinstance(x,dict) else x,default=str) for x in ll.run_query(m,q,on))
    except Exception as e: return "REFUSED "+" ".join(str(e).split())[:520]
S="#P{t::Desk.s0}#"
D1="(($r.LAKE_FROM <= %2026-11-12T00:00:00) && ($r.LAKE_THRU > %2026-11-12T00:00:00))"
TR="#I{t::Trade.TRADE}#->latest()->select(~[ID, POS, DAY])->rename(~ID, ~T)"
END="%9999-12-31T23:59:59"
A={}
for i,k in (("22","fills every"),("25","appended")):
    A[k+" dated latest"]=f"|t::P.all(%latest){PJ}->withMapping(t::M{i})"
    A[k+" undated"]=f"|t::U.all(){PJ}->withMapping(t::NQ{i})"
    M=M.replace("function t::gu()",f"function t::gq{i}(): meta::pure::metamodel::relation::Relation<Any>[1] {{ #P{{t::Desk.s{i}}}# }}\nfunction t::gu()",1)+f"\nMapping t::NQ{i} ( *t::U: Relation {{ ~func t::gq{i}():Relation<Any>[1] id: ID, qty: QTY }} )"
json.dump({k:ask(M,q) for k,q in A.items()},open(D/"out8.json","w"))
