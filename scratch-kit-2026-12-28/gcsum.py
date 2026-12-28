import re,sys,statistics as st
# per run (after the first 5): scavenges, their ms, MB left alive by them; major collections and their ms
for f in sys.argv[1:]:
    runs=[]; cur=[0,0.0,0.0,0,0.0]; last=None
    for l in open(f,errors='replace'):
        m=re.search(r'(Scavenge|Mark-Compact)(?: \(reduce\))? ([\d.]+) \([\d.]+\) -> ([\d.]+) \([\d.]+\) MB.*? ([\d.]+) / [\d.]+ ms',l)
        if m:
            k,a,b,t=m.group(1),float(m.group(2)),float(m.group(3)),float(m.group(4))
            if k=='Scavenge':
                cur[0]+=1; cur[1]+=t
                if last is not None: cur[2]+=max(0,b-last)
            else: cur[3]+=1; cur[4]+=t
            last=b
        elif l.startswith('RUN'): runs.append(cur); cur=[0,0.0,0.0,0,0.0]
    r=runs[5:]; n=len(r)
    print(f.split('/')[-1],'scavenges %.1f, %.1f ms (median %.1f); alive after them %.1f MB; major %.2f, %.1f ms; all %.1f ms a run'%(sum(x[0] for x in r)/n,sum(x[1] for x in r)/n,st.median(x[1] for x in r),sum(x[2] for x in r)/n,sum(x[3] for x in r)/n,sum(x[4] for x in r)/n,sum(x[1]+x[4] for x in r)/n))
