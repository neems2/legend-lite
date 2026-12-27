import re,sys,difflib
def read(p):
    s=open(p,encoding='utf-8',errors='replace').read()
    return re.sub(r' withheld=\w*:?\[[^\]]*\],','',s).split('\n')
a,b=read(sys.argv[1]),read(sys.argv[2])
w=int(sys.argv[3]) if len(sys.argv)>3 else 260
sm=difflib.SequenceMatcher(None,a,b,autojunk=False)
# which case a line is in: the nearest line above without leading blanks
def case(ls,i):
    while i>=0 and (ls[i].startswith(' ') or not ls[i]): i-=1
    return ls[i][:90] if i>=0 else '-'
last=None
for tag,i1,i2,j1,j2 in sm.get_opcodes():
    if tag=='equal': continue
    c=case(b,j1 if j1<len(b) else len(b)-1)
    if c!=last: print('##',c); last=c
    for l in a[i1:i2]: print('  -',l.strip()[:w])
    for l in b[j1:j2]: print('  +',l.strip()[:w])
