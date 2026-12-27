import sys,re
models,answers,name,kind=sys.argv[1:5]; n=int(sys.argv[5]) if len(sys.argv)>5 else 1
whole=open(models).read()
i=whole.index('=== '+name+'\n'); j=whole.find('\n=== ',i); text=whole[i:j]
gap=text.split('=-=')[0]
print('\n'.join(l[:200] for l in gap.split('###Relational')[0].split('\n') if l.startswith('Class') or l.startswith('Assoc')))
for l in gap.split('\n'):
    if 'chr(' in l and '###' not in l and not l.strip().startswith('*') : print('GAP ',l[:700])
print(gap.split('###Mapping')[1].split('###Conn')[0][:int(sys.argv[6]) if len(sys.argv)>6 else 2500])
k=0
for l in open(answers):
    f=l.rstrip('\n').split('\t')
    if f[0]==name and f[1]==kind:
        k+=1
        if k>n: break
        st=lambda t: re.sub(r'.*?statement=(.*?), slots.*',r'\1',t) if 'statement=' in t else t
        print(f[2]); print('  now',st(f[3])[:900]); print('  was',st(f[4])[:900])
