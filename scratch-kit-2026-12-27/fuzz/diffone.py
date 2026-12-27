import re,difflib,sys
pre,a,b,m=sys.argv[1:5]
def load(p):
    out={}; cur=None
    for l in open(p,errors='replace'):
        x=re.match(r'^=+\s*('+pre+r'_\d+)',l)
        if x: cur=x.group(1); out[cur]=[]
        elif cur: out[cur].append(l.rstrip('\n'))
    return out
A,B=load(a)[m],load(b)[m]; sa,sb=set(A),set(B)
x=[l for l in A if l not in sb]; y=[l for l in B if l not in sa]; print(len(x),'lines /',len(y),'lines differ')
for l in x[:3]:
    k=re.findall(r"withheld=\[.{0,500}|reason='[^']*(?:'[^,]*')*[^']*'",l); print(' was:',' '.join(k)[:420] or re.sub(r'\s+',' ',l)[:200])
for l in y[:3]:
    k=re.findall(r"withheld=\[.{0,500}|reason='[^']*(?:'[^,]*')*[^']*'",l); print(' now:',' '.join(k)[:420] or re.sub(r'\s+',' ',l)[:200])
for p,q in zip(x,y):
    ta=re.split(r'(?<=[,(\[])',p); tb=re.split(r'(?<=[,(\[])',q)
    d=[t for t in difflib.unified_diff(ta,tb,lineterm='',n=0) if t[0] in '+-' and t[:3] not in('+++','---')]
    print(len(d),' '.join(d)[:600])
