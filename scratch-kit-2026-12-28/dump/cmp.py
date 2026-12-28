import sys
S='/tmp/claude-0/s/042001204567/scratchpad/s6/dump/'
def rd(p):
    d={}
    for l in open(S+p+'/code.tsv'): k,_,v=l.rstrip('\n').partition('\t'); d.setdefault(k,[]).append(v)
    return d
a,b=rd(sys.argv[1]),rd(sys.argv[2]); print('main',len(a),'new',len(b),'only main',len(set(a)-set(b)),'only new',len(set(b)-set(a)))
same=sum(a[k]==b[k] for k in a if k in b); diff=[k for k in a if k in b and a[k]!=b[k]]; print('same',same,'other',len(diff))
for k in diff[:int(sys.argv[3])]: print('##',k,'\n  main',a[k][0][:700],'\n  new ',b[k][0][:700])
for k in sorted(set(b)-set(a))[:int(sys.argv[4])]: print('+',k,b[k][0][:300])
for k in sorted(set(a)-set(b))[:int(sys.argv[4])]: print('-',k,a[k][0][:300])
