# fulldiff.py <a> <b> [n]: the typed functions of two builds that differ, each with the first place it does, grouped by what stands there
import sys,os,re,collections
S='/tmp/claude-0/s/042001204567/scratchpad/s6/s2/'
a,b=sys.argv[1:3]; n=int(sys.argv[3]) if len(sys.argv)>3 else 3
groups=collections.defaultdict(list)
def rd(name,f): return open(f'{S}show-{name}/answers/{f}').read().split('\n')
tot=0
for f in sorted(os.listdir(f'{S}show-{a}/answers')):
    if not os.path.exists(f'{S}show-{b}/answers/{f}'): print('missing',f); continue
    def sec(lines):
        out=collections.OrderedDict(); cur=''
        k=collections.Counter()
        for l in lines:
            if l.startswith('== '): cur=l[3:]; continue
            key=l.strip().split('\t')[0] if '\t' in l else l.strip()[:60]
            k[(cur,key)]+=1
            out[(cur,key,k[(cur,key)])]=l
        return out
    A,B=sec(rd(a,f)),sec(rd(b,f))
    for key in A:
        x=A[key]; y=B.get(key)
        if y is None: groups[('gone',key[1][:80])].append((f,key)); tot+=1; continue
        if x==y: continue
        tot+=1
        i=next((i for i,(p,q) in enumerate(zip(x,y)) if p!=q),min(len(x),len(y)))
        groups[('at',re.sub(r'\d+','N',x[i:i+30]),re.sub(r'\d+','N',y[i:i+30]))].append((f,key,x[max(0,i-160):i+200],y[max(0,i-160):i+200]))
    for key in B:
        if key not in A: groups[('new',key[1][:80])].append((f,key)); tot+=1
print(tot,'differ,',len(groups),'kinds')
for g,v in sorted(groups.items(),key=lambda e:-len(e[1])):
    print('##',len(v),g)
    for e in v[:n]:
        print('   ',e[0],e[1][:2])
        if len(e)>2: print('     A',e[2]); print('     B',e[3])
