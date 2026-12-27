"""splitq.py <A> <B> [kind from] [kind to] [n]: the queries of two builds' answers, by what each was and is"""
import re,sys,collections
def load(p):
    out={};cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*(\S+)',l)
        if m: cur=m.group(1); out[cur]=collections.OrderedDict()
        elif cur and l.strip().startswith('Q '):
            q,_,a=l.strip()[2:].partition('\t'); out[cur][q]=a
    return out
A,B=load(sys.argv[1]),load(sys.argv[2])
def kind(t):
    if t is None: return 'NOT ASKED'
    m=re.match(r'(\w+(?:Exception|Error)): (.*)',t)
    if not m: return 'answered'
    return m.group(1)+': '+re.sub(r"'[^']*'|\d+|\[[^\]]*\]|\"[^\"]*\"|r::\S+",'#',m.group(2))[:110]
c=collections.Counter(); e=collections.defaultdict(list); same=0
for m in A:
    for q in A[m].keys()|B.get(m,{}).keys():
        x,y=A[m].get(q),B.get(m,{}).get(q)
        if x==y: same+=1; continue
        key=(kind(x),kind(y)); c[key]+=1; e[key].append((m,q,x,y))
print('alike',same,'differ',sum(c.values()))
for key,n in c.most_common(200):
    if len(sys.argv)<4: print('%4d %s\n      => %s   %s'%(n,key[0],key[1],e[key][0][0]))
if len(sys.argv)>3:
    n=int(sys.argv[5]) if len(sys.argv)>5 else 3; i=0
    for key in e:
        if key[0].startswith(sys.argv[3]) and key[1].startswith(sys.argv[4]):
            for m,q,x,y in e[key][:1]:
                i+=1
                if i<=n: print('##',m,q[:200],'\n   was',str(x)[:700],'\n   now',str(y)[:700])
