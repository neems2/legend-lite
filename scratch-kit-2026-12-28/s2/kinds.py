# kinds.py <a> <b> <files...>: the answers one build gives and the other refuses, by the refusal's words
import sys,re,collections
S='/tmp/claude-0/s/042001204567/scratchpad/s6/fuzz/'
exec(open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/flips.py').read().split("bad=re")[0].split("a,b=sys.argv")[0])
a,b=sys.argv[1:3]
src=open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/flips.py').read()
exec(src[src.index('def load'):src.index('bad=re')])
bad=re.compile(r'(Exception|RAISED|THREW|Error)\b')
def norm(t):
    t=re.sub(r"'[^']*'","'_'",t); t=re.sub(r'\d+','N',t); return t[:170]
g=collections.OrderedDict()
for f in sys.argv[3:]:
    x,y=load(S+f+'.'+a),load(S+f+'.'+b)
    for k in x:
        if k in y and bool(bad.search(x[k]))!=bool(bad.search(y[k])):
            side='A' if bad.search(x[k]) else 'B'; t=x[k] if side=='A' else y[k]
            g.setdefault((side,norm(t)),[]).append((f,k[0][3:40],k[1][:100],t[:300]))
for (side,t),v in sorted(g.items(),key=lambda e:-len(e[1])):
    print(len(v),'refused in',side,'|',t); print('      e.g.',v[0][0],v[0][1],'|',v[0][2],'|',v[0][3][:230]); print('      in',sorted({e[1] for e in v},key=len)[:8])
