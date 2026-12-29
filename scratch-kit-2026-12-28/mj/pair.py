import sys,re,collections
def load(p):
    o=collections.OrderedDict()
    for l in open(p,errors='replace'):
        m=re.match(r'(\S+\.pure) (m::[\w.]+) (project|filter|count|fetch|deep|tree|a class alone) (right|WRONG|refused)(.*)',l)
        if m: o[(m[1],m[2],m[3])]=(m[4],m[5])
    return o
a,b=load(sys.argv[1]),load(sys.argv[2]); c=collections.Counter(); ex={}
for k in list(a)+[k for k in b if k not in a]:
    x,y=a.get(k,('-',''))[0],b.get(k,('-',''))[0]; c[(x,y)]+=1; ex.setdefault((x,y),[]).append(k)
for (x,y),n in c.most_common(): print(f'{n:5} main {x} -> new {y}')
for q in (('right','refused'),('right','WRONG'),('refused','WRONG'),('WRONG','WRONG'),('refused','refused')):
    for k in ex.get(q,[])[:int(sys.argv[3]) if len(sys.argv)>3 else 12]: print('  ',q[0],'->',q[1],*k,'|',b[k][1].strip()[:200])
