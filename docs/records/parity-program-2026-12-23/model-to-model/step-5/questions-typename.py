# questions-typename.py <folder>: what legend-engine answers for typeName of a JSON record that a mapping written in
# Pure reads; writes j.pure and args for tools/engine-runner:testable (answers-typename.txt beside this: 4.145.0, run 2026-12-31)
import json, re, sys
P=sys.argv[1]+'/'
SRC='''Class s::Loc { zip: String[1]; coord: String[1]; inner: s::Loc[0..1]; }
Class s::Street extends s::Loc { street: String[1]; }
Class s::Lane extends s::Street { lane: String[0..1]; }
Class s::Road extends s::Loc { road: String[1]; }
'''
ST="if($src->instanceOf(s::Street), |$src->cast(@s::Street).street, |'unknown')"
T='Class t::T { zip: String[1]; addr: String[1]; }'
T2='Class t::T { zip: String[1]; addr: String[1]; more: String[1]; }'
g=lambda t: 't::T.all()->graphFetch(#{t::T{%s}}#)->serialize(#{t::T{%s}}#)'%(t,t)
R=lambda *rs: [dict(zip=str(i+1),coord='c%d'%(i+1),**r) for i,r in enumerate(rs)]
ty=lambda v,**k: {'@type':v,**k}
# name: (target classes, sets, query, records)
TN='Class t::T { zip: String[1]; type: String[0..1]; }'
C={
 'typename': (TN,'*t::T: Pure { ~src s::Loc zip: $src.zip, type: $src->typeName() }',g('zip,type'),R({},ty('s::Street',street='st'),ty('s::Road',road='rd'),ty('s::Lane',street='st',lane='ln'),ty('s::Nothing'),ty('Lane',street='st'))),
 'typenameinner': (TN,'*t::T: Pure { ~src s::Loc ~filter $src.inner->isNotEmpty() zip: $src.zip, type: $src.inner->toOne()->typeName() }',g('zip,type'),R({},ty('s::Road',road='rd',inner=ty('Street',zip='30',coord='c30',street='st')),ty('s::Lane',street='st',lane='ln',inner=dict(zip='40',coord='c40')))),
}
def packed(text,pk):
    for k in ('s','t','o'): text=re.sub(r'(?<![\w:])%s::'%k,'%s::%s::'%(pk,k),text)
    return text
def typed(records,pk):
    out=[]
    for r in records:
        r=dict(r)
        if isinstance(r.get('@type'),str) and '::' in r['@type']: r['@type']=pk+'::'+r['@type']
        out.append(r)
    return out
pure=[];mp=[];rt=[];svc=[];args=[]
for n,(tc,ts,q,records) in C.items():
    pk=n
    pure.append(packed(SRC+tc+'\n',pk))
    mp.append(packed('Mapping t::M ( %s )\n'%ts,pk))
    rt.append(packed("Runtime t::R { mappings: [ t::M ]; connections: [ ModelStore: [ j: #{ JsonModelConnection { class: s::Loc; url: 'data:application/json,%s'; } }# ] ]; }\n",pk)%json.dumps(typed(records,pk),separators=(',',':')))
    svc.append(packed('''Service demo::S_%s
{
  pattern: '/demo/%s';
  documentation: 'x';
  execution: Single { query: |%s; mapping: t::M; runtime: t::R; }
  testSuites: [ s_%s: { tests: [ t: { serializationFormat: PURE; asserts: [ a: EqualToJson #{ expected: ExternalFormat #{ contentType: 'application/json'; data: '[]'; }#; }# ] } ] } ]
}
'''%(pk,pk.lower(),q,pk),pk)); args.append('--testable=demo::S_'+pk)
open(P+'j.pure','w').write('###Pure\n'+''.join(pure)+'###Mapping\n'+''.join(mp)+'###Runtime\n'+''.join(rt)+'###Service\n'+''.join(svc))
open(P+'args','w').write(' '.join(args)); print(len(args),'questions')
