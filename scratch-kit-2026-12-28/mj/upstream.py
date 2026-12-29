# every test of legend-engine's four model-join files as a model of its own, asking itself the test's query
import re
E='/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+http_archive+legend_engine_src/legend-engine-xts-relationalStore/legend-engine-xt-relationalStore-generation/legend-engine-xt-relationalStore-pure/legend-engine-xt-relationalStore-core-pure/src/main/resources/core_relational/relational/tests/mapping/modelJoin/'
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/upstream/'
setups={k:open(E+f'modelJoin{k}Setup.pure').read() for k in ('Simple','Advanced','Union','Milestoning')}
def strip(s): return re.sub(r'(?m)^\s*//.*$','',s)
allsetup={k:strip(v) for k,v in setups.items()}
everything='\n'.join(allsetup.values())
imports=sorted(set(re.findall(r'(?m)^import .*;$',everything)))
def items(kind): return {m[1]:m[0] for m in re.finditer(r'(?ms)^(?:'+kind+r') (?:<<[^>]*>> )?([\w:]+).*?^[\)\}]\s*$',everything)}
classes=items('Class|Association|Enum'); dbs=items('Database'); maps=items('Mapping')
fns=[m[0] for m in re.finditer(r'(?ms)^function [^\n]*?\w+::function::\w+\(.*?^\}\s*$',everything)]
print(len(classes),len(dbs),len(maps),len(fns))
n=0; skipped=[]
def balanced(t,i):
    d=0; q=False
    while i<len(t):
        c=t[i]
        if q:
            if c=='\\': i+=1
            elif c=="'": q=False
        elif c=="'": q=True
        elif c in '([{': d+=1
        elif c in ')]}':
            if d==0: return i
            d-=1
        elif c==',' and d==0: return i
        i+=1
    return i
for k in setups:
    t=strip(open(E+f'testModelJoin{k}.pure').read())
    imp=sorted(set(re.findall(r'(?m)^import .*;$',t))|set(imports))
    for m in re.finditer(r'(?ms)^function <<[^>]*>> ([\w:]+)\(\).*?^\}\s*$',t):
        name=m[1].split('::')[-1]; body=m[0]
        for j,x in enumerate(re.finditer(r'execute\(\s*\|',body)):
            i=x.end()-1; e=balanced(body,i); q=re.sub(r'\s+',' ',body[i:e]); rest=body[e+1:].lstrip(); mp=re.match(r'[\w:]+',rest)
            if not mp: skipped.append(name); continue
            full=[f for f in maps if f.split('::')[-1]==mp[0].split('::')[-1]]
            if len(full)!=1: skipped.append(name+' '+mp[0]+str(len(full))); continue
            need=[full[0]]; seen=[]
            while need:
                f=need.pop()
                if f in seen: continue
                seen.append(f); need+= [g for inc in re.findall(r'include (?:mapping )?([\w:]+)',maps[f]) for g in maps if g==inc or g.split('::')[-1]==inc]
            used=[d for d in dbs if any(d in maps[f] or d in ''.join(fns) and 'func' in maps[f] for f in seen)]
            conn=', '.join(f'{d}: [c{i}: m::Conn{i}]' for i,d in enumerate(used))
            conns='\n'.join(f"RelationalDatabaseConnection m::Conn{i} {{ store: {d}; type: DuckDB; specification: DuckDB {{ path: ''; }}; auth: Test; }}" for i,d in enumerate(used))
            pk='meta::relational::tests::mapping::modelJoin::'+('milestoning::domain::' if k=='Milestoning' else 'domain::')
            short={c[len(pk):] for c in classes if c.startswith(pk) and '::' not in c[len(pk):]}
            q=re.sub(r"(?<![\w:'$.])("+'|'.join(sorted(short,key=len,reverse=True))+r')(?=\.all|\)|\{|\[|,|\s*\{)',lambda z: pk+z[1],q)
            I='\n'.join(imp)
            open(W+f'{k}-{name}-{j}.pure','w').write('###Pure\n'+I+'\n'+'\n'.join(classes.values())+'\n'+'\n'.join(fns)+'\n###Relational\n'+'\n'.join(dbs.values())
              +'\n###Connection\n'+conns+'\n###Runtime\nRuntime m::RT { mappings: ['+full[0]+']; connections: ['+conn+']; }\n###Mapping\n'+I+'\n'+'\n'.join(maps[f] for f in seen)+'\n//? '+q+'\n')
            n+=1
print(n,'models; skipped',skipped[:10])
