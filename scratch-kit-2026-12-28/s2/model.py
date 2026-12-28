import sys,re,glob
# model.py <model id> <assoc>: the mapping text of one random model, its mappings only, and the class of the association
S='/tmp/claude-0/s/042001204567/scratchpad/s6/fuzz/'
i=sys.argv[1]
for p in ('g901','g902','p-lines','p-rows'):
    t=open(S+p+'.txt',encoding='utf-8').read()
    k=t.find('=== '+i+'\n')
    if k<0: continue
    e=t.find('\n=== ',k+5); m=t[k:e]
    print('\n'.join(l for l in m.split('\n') if l.startswith('Association')))
    a=m.find('###Mapping'); b=m.find('###',a+10)
    print(m[a:b]); break
