# applyci.py <ci dir> <root>: each generated list a CI run found out of date, brought to what the run gave ('<'), the pinned lines ('>') checked first
import sys,re,glob
D,O=sys.argv[1],sys.argv[2]; done=set()
for l in sorted(glob.glob(D+'/*/bazel-testlogs/**/update_*_test/test.log',recursive=True)):
    s=open(l,errors='replace').read(); m=re.search(r'^@@//(\S*?):(\S+) is out of date',s,re.M)
    if not m: continue
    f=O+'/'+(m[1]+'/' if m[1] else '')+m[2]
    if f in done: continue
    done.add(f); P=open(f,errors='surrogateescape').read(); end=P.endswith('\n'); L=P.split('\n')
    if end: L.pop()
    body=re.split(r'-{70,}\n',s,maxsplit=1)[1].split('\n'); H=[]; h=None
    for x in body:
        k=re.fullmatch(r'(\d+)(?:,(\d+))?([acd])(\d+)(?:,(\d+))?',x)
        if k: h=[k[3],int(k[4]),int(k[5] or k[4]),[],[]]; H.append(h)
        elif h and x[:2] in ('< ','<'): h[3].append(x[2:])
        elif h and x[:2] in ('> ','>'): h[4].append(x[2:])
        elif x!='---' and not x.startswith('\\'): h=None
    for op,a,b,new,old in reversed(H):
        # 'c': pinned a..b are replaced; 'd' (only in the run): inserted after pinned a; 'a' (only pinned): removed
        if op=='d': L[a:a]=new
        else:
            assert L[a-1:b]==old,(f,a,b,L[a-1:b][:1],old[:1]); L[a-1:b]=new
    open(f,'w',errors='surrogateescape').write('\n'.join(L)+('\n' if end else '')); print(len(H),'hunks',f[len(O)+1:])
