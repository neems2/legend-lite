import random,sys
random.seed(int(sys.argv[2])); N=int(sys.argv[1])
P='#>{test::DB.T_PERSON}#'; F='#>{test::DB.T_FIRM}#'; C='#>{test::DB.T_CITY}#'
AGG={'sum':'sum()','count':'count()','max':'max()','min':'min()','avg':'average()','size':'size()','dev':'stdDevSample()','js':None,'const':None,'plus':None}
def val(cols,r):
    c=dict(cols); nums=[k for k,(t,_) in c.items() if t=='n']; strs=[k for k,(t,_) in c.items() if t=='s']
    o=[]
    def q(k): return f'$x.{k}' if c[k][1] else f'$x.{k}->toOne()'
    for k in nums: o+= [(f'{q(k)} + 1',('n',1)),(f'$x.{k}',c[k]),(f'{q(k)} * {q(k)}',('n',1)),(f'if({q(k)} > 3, |{q(k)}, |0)',('n',1)),(f'if(true, |1, |{q(k)})',('n',1)),(f'$x.{k}->isEmpty()',('b',1)),(f'$x.{k}->isNotEmpty()',('b',1)),(f'{q(k)}->toString()',('s',1)),(f'{q(k)} == {q(k)}',('b',1)),(f'$x.{k}->map(v|$v + 1)->toOne()',('n',1)),(f'{P}->filter(y|$y.AGE > {q(k)})->size()',('n',1)),(f'{P}->limit(3)->extend(~AGE2: y|$y.AGE + {q(k)})->size()',('n',1)),(f'{P}->sort(~AGE->ascending())->limit(2)->extend(~z: y|$y.AGE + {q(k)})->filter(y|$y.z > {q(k)})->size()',('n',1)),(f'{P}->groupBy(~FIRM, ~n: y|$y.AGE: y|$y->sum())->project(~[z: y|$y.n + {q(k)}])->size()',('n',1))]
    for k in strs: o+=[(f'{q(k)}->toUpper()',('s',1)),(f'$x.{k}',c[k]),(f'{F}->filter(y|$y.F_NAME == $x.{k})->size()',('n',1)),(f'{F}->limit(2)->filter(y|$y.F_NAME == $x.{k})->isNotEmpty()',('b',1)),(f"$x.{k} == 'a'",('b',1))]
    o+=[('1',('n',1)),("'k'",('s',1)),(f'{F}->size()',('n',1))]
    return r.choice(o)
cnt=[0]
def nm(cols,r):
    cnt[0]+=1
    return r.choice(['e','f','g','n','Age','AGE','NAME','age','q%d'%cnt[0],'q%d'%cnt[0]])
