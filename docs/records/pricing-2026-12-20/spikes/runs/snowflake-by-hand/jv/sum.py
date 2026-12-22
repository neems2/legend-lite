import json, sys
d=json.load(open(sys.argv[1])); base=sys.argv[2]
b=lambda xs: min((x[0] for x in xs if x[0] is not None), default=None)
ks=list(d[next(iter(d))])
big=[n for n in d if b(d[n][base])>=500]; small=[n for n in d if b(d[n][base])<500]
print(len(big),'over half a second:',{k:round(sum(b(d[n][k]) for n in big)/1000,1) for k in ks})
print(len(small),'under:',{k:round(sum(b(d[n][k]) for n in small)/1000,1) for k in ks})
for k in ks:
    worse=sorted(((b(d[n][k])-b(d[n][base]),n) for n in d),reverse=True)[:4]
    slow=sorted(((b(d[n][k]),n) for n in d),reverse=True)[:5]
    print(k,'most worse',worse,'slowest',slow)
print('errors', [(n,k,x[3]) for n in d for k in d[n] for x in d[n][k] if x[0] is None][:5])
