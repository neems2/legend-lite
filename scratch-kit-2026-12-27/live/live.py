# live.py <out> <pid> <samples>: what is alive during a check, class by class, at the fullest moments seen less the emptiest
import subprocess,sys,time,random,re,collections
out,pid,n=sys.argv[1],sys.argv[2],int(sys.argv[3]); J='/tmp/claude-0/s/042001204567/scratchpad/s6/bench/jdk/bin/jcmd'
S=[]
for i in range(n):
    time.sleep(random.uniform(0.15,0.6))
    r=subprocess.run([J,pid,'GC.class_histogram'],capture_output=True,text=True).stdout
    h={}
    for l in r.split('\n'):
        m=re.match(r'\s*\d+:\s+(\d+)\s+(\d+)\s+(\S+)',l)
        if m: h[m[3]]=(int(m[1]),int(m[2]))
    if h: S.append((sum(b for _,b in h.values()),h))
S.sort(key=lambda s:s[0]); low=S[0]; top=S[-max(1,n//6):]
with open(out,'w') as f:
    f.write('samples %d; live MB, emptiest %.1f, middle %.1f, fullest %.1f\n'%(len(S),S[0][0]/1e6,S[len(S)//2][0]/1e6,S[-1][0]/1e6))
    d=collections.Counter(); c=collections.Counter()
    for _,h in top:
        for k,(x,b) in h.items(): d[k]+=b/len(top); c[k]+=x/len(top)
    for k,(x,b) in low[1].items(): d[k]-=b; c[k]-=x
    tot=sum(d.values()); f.write('held by one check at its fullest (mean of the top %d): %.1f MB\n'%(len(top),tot/1e6))
    g=collections.Counter()
    for k,b in d.items():
        g['SetNode, SetBody and their parts' if re.search(r'model\.(SetNode|SetBody|NodeBody)',k) else 'typed tree' if 'compiler.spec.typed' in k else 'other lite classes' if 'com.legend' in k else 'lists, maps, strings, arrays']+=b
    for k,b in g.most_common(): f.write('  %5.1f%%  %6.2f MB  %s\n'%(100*b/tot,b/1e6,k))
    for k,b in d.most_common(26): f.write('%6.2f MB %8d  %s\n'%(b/1e6,c[k],k))
