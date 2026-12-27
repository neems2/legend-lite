import statistics as st,collections,re
B='/tmp/claude-0/s/042001204567/scratchpad/s6/bench/'
m=collections.defaultdict(dict); f=collections.defaultdict(dict); x=collections.defaultdict(list); bad=[]
for l in open(B+'results-json.txt'):
    p=l.split()
    if len(p)<8: continue
    k=(p[0],p[1],p[3]); m[k][int(p[4])]=float(p[6]); f[k][int(p[4])]=float(p[8])
    r=re.search(r'read ([\d.]+) compile ([\d.]+) (\S+)',l)
    if r: x[k].append((float(r.group(1)),float(r.group(2)),r.group(3)))
    elif '"message":"OK"' not in l: bad.append(l[:120])
print('bad answers',bad)
for mod in ('projects','trading'):
    k=('jvm','legend-engine',mod); print(mod,'legend-engine %.0f'%st.median(m[k].values()),[round(v) for _,v in sorted(m[k].items())],'fastest %.0f'%st.median(f[k].values()),'read/compile',x[k])
    for h in ('jvm','chrome'):
        for b in ('start','now','phase1'):
            k=(h,b,mod); print('  ',h,b,'%.0f'%st.median(m[k].values()),[round(v) for _,v in sorted(m[k].items())],'fastest %.0f'%st.median(f[k].values()),[round(v) for _,v in sorted(f[k].items())])
        print('   ',h,'phase1 against main by round',['%+.1f%%'%(100*(m[(h,'phase1',mod)][r]/m[(h,'now',mod)][r]-1)) for r in sorted(m[(h,"now",mod)])],'fastest',['%+.1f%%'%(100*(f[(h,'phase1',mod)][r]/f[(h,'now',mod)][r]-1)) for r in sorted(m[(h,"now",mod)])])
