import re,sys
"""same.py <answers> [chars]: the queries whose two texts differ and whose rows were the same: where they differ"""
answers=sys.argv[1]; w=int(sys.argv[2]) if len(sys.argv)>2 else 150
src=open('judge.py').read().split('kinds=collections.Counter()')[0]
exec(src)
def norm(t):
    m={}
    return re.sub(r'\b(t\d+|__s_\w+|__route\w*|ID_\d+|S_\d+|__let\d+)\b',lambda x:m.setdefault(x.group(0),'#%d'%len(m)),t)
n=0; same=0
for l in open(answers):
    f=l.rstrip('\n').split('\t')
    if len(f)<6 or f[5]!='same rows': continue
    a,b=norm(lean(sql(f[3]))[0]),norm(lean(sql(f[4]))[0])
    if a==b: same+=1; continue
    n+=1
    i=next((i for i,(p,q) in enumerate(zip(a,b)) if p!=q),min(len(a),len(b)))
    mark=[m.start() for m in re.finditer("GAPMARK|778899",b)]
    print('%2d %s %s %s | mark in was: %d'%(n,f[0],'A' if 'THOUGH' in f[1] else 'O',f[2][:90],len(mark)))
    print('      now',a[max(0,i-60):i+w]); print('      was',b[max(0,i-60):i+w])
    if mark: print('      mark at',b[max(0,mark[0]-170):mark[0]+20])
print(n,'differ;',same,'the same but for numbering')
