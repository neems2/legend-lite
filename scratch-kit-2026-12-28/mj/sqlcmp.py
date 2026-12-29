# sqlcmp.py <old> <new> [show]: each query's SQL of two builds: refused, same, or how much longer
import sys,re
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/fin/'
def load(f): return dict(l.rstrip('\n').split('\t',1) for l in open(W+f,errors='replace') if l.startswith('SQL ') and '\t' in l)
a,b=load(sys.argv[1]),load(sys.argv[2]); ok=lambda v: v.startswith(('SELECT','WITH')); t={}; A=B=0
norm=lambda s: re.sub(r'\s+',' ',s).lower()
for k in a:
    x,y=a[k],b.get(k,'missing'); c=('answered' if ok(x) else 'refused')+' -> '+('answered' if ok(y) else 'refused')
    t.setdefault(c,[]).append(k)
    if ok(x) and ok(y):
        A+=len(x); B+=len(y)
        if len(x)!=len(y): print(k[4:].split('.pure')[0],len(x),'->',len(y))
    elif x!=y: print(k[4:].split('.pure')[0],'|',x[:110],'|',y[:150])
print({c:len(v) for c,v in t.items()},'chars where both answer',A,'->',B)
