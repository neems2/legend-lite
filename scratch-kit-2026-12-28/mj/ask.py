import re,sys
W='/tmp/claude-0/s/042001204567/scratchpad/s6/mj/fin/'
def load(f):
    d={}
    for l in open(W+f,errors='replace'):
        m=re.match(r'ASK (\S+)\.pure (.*?)\t(.*)$',l.rstrip('\n'))
        if m: d[m[1],m[2]]=m[3]
    return d
a,b=load(sys.argv[1]),load(sys.argv[2]); n=int(sys.argv[3]) if len(sys.argv)>3 else 12
bad=lambda v: not v.startswith('[')
print('old fails',sum(map(bad,a.values())),'new fails',sum(map(bad,b.values())),'of',len(b))
print('both answer, differ:',[(k,a[k][:100],b[k][:100]) for k in b if not bad(a[k]) and not bad(b[k]) and a[k]!=b[k]][:n])
print('answered, now refused:',[(k,b[k][:150]) for k in b if not bad(a[k]) and bad(b[k])][:n])
for k in [k for k in b if bad(b[k])][:n]: print('NEW',k[0],k[1][:90],'|',b[k][:120])
