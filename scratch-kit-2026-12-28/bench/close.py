import re,statistics as st
rows={}
eng={}
for l in open('/tmp/claude-0/s/042001204567/scratchpad/s6/bench/final2.txt'):
    w=l.split()
    if len(w)<6 or w[0] not in('jvm','chrome'): continue
    m=re.search(r'median\s+([\d.]+)',l)
    if not m: print('no median:',l[:120]); continue
    rows[(w[0],w[1],w[2],w[3],int(w[4]))]=float(m.group(1))
    if w[1]=='legend-engine':
        r=re.search(r'read\s+([\d.]+)\s+compile\s+([\d.]+)',l); eng.setdefault(w[3],[]).append((float(r.group(1)),float(r.group(2))))
def med(h,b,d,m): return st.median(v for k,v in rows.items() if k[:4]==(h,b,d,m))
for d in('json','lite'):
    for m in('projects','trading'):
        for h in('jvm','chrome'):
            r=[rows[(h,'p1',d,m,i)]/rows[(h,'start',d,m,i)]-1 for i in range(1,9) if (h,'p1',d,m,i) in rows and (h,'start',d,m,i) in rows]
            e=med(h,'legend-engine',d,m) if h=='jvm' and d=='json' else None
            print(d,m,h,'engine',e,'dec23',round(med(h,'start',d,m),1),'now',round(med(h,'p1',d,m),1),'by round',round(100*st.median(r),1),len(r))
for m,v in eng.items(): print(m,'engine read',st.median(a for a,_ in v),'compile',st.median(b for _,b in v))
for m in('projects','trading'):
    e=med('jvm','legend-engine','json',m); print(m,'engine/jvm',round(e/med('jvm','p1','json',m),2),'engine/browser',round(e/med('chrome','p1','json',m),2))
