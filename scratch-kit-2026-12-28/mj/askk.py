# askk.py <files…>: each model of a kind against its plain one, whose answers the others must give
import re,sys
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/fin/'; d={}
for f in sys.argv[2:]:
    for l in open(W+f,errors='replace'):
        m=re.match(r'ASK (\S+)\.pure (.*?)\t(.*)$',l.rstrip('\n'))
        if m: d[m[1],m[2]]=m[3]
bad=lambda v: not v.startswith('['); out={}
for (m,q),v in d.items():
    k,name=m.split('-',1); p=d[k+'-0plain',q]
    c=('plain fails' if v[:30]==p[:30] else 'plain fails, not alike' if bad(v) else 'only plain fails') if bad(p) else 'refused' if bad(v) else 'same' if v==p else 'same, in another order' if sorted(v)==sorted(p) else 'WRONG'
    out.setdefault(m,{}).setdefault(c,[]).append((q,v,p))
for m in sorted(out): print('  ',m,{c:len(x) for c,x in sorted(out[m].items())})
n=int(sys.argv[1])
for m in sorted(out):
    for c in sorted(out[m]):
        if not c.startswith('same'):
            for q,v,p in out[m][c][:n]: print(c,m,q[:110],'|',v[:170],'' if c!='WRONG' else '| PLAIN '+p[:150])
