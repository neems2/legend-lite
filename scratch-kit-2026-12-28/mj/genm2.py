# genm.py <seed> <how many> <out dir>: random small models of one or two model joins, over sets of every kind
import random,sys
seed,n,out=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3]
R=random.Random(seed)
COLS={'INTEGER':'Integer','BIGINT':'Integer','VARCHAR(20)':'String','CHAR(4)':'String','DOUBLE':'Float','DECIMAL(10,2)':'Decimal','NUMERIC(8,0)':'Decimal','DATE':'StrictDate','TIMESTAMP':'DateTime','BIT':'Boolean'}
def pick(*a): return R.choice(a)
def model(k):
    ends={}
    for e in ('Firm','Person'):
        cols=[(f'{e[0]}{i}',R.choice(list(COLS)) if R.random()<.55 else pick('INTEGER','INTEGER','VARCHAR(20)'),R.random()<.8) for i in range(5)]
        props=[]
        for (c,t,nn) in cols:
            ty=COLS[t] if R.random()<.45 else pick('Number','Any','Date','String','Integer','Float')
            local=R.random()<.35
            m=('1' if nn else '0..1') if R.random()<.75 else pick('1','0..1')
            props.append((c.lower(),ty,m,c,local,R.random()<.12 and not local))
        ends[e]=(cols,props)
    kind={e:pick('rel','rel','table') for e in ends}
    sub=R.random()<.25; twice=R.random()<.15; derived=R.random()<.2; second=R.random()<.2; m2m=R.random()<.05
    L=['###Pure','import x::*;']
    for e,(cols,props) in ends.items():
        L.append(f'Class x::{e}\n{{\n'+''.join(f'  {p}: {ty}[{m}];\n' for p,ty,m,c,l,x in props if not l)+(f"  both() {{ 'a' + 'b' }}: String[1];\n" if derived else '')+'}')
        L.append(f'function x::rows{e}(): meta::pure::metamodel::relation::Relation<Any>[1]\n{{\n  #>{{x::DB.T{e.upper()}}}#\n}}')
    if sub: L.append('Class x::Boss extends x::Person\n{\n  '+(f'extra: Integer[0..1];' if R.random()<.7 else '')+'\n}')
    L.append('Association x::PF\n{\n  firm: x::Firm[0..1];\n  staff: x::Person[*];\n}')
    if second: L.append('Association x::PP\n{\n  up: x::Person[0..1];\n  down: x::Person[*];\n}')
    L.append('function x::same(a: Integer[1], b: Integer[1]): Boolean[1]\n{\n  $a == $b\n}\nfunction x::any(a: Any[*], b: Any[*]): Boolean[1]\n{\n  $a->isEmpty() || $b->isEmpty()\n}')
    L.append('###Relational\nDatabase x::DB\n(')
    for e,(cols,props) in ends.items():
        L.append(f'  Table T{e.upper()} (PK INTEGER PRIMARY KEY, '+', '.join(f'{c} {t}'+(' NOT NULL' if nn else '') for c,t,nn in cols)+')')
    L.append(')\n###Mapping\nMapping x::M\n(')
    def sset(e,cls,sid,star):
        cols,props=ends[e]
        if kind[e]=='rel':
            body=[]
            for p,ty,m,c,l,x in props:
                if l and cls=='Boss' and R.random()<.3: continue
                body.append(f'    +{p}: {ty}[{m}]: {c}' if l else f'    {p}: '+(f'$src.{c}' if x else c))
            return f'  {star}x::{cls}[{sid}]: Relation\n  {{\n    ~func x::rows{e}():Relation<Any>[1]\n'+',\n'.join(body)+'\n  }'
        body=[f'    +{p}: {ty}[{m}]: [x::DB]T{e.upper()}.{c}' if l else f'    {p}: '+(f"concat([x::DB]T{e.upper()}.{c}, '')" if x else f'[x::DB]T{e.upper()}.{c}') for p,ty,m,c,l,x in props]
        return f'  {star}x::{cls}[{sid}]: Relational\n  {{\n    ~mainTable [x::DB]T{e.upper()}\n'+',\n'.join(body)+'\n  }'
    L.append(sset('Firm','Firm','f','*'))
    if m2m: L.append('  *x::Person[p]: Pure\n  {\n    ~src x::Firm\n  }')
    else: L.append(sset('Person','Person','p','*'))
    if twice: L.append(sset('Person','Person','p2',''))
    if sub: L.append(sset('Person','Boss','b',''))
    def read(v):
        e='Firm' if v in ('firm',) else 'Person'
        if R.random()<.04: return f'${v}.nope'
        if derived and R.random()<.12: return f'${v}.both()'
        if R.random()<.05 and v=='staff': return '$staff.firm.'+R.choice(ends['Firm'][1])[0]
        if R.random()<.03: return f'$a.{R.choice(ends[e][1])[0]}'
        return f'${v}.{R.choice(ends[e][1])[0]}'
    def alike(vs):
        # two reads of one type, most of the time
        for _ in range(12):
            a,b=read(vs[0]),read(vs[1])
            ta=[p for p in ends['Firm' if vs[0]=='firm' else 'Person'][1] if a.endswith('.'+p[0])]; tb=[p for p in ends['Firm' if vs[1]=='firm' else 'Person'][1] if b.endswith('.'+p[0])]
            if ta and tb and ta[0][1]==tb[0][1]: return a,b
        return a,b
    def lit(): return pick('1','2.5',"'x'",'true','%2020-01-01','%2020-01-01T10:00:00','1.5D')
    def cond(vs,d=0):
        r=R.random()
        if d<2 and r<.18: return f'({cond(vs,d+1)} && {cond(vs,d+1)})'
        if d<2 and r<.24: return f'({cond(vs,d+1)} || {cond(vs,d+1)})'
        if d<2 and r<.28: return f'!({cond(vs,d+1)})'
        a,b=alike(vs) if R.random()<.85 else (read(vs[0]),read(vs[1]))
        r=R.random()
        if r<.2: return f'{a} == {b}'
        if r<.45: return f'x::same({a}, {b})'
        if r<.62: return f'{a} {pick("<",">","<=",">=")} {b}'
        if r<.66: return f'{a} != {b}'
        if r<.71: return f'{a} == {lit()}'
        if r<.74: return f'{a}->in([{lit()}, {lit()}])'
        if r<.77: return f'{a}->isEmpty()'
        if r<.80: return f'x::same({a}, {b})'
        if r<.83: return f'x::any({a}, {b})'
        if r<.86: return f'{a}->toOne() == {b}->toOne()'
        if r<.88: return f'eq({a}, {b})'
        if r<.90: return a
        if r<.92: return pick('true','1 == 1',f'${vs[0]}->isEmpty()',f'${vs[0]} == ${vs[1]}')
        if r<.94: return f'[{a}, {b}]->contains({b})'
        if r<.96: return f'{a}->exists(x|$x == {b})'
        if r<.98: return f'({a} + {b}) == {a}'
        return f"{a}->toString() == {b}->toString()"
    def join(name,x,y,tx,ty):
        head=f'{{{x}: {tx}[1], {y}: {ty}[1] | ' if R.random()<.85 else f'{{{x}, {y} | '
        c=cond((y,x)); 
        if R.random()<.05: c=f'let q = {cond((y,x),2)}; {c}'
        if R.random()<.03: c=f'${x}.nope; {c}'
        return f'  {name}: ModelJoin\n  {{\n    {head}{c}}}\n  }}'
    L.append(join('x::PF','firm','staff','x::Firm','x::Person'))
    if R.random()<.05: L.append(join('x::PF','firm','staff','x::Firm','x::Person'))
    if second: L.append(join('x::PP','up','down','x::Person','x::Person').replace('{up: x::Person[1], down: x::Person[1] |','{up, down |'))
    L.append(')')
    return '\n'.join(L)+'\n'
for k in range(n): open(f'{out}/s{seed}_{k}.pure','w').write(model(k))
