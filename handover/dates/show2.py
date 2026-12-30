import json,re,collections
m=json.load(open('main/out2.json'))['out'];s=json.load(open('s1/out2.json'))['out']
short=lambda a: a[:170] if isinstance(a,str) else str(a)[:170]
last=None
def c(a,o): return 'refused' if isinstance(a,str) else 'same' if a==o else 'DIFF'
for k in m:
    n,q=k.split(' | '); a,o=m[k]; b,o2=s[k]
    if n!=last: print('##',n); last=n
    t=f"{c(a,o)}>{c(b,o)}"
    if o!=o2: t+=' DATASET DIFFERS'
    if isinstance(o,str): t+=' (dataset refused)'
    line=f"  {q}: {t}"
    if n=='table' or q in('B let','P let','nav b range','B if-empty') and n=='straight' : line+=f"\n      main {short(a)}\n      data {short(o)}\n      s1   {short(b)}"
    elif 'DIFF' in t: line+=f"\n      main {short(a)}\n      data {short(o)}"
    print(line)