def step(cols,r):
    ks=list(cols); nums=[k for k in ks if cols[k][0]=='n']
    k=r.choices(['limit','drop','slice','distinct','sort','sort2','ext','ext2','sel','ren','filter','group','agg','proj','sortBy','dcols','win','join','joinp','extcount'],[9,2,2,5,8,3,12,4,5,5,5,7,1,6,1,2,2,1,1,0])[0]
    if k=='limit': return '->limit(%d)'%r.choice([1,2,5]),cols
    if k=='drop': return '->drop(2)',cols
    if k=='slice': return '->slice(%d, 4)'%r.choice([0,1]),cols
    if k=='distinct': return '->distinct()',cols
    if k=='sort': return f"->sort(~{r.choice(ks)}->{r.choice(['ascending','descending'])}())",cols
    if k=='sort2' and len(ks)>1:
        a,b=r.sample(ks,2); return f'->sort([~{a}->ascending(), ~{b}->descending()])',cols
    if k in('ext','ext2'):
        new=dict(cols); parts=[]
        for _ in range(1 if k=='ext' else 2):
            n=nm(cols,r)
            if n in new: continue
            v,t=val(cols,r); new[n]=t; parts.append(f'{n}: x|{v}')
        if not parts: return None
        return ('->extend(~%s)'%parts[0] if len(parts)==1 else '->extend(~[%s])'%', '.join(parts)),new
    if k=='sel':
        s=r.sample(ks,r.randint(1,len(ks))); return '->select(~[%s])'%', '.join(s),{c:cols[c] for c in s}
    if k=='ren':
        a=r.choice(ks); n=nm(cols,r)
        if n in cols: return None
        return f'->rename(~{a}, ~{n})',{(n if c==a else c):t for c,t in cols.items()}
    if k=='filter':
        v,t=val(cols,r)
        if t[0]!='b':
            if not nums: return None
            c=r.choice(nums); v=f'$x.{c} > 2' 
        return f'->filter(x|{v})',cols
    if k in('group','agg'):
        if not nums: return None
        g=[] if k=='agg' else r.sample(ks,min(len(ks),r.choice([1,1,2])))
        new={c:cols[c] for c in g}; parts=[]
        for _ in range(r.choice([1,1,2])):
            n=nm(cols,r)
            if n in new: continue
            c=r.choice(nums); a=r.choice(['sum()','count()','max()','min()','average()','size()','stdDevSample()','count() + 1','sum() * 2','toOne()','C','isEmpty()'])
            opt = a in('max()','min()')
            m=f'$y->{a}' if a!='C' else '5'
            new[n]=('b' if a=='isEmpty()' else 'n',0 if opt else 1); parts.append(f'{n}: x|$x.{c}: y|{m}')
        if not parts: return None
        ag='~[%s]'%', '.join(parts)
        return ('->groupBy(~[%s], %s)'%(', '.join(g),ag) if g else f'->aggregate({ag})'),new
    if k=='proj':
        new={};parts=[]
        for _ in range(r.choice([1,2,2,3])):
            n=nm({},r)
            if n in new: continue
            v,t=val(cols,r); new[n]=t; parts.append(f'{n}: x|{v}')
        return '->project(~[%s])'%', '.join(parts),new
    if k=='sortBy' and nums:
        return f'->sortBy(x|$x.{r.choice(nums)}->toOne() + 1)',cols
    if k=='dcols':
        s=r.sample(ks,r.randint(1,len(ks))); return '->distinct(~[%s])'%', '.join(s),{c:cols[c] for c in s}
    if k=='win' :
        n=nm(cols,r)
        if n in cols: return None
        return f'->extend(~{r.choice(ks)}->over(), ~{n}: {{p,w,x|$p->rowNumber($x)}})',{**cols,n:('n',1)}
    if k=='join' and 'F_NAME' not in cols and [c for c in ks if cols[c][0]=='s']:
        c=r.choice([c for c in ks if cols[c][0]=='s'])
        return f'->join({F}, JoinKind.{r.choice(["LEFT","INNER"])}, {{a, b|$a.{c} == $b.F_NAME}})',{**cols,'F_NAME':('s',0),'CITY':('s',0)}
    if k=='joinp' and 'z_C_NAME' not in cols and [c for c in ks if cols[c][0]=='s']:
        c=r.choice([c for c in ks if cols[c][0]=='s'])
        return f"->join({C}, JoinKind.LEFT, {{a, b|$a.{c} == $b.C_NAME}}, 'z_')",{**cols,'z_C_NAME':('s',0),'z_COUNTRY':('s',0)}
    return None
r=random; seen=set(); i=0
while i<N:
    q=P; cols={'NAME':('s',1),'AGE':('n',1),'FIRM':('s',0)}; L=r.randint(3,8)
    z=r.random()
    if z<.25: q+=f"->sort(~AGE->ascending())->limit({r.choice([2,3])})"
    elif z<.65:
        s=step({'NAME':('s',1),'AGE':('n',1),'FIRM':('s',0)},r)
        q+='->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())'+r.choice(['->sort(~n->descending())','->sort(~FIRM->ascending())','','->sort([~n->ascending(), ~FIRM->descending()])'])+r.choice(['->limit(3)','->limit(2)','->distinct()','->drop(1)',''])+r.choice(['->extend(~e: x|$x.n + 1)','->extend(~e: x|$x.n + 1)',''])
        cols={'FIRM':('s',0),'n':('n',1),**({'e':('n',1)} if '~e:' in q else {})}
    while q.count('->')<2 or L>0:
        s=step(cols,r); 
        if s: q+=s[0]; cols=s[1]; L-=1
    if r.random()<.1: q='let a = '+q+'; '+r.choice(['$a->concatenate($a);',"$a->join($a, JoinKind.INNER, {a, b|$a.%s == $b.%s}, 'p_');"%((list(cols)[0],)*2), '$a->extend(~cc: x|$a->size());'])
    if q in seen: continue
    seen.add(q); print(f'r{i}\tx\t{q}'); i+=1
