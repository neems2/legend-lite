import sys,re
"""one.py <models> <answers> <name> [kind] [n]: a model's mapping and the queries of a kind"""
models,answers,name=sys.argv[1:4]; kind=sys.argv[4] if len(sys.argv)>4 else None; n=int(sys.argv[5]) if len(sys.argv)>5 else 2
whole=open(models).read(); i=whole.index('=== '+name+'\n'); j=whole.find('\n=== ',i); gap=whole[i:j].split('=-=')[0]
for l in gap.split('\n'):
    if l.startswith(('Class','Assoc')): print(l[:220])
    elif re.match(r'  (Join O|Filter G|Filter X|View V\d.*chr)',l): print(l[:240])
print('\n'.join(l[:640] for l in gap.split('###Mapping')[1].split('###Conn')[0].split('\n') if l.strip() and l not in '()' and 'EnumerationMapping em {' not in l))
src=open('judge.py').read().split('kinds=collections.Counter()')[0]; exec(src)
k=0
for l in open(answers):
    f=l.rstrip('\n').split('\t')
    if f[0]==name and len(f)>4 and (not kind or kind in f[1]):
        k+=1
        if k>n: break
        print('Q',f[1],f[2]); print('  now',lean(sql(f[3]))[0][:900]); print('  was',lean(sql(f[4]))[0][:900]); print('  ',f[5][:260] if len(f)>5 else '')
