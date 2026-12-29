import re,collections,sys
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/fin/'; suf=sys.argv[1]
def load(p):
    out=collections.OrderedDict(); k=None
    for l in open(p,errors='replace'):
        l=l.rstrip('\n')
        if l.startswith(' '): out[k].append(l.strip())
        elif l: k=l; out.setdefault(k,[])
    return out
norm=lambda t:re.sub(r"\b(s|A|p|x|n)\d+\b",r"\1_",re.sub(r"'[^']*'","'_'",re.sub(r"\b\w+(::[\w$]+)+","_",t)))[:170]
new,gone=collections.Counter(),collections.Counter(); ex={}
for d in ('m','r','r2','r3','r4'):
    a,b=load(W+d+'.main.txt'),load(W+d+f'.{suf}.txt')
    for k in set(a)|set(b):
        x,y=set(a.get(k,[])),set(b.get(k,[])); e=k.split()[-1]; e='LITE' if e=='LITE' else 'PURE/ENGINE'
        seen=set()
        for t in y-x:
            t2=re.sub(r'== compares \S+ with \S+:','== compares _ with _:',re.sub(r'!= compares \S+ with \S+:','== compares _ with _:',norm(t)))
            if t2 not in seen: seen.add(t2); new[(e,t2)]+=1; ex.setdefault((e,t2),d+'/'+k+' | '+t[:200])
        for t in x-y:
            t2=norm(t)
            if t2 not in seen: seen.add(t2); gone[(e,re.sub(r'got \S+|expected \S+ got','',t2))]+=1
print('NEW'); [print(v,*k,'\n      ',ex[k]) for k,v in new.most_common(25)]
print('GONE'); [print(v,*k) for k,v in gone.most_common(int(sys.argv[2]) if len(sys.argv)>2 else 12)]
