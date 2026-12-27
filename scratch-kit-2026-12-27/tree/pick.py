import sys,re
"""pick.py <answers a> <answers b> <models> <out dir>: for each function whose tree differs, its model's text in a file; prints model<TAB>function"""
a,b,models,out=sys.argv[1:5]
def read(p):
    d={};cur=None
    for l in open(p,encoding='utf-8',errors='replace'):
        if l.startswith('== '): cur=l[3:].strip(); d[cur]=[]
        elif cur: d[cur].append(l.rstrip('\n'))
    return d
x,y=read(a),read(b); whole=open(models).read()
seen={}
for k in x:
    fa={l.split('\t')[0].strip().split('#')[0]:l for l in x[k] if re.match(r'  r::.*#\d+\t',l)}
    fb={l.split('\t')[0].strip().split('#')[0]:l for l in y.get(k,[]) if re.match(r'  r::.*#\d+\t',l)}
    d=[f for f in fa if fa[f]!=fb.get(f)]
    if d:
        i=whole.index('=== '+k+'\n'); j=whole.find('\n=== ',i+4); t=whole[i:j if j>0 else None].split('\n',1)[1]
        open(out+'/'+k+'.pure','w').write('\n'.join(l for l in t.split('\n') if not l.startswith('#Q ')))
        print(k+'\t'+' '.join(d))
