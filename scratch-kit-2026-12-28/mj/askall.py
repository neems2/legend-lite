# askall.py <old> <new> [n]: each model of a kind against its plain one, whose answers the others must give
import re,sys
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/fin/'
def load(f):
    d={}
    for l in open(W+f,errors='replace'):
        m=re.match(r'ASK (\S+)\.pure (.*?)\t(.*)$',l.rstrip('\n'))
        if m: d[m[1],m[2]]=m[3]
    return d
bad=lambda v: not v.startswith('[')
for f in sys.argv[1:3]:
    d=load(f); out={}
    for (m,q),v in d.items():
        k,name=m.split('-',1); p=d[k+'-0plain',q]
        c='plain fails' if bad(p) else 'refused' if bad(v) else 'same' if v==p else 'WRONG'
        out.setdefault(m,{}).setdefault(c,[]).append((q,v,p))
    print(f)
    for m in sorted(out): print('  ',m,{c:len(x) for c,x in sorted(out[m].items())})
    n=int(sys.argv[3]) if len(sys.argv)>3 else 0
    if f==sys.argv[2]:
        for m in sorted(out):
            for c in ('WRONG','refused','plain fails'):
                for q,v,p in out[m].get(c,[])[:n]: print(c,m,q[:100],'|',v[:150])
