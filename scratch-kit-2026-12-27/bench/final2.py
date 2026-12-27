import re,sys,statistics as st
cells={}
for line in open(sys.argv[1]):
    w=line.split()
    if len(w)<6 or w[0] not in("jvm","chrome"): continue
    host,build,door,model,round_=w[:5]
    m=re.search(r"median\s+([\d.]+)",line)
    if not m:
        cells.setdefault((host,build,door,model),[]).append(None); continue
    cells.setdefault((host,build,door,model),[]).append(float(m.group(1)))
for k in sorted(cells):
    v=[x for x in cells[k] if x is not None]
    print(*k, "rounds",len(cells[k]), "median", round(st.median(v),1) if v else None, "all", v)
