"""
The nested-JSON shapes (scripts/corpus/nested.py) over ordinary tables: the same records as three tables, and the same
model-to-model mappings over a relational one, by a ModelChainConnection. What an engine answers here is what its shared
code does with a shape, apart from JSON.

  python3 generate.py <folder>     writes <folder>/slice.pure, and s0.args and s1.args for the testable runner
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[5] / "scripts" / "corpus"))
import nested as n

OUT = Path(sys.argv[1]).resolve()
G,F,P=[],[],[]; fk=0; pk=0
def firm(f,own,kind):
    global fk,pk
    fk+=1; me=fk; F.append((me,own if kind=='list' else '',f.get('name') or '',f['code'],f['city']))
    for p in f.get('staff') or []:
        pk+=1; P.append((pk,me,p['who'] or '', '' if p['age'] is None else p['age']))
    return me
for i,g in enumerate(n.RECORDS,1):
    m=firm(g['main'],i,'main') if g.get('main') else ''
    G.append((i,g['id'],m))
    for f in g.get('firms') or []: firm(f,i,'list')
csv=lambda head,rows: "\\n".join([head]+[",".join(map(str,r)) for r in rows])
every=[(f"T_{s.name}{n.FORM_WORDS[f]}",s,'direct',f) for s in n.SHAPES if 'direct' in s.routes for f in ("graph","tds","kept","cut","totals") if f=='graph' or n.rows(s,f) is not None]
def svc(name,shape,form):
    t=n.service(name,shape,'direct',form)
    return t.replace('json:','c:').replace('nested::Records','r::Data').replace(f'nested::run::{shape.name}_direct',f'r::run::{shape.name}')
used=list(dict.fromkeys(s.name for _,s,_,_ in every)); by={s.name:s for s in n.SHAPES}
rt=lambda s: f"""Runtime r::run::{s} {{ mappings: [ nested::map::{s}_direct ]; connections: [ ModelStore: [ chain: #{{ ModelChainConnection {{ mappings: [ r::M ]; }} }}# ], r::DB: [ c: r::C ] ]; }}"""
t="\n\n".join(["###Pure\n"+"\n".join([n.classes(n.SRC,n.SOURCE),n.classes(n.TO,n.PROPERTIES)]),
"###Mapping\n"+"\n\n".join(n.route_mappings(by[s],'direct') for s in used),
f"""###Relational
Database r::DB (
  Table G (K INTEGER PRIMARY KEY, ID INTEGER, MAIN INTEGER)
  Table F (K INTEGER PRIMARY KEY, G INTEGER, NAME VARCHAR(20), CODE VARCHAR(20), CITY VARCHAR(20))
  Table P (K INTEGER PRIMARY KEY, F INTEGER, WHO VARCHAR(20), AGE INTEGER)
  Join GM(G.MAIN = F.K) Join GF(G.K = F.G) Join FP(F.K = P.F)
)
###Mapping
Mapping r::M (
  *nested::src::Group: Relational {{ ~mainTable [r::DB]G id: [r::DB]G.ID, main: [r::DB]@GM, firms: [r::DB]@GF }}
  *nested::src::Firm: Relational {{ ~mainTable [r::DB]F name: [r::DB]F.NAME, code: [r::DB]F.CODE, city: [r::DB]F.CITY, staff: [r::DB]@FP }}
  *nested::src::Person: Relational {{ ~mainTable [r::DB]P who: [r::DB]P.WHO, age: [r::DB]P.AGE }}
)
###Connection
RelationalDatabaseConnection r::C {{ store: r::DB; type: DuckDB; specification: DuckDB {{ }}; auth: Test; }}
###Data
Data r::Data {{ Relational #{{
  default.G: '{csv("K,ID,MAIN",G)}\\n';
  default.F: '{csv("K,G,NAME,CODE,CITY",F)}\\n';
  default.P: '{csv("K,F,WHO,AGE",P)}\\n';
}}# }}
###Runtime""","\n".join(rt(s) for s in used),"###Service","\n\n".join(svc(a,s,f) for a,s,_,f in every)])+"\n"
(OUT / 'slice.pure').write_text(t, encoding='utf-8')
names=[a for a,*_ in every]
half=(len(names)+1)//2
for i,part in enumerate((names[:half],names[half:])):
    (OUT / f's{i}.args').write_text("\n".join([f'{OUT}/slice.pure', *(f'--testable=stress::{x}' for x in part), '--limit=60',
                                               f'--report={OUT}/s{i}.r.tsv', f'--dump={OUT}/dump{i}']) + "\n", encoding='utf-8')
print(len(names))
