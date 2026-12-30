import json,sys,legend_lite as ll
from pathlib import Path
D=Path(sys.argv[1]);M=(D/"model.pure").read_text()
R="meta::pure::metamodel::relation::Relation<Any>[1]"
M=M.replace("function t::trades()",f"""Class t::U {{ id: String[0..1]; qty: Integer[0..1]; }}
Class t::BSub extends t::B {{ more: Integer[0..1]; }}
function t::h1(): meta::pure::metamodel::relation::Relation<(ID:String[1], QTY:Integer[0..1])>[1] {{ t::h3() }}
function t::h3(): meta::pure::metamodel::relation::Relation<(ID:String[1], QTY:Integer[0..1])>[1] {{ #P{{t::Desk.s1}}# }}
function t::h2(): {R} {{ #P{{t::Desk.s0}}# }}
function t::hc(): {R} {{ #P{{t::Desk.s13}}# }}
function t::trades()""",1)
F="~func t::{0}():"+'Relation<Any>[1]'+" id: ID, qty: QTY"
def rel(c,f,i=""): return f"*t::{c}{i}: Relation {{ {F.format(f)} }}"
M+="\nMapping t::A0 ( "+" ".join(rel(k,"h1") for k in "PBX")+" )"
M+="\nMapping t::A1 ( "+rel("U","h2")+" "+" ".join(f"*t::{k}: Pure {{ ~src t::U id: $src.id, qty: $src.qty }}" for k in "PBX")+" )"
M+="\nMapping t::A2 ( "+rel("B","h2")+" *t::P: Pure { ~src t::B id: $src.id, qty: $src.qty } )"
M+="\nMapping t::A3 ( "+" ".join(f"*t::{k}: Operation {{ meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_({k}1, {k}2) }} t::{k}[{k}1]: Relation {{ {F.format('h2')} }} t::{k}[{k}2]: Relation {{ {F.format('hc')} }}" for k in "PBX")+" )"
M+="\nMapping t::A4 ( *t::BSub: Relation { ~func t::h2():Relation<Any>[1] id: ID, qty: QTY } )"
M+="\nMapping t::A5 ( include mapping t::A0 )"
out={}
for a in range(6):
  for c,ds in (("P",("%latest","%2026-12-02T10:00:00")),("B",("%latest","%2026-11-12")),("X",("%latest, %latest","%2026-12-02T10:00:00, %2026-11-19")),("BSub",("%latest","%2026-11-12"))):
    for d in ds:
        q=f"|t::{c}.all({d})->project(~[id: x|$x.id, qty: x|$x.qty])->withMapping(t::A{a})"
        try: out[f"A{a} {c}({d})"]=sorted(map(str,(list(r.values()) for r in ll.run_query(M,q,"t::On"))))
        except Exception as e: out[f"A{a} {c}({d})"]="REFUSED "+" ".join(str(e).split())[:300]
json.dump(out,open(D/"out11.json","w"))
