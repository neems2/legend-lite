"""newwords.py <A> <B>: what a query of B is told that no query of A ever is, by its words without the names"""
import re,sys,collections
def load(p):
    out=collections.defaultdict(list);cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*(\S+)',l)
        if m: cur=m.group(1)
        elif cur and l.strip().startswith('Q '):
            q,_,a=l.strip()[2:].partition('\t')
            m=re.match(r'(\w+(?:Exception|Error|Wall)): (.*)',a)
            if m: out[m.group(1)+': '+re.sub(r"'[^']*'|\d+|\[[^\]]*\]|\"[^\"]*\"|r::\S+|~\S+|\([^)]*\)",'#',m.group(2))[:130]].append((cur,q,a))
    return out
A,B=load(sys.argv[1]),load(sys.argv[2])
for w,x in sorted(B.items(),key=lambda t:-len(t[1])):
    if w not in A: print('%4d (on main never) %s\n        %s %s\n        %s'%(len(x),w,x[0][0],x[0][1][:90],x[0][2][:330]))
