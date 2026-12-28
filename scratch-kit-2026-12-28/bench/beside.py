# beside.py <file>: each cell's B against A, round by round
import re,sys,collections,statistics as st
m=collections.defaultdict(list)
for l in open(sys.argv[1]):
    k,a,b=l.split('|'); g=lambda s: [float(x) for x in re.search(r'median ([\d.]+) fastest ([\d.]+)',s).groups()]
    m[' '.join(k.split()[:2])].append((g(a),g(b)))
for k,v in m.items():
    o=k.ljust(14)+' %d rounds'%len(v)
    for i,n in ((0,'medians'),(1,'fastest')):
        r=[100*(b[i]/a[i]-1) for a,b in v]
        o+=' | %s %.0f -> %.0f ms, by round middle %+.1f%%, mean %+.1f%% (+-%.1f)'%(n,st.median(a[i] for a,b in v),st.median(b[i] for a,b in v),st.median(r),st.mean(r),st.stdev(r)/len(r)**.5 if len(r)>1 else 0)
    print(o)
