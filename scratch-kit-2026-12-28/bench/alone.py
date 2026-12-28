# alone.py <file> <base> <build...>: each cell's median of rounds, and each build against the base round by round (the middle one), from medians and from fastest runs
import statistics as st,collections,sys
f,base,*bs=sys.argv[1:]; m=collections.defaultdict(dict)
for l in open(f):
    p=l.split()
    if len(p)>8 and p[5]=='median': m[(p[0],p[2],p[3],p[1])][int(p[4])]=(float(p[6]),float(p[8]))
for mod in ('projects','trading'):
    for d in ('json','lite'):
        for h in ('jvm','chrome'):
            a=m.get((h,d,mod,base))
            if not a: continue
            out='%-8s %-4s %-6s %s %4.0f'%(mod,d,h,base,st.median(x[0] for x in a.values()))
            for b in bs:
                v=m.get((h,d,mod,b),{}); r=[k for k in sorted(a) if k in v]
                if not r: continue
                dm=[100*(v[k][0]/a[k][0]-1) for k in r]; df=[100*(v[k][1]/a[k][1]-1) for k in r]
                out+=' | %s %4.0f middle %+5.1f%% fastest %+5.1f%% [%s]'%(b,st.median(x[0] for x in v.values()),st.median(dm),st.median(df),' '.join('%+.0f'%x for x in dm))
            print(out)
