# sum.py <file>: launches of turns.sh, B against A: the mean over launches of the ratio of medians, of the pairs' middle and of the sums, each with its standard error
import re,sys,collections,statistics as st
m=collections.defaultdict(list)
for l in open(sys.argv[1]):
    g=re.match(r'(\S+) (\S+) ([+-]) median ([\d.]+) ([\d.]+) \S+ pair ([+-][\d.]+) mean ([\d.]+) ([\d.]+)',l)
    if not g: print('?',l[:200].strip()); continue
    d,mo,s,x,y,p,u,v=g.groups(); x,y,p,u,v=map(float,(x,y,p,u,v))
    if s=='-': x,y,u,v=y,x,v,u; p=100*(1/(1+p/100)-1)
    m[d+' '+mo].append((x,y,100*(y/x-1),p,100*(v/u-1)))
for k,v in m.items():
    e=lambda i:(st.mean(r[i] for r in v), st.stdev([r[i] for r in v])/len(v)**.5 if len(v)>1 else 0)
    print(k.ljust(14),len(v),'launches | %.0f -> %.0f ms'%(st.mean(r[0] for r in v),st.mean(r[1] for r in v)),'| medians %+.2f%% (%.2f) | pairs %+.2f%% (%.2f) | sums %+.2f%% (%.2f)'%(e(2)+e(3)+e(4)))
