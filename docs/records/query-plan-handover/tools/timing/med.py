import sys,statistics
q,out,a,b=sys.argv[1:5]
rows={a:[],b:[]}
for l in open(out):
    p=l.rstrip('\n').rstrip('\t').split('\t')
    if p[0] in rows:
        try: rows[p[0]].append([float(x) for x in p[1:]])
        except ValueError: print("bad", l[:200])
names=[l.split('\t')[0] for l in open(q) if l.strip()]
for i,n in enumerate(names):
    xa=[r[i] for r in rows[a]]; xb=[r[i] for r in rows[b]]
    ma,mb=statistics.median(xa),statistics.median(xb)
    print(f"{n}\tmedian {ma:.1f} -> {mb:.1f} ({(mb/ma-1)*100:+.0f}%)\tmin {min(xa):.1f} -> {min(xb):.1f} ({(min(xb)/min(xa)-1)*100:+.0f}%)\tspread {a} {(max(xa)/min(xa)-1)*100:.0f}% {b} {(max(xb)/min(xb)-1)*100:.0f}%")
