import json,sys,legend_lite as ll
from pathlib import Path
D=Path(sys.argv[1]);M=(D/"model.pure").read_text()
M=M.replace("function t::trades()","function t::kv(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{t::Views.KEPT}#->latest() }\nfunction t::trades()",1)+"\nMapping t::KV ( *t::P: Relation { ~func t::kv():Relation<Any>[1] id: ID, qty: QTY } )"
for q in ("|t::P.all(%latest)","|t::P.all(%2026-12-02T10:00:00)"):
    try: print(sys.argv[1],q,[list(r.values()) for r in ll.run_query(M,q+"->project(~[id: x|$x.id, qty: x|$x.qty])->withMapping(t::KV)","t::On")])
    except Exception as e: print(sys.argv[1],q,str(e)[:300])
