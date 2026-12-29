# jcmp.py <main.txt> <new.txt> [n]: what each edition's compile refuses, main's against another build's; every change by its form, with n examples
import sys,re,collections
def load(p):
    out=collections.OrderedDict(); k=None
    for l in open(p,errors='replace'):
        l=l.rstrip('\n')
        if l.startswith(' '): out[k].append(l.strip())
        elif l: k=l; out.setdefault(k,[])
    return out
a,b=load(sys.argv[1]),load(sys.argv[2]); n=int(sys.argv[3]) if len(sys.argv)>3 else 1
norm=lambda t:re.sub(r"\b(s|A|p|x|n)\d+\b",r"\1_",re.sub(r"'[^']*'","'_'",re.sub(r"\b\w+(::[\w$]+)+","_",t)))[:150]
forms=collections.Counter(); ex=collections.defaultdict(list); same=0
for k in list(a)+[k for k in b if k not in a]:
    x,y=a.get(k,[]),b.get(k,[])
    if x==y: same+=1; continue
    cx,cy=collections.Counter(x),collections.Counter(y)
    if set(x)==set(y): f='told a different number of times: '+'; '.join(sorted({f'{cx[t]} -> {cy[t]} {norm(t)}' for t in cx if cx[t]!=cy[t]})) or 'order'
    else: f='GONE '+' | '.join(sorted({norm(t) for t in cx if t not in cy}))+'   NEW '+' | '.join(sorted({norm(t) for t in cy if t not in cx}))
    f=re.sub(r'\d+ -> 1','n -> 1',f); forms[f]+=1; ex[f].append(k)
print(same,'same;',sum(forms.values()),'differ')
for f,c in forms.most_common(): print(c,f[:420]); [print('      ',e) for e in ex[f][:n]]
