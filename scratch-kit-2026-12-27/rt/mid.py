import re,sys,difflib
def read(p):
    s=open(p,encoding='utf-8',errors='replace').read()
    s=re.sub(r' withheld=\w*:?\[[^\]]*\],','',s)
    out={};k=None
    for l in s.split('\n'):
        if l.startswith('== '): k=l[3:]; out[k]=[]; continue
        out.setdefault(k,[]).append(l.strip())
    return out
a,b=read(sys.argv[1]),read(sys.argv[2])
w=int(sys.argv[3]) if len(sys.argv)>3 else 200
kinds={}
for k in b:
    if a.get(k)==b[k]: continue
    x,y=a.get(k,[]),b[k]
    parts=[]
    sm=difflib.SequenceMatcher(None,x,y,autojunk=False)
    for t,i1,i2,j1,j2 in sm.get_opcodes():
        if t=='equal': continue
        xs,ys=x[i1:i2],y[j1:j2]
        for l in xs:
            m=[z for z in ys if 'MappingDefinition(' in l and z.split(' ')[0]==l.split(' ')[0]]
            if m:
                z=m[0]; ys=[q for q in ys if q is not z]
                p=0
                while p<min(len(l),len(z)) and l[p]==z[p]: p+=1
                e=0
                while e<min(len(l),len(z))-p and l[-1-e]==z[-1-e]: e+=1
                parts.append('  ~ %s: {%s} => {%s}'%(l.split(' ')[0],l[max(0,p-25):len(l)-e][:w],z[max(0,p-25):len(z)-e][:w]))
            else: parts.append('  - '+l[:w])
        for l in ys: parts.append('  + '+l[:w])
    kinds.setdefault('\n'.join(parts),[]).append(k)
for p,ks in kinds.items(): print('##',', '.join(ks)); print(p)
