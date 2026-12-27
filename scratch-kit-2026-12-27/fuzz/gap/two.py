import re,sys
whole=open(sys.argv[1]).read(); M={}
for p in re.split(r'^=== ',whole,flags=re.M)[1:]:
    n,_,b=p.partition('\n'); M[n.strip()]=b
b=M[sys.argv[2]]; cur=None
for l in b.split('\n'):
    a=re.match(r'\s*Mapping (r::\w+)',l)
    if a: cur=a.group(1)
    if re.search(sys.argv[3],l): print('  ',cur,l.strip()[:int(sys.argv[4])])
