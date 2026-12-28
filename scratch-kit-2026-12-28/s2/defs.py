import re,sys,collections
L=open(sys.argv[1]).read().split('\n'); c=collections.Counter(); ex={}
for k,l in enumerate(L):
    m=re.search(r'assertWritten\((\S+), (\S+), "@(\w+)@"',l)
    if not m: continue
    mod,var,name=m.groups(); j=k
    while not re.match(r'    \S',L[j]): j-=1
    body='\n'.join(L[j:k]); d=re.findall(r'(?:FunctionDefinition|AppliedFunction|var) '+re.escape(var)+r'\s*=\s*([^;]*);',body)
    key=(mod,re.sub(r'\s+',' ',d[-1])[:110] if d else '-- none: '+var); c[key]+=1; ex.setdefault(key,[]).append(name)
for k,n in c.most_common(): print(n,k,ex[k][:3])
