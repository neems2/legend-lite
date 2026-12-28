import re,sys
# res.py <file> <choice per conflict: o(urs) t(heirs) or a file with text>
f=sys.argv[1]; picks=sys.argv[2:]
s=open(f,encoding='utf-8').read()
pat=re.compile(r'<<<<<<< [^\n]*\n(.*?)=======\n(.*?)>>>>>>> [^\n]*\n',re.S)
n=len(pat.findall(s)); assert n==len(picks),(n,len(picks))
it=iter(picks)
def rep(m):
    c=next(it)
    return m.group(1) if c=='o' else m.group(2) if c=='t' else open(c,encoding='utf-8').read()
open(f,'w',encoding='utf-8').write(pat.sub(rep,s))
