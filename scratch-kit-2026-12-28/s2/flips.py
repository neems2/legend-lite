import sys,re
# flips.py <a> <b> <files...>: queries and functions that answer in one build and are refused in the other
S='/tmp/claude-0/s/042001204567/scratchpad/s6/fuzz/'
a,b=sys.argv[1:3]
def load(p):
    out={};m=None;n={}
    for l in open(p,encoding='utf-8',errors='replace'):
        l=l.rstrip('\n')
        if l.startswith('== '): m=l; n={}; continue
        if '\t' in l:
            k,v=l.split('\t',1); n[k]=n.get(k,0)+1; out[(m,k,n[k])]=v
        elif re.match(r'\s+(LITE|PURE|ENGINE|tolerant|strict)\b',l): out[(m,l.split(':')[0].strip(),1)]=l.split(':',1)[1].strip()
    return out
bad=re.compile(r'(Exception|RAISED|THREW|Error)\b')
for f in sys.argv[3:]:
    x,y=load(S+f+'.'+a),load(S+f+'.'+b)
    flips=[(k,x.get(k),y.get(k)) for k in x if k in y and bool(bad.search(x[k]))!=bool(bad.search(y[k]))]
    other=[(k,x[k],y[k]) for k in x if k in y and x[k]!=y[k] and not bad.search(x[k]) and not bad.search(y[k])]
    gone=[k for k in x if k not in y]; new=[k for k in y if k not in x]
    print(f, len(x),'answers;',len(flips),'answered in one and refused in the other;',len(other),'answered otherwise;',len(gone),'gone;',len(new),'new', 'of which refused', sum(1 for k in new if bad.search(y[k])))
    for k,p,q in (flips+other)[:12]: print('   ',k[0][:60],'|',k[1][:90],'\n        A:',p[:260],'\n        B:',q[:260])
    for k in gone[:4]: print('    gone',k[0][:50],k[1][:90],'|',x[k][:160])
    for k in [k for k in new if not bad.search(y[k])][:4]: print('    new answered',k[0][:50],k[1][:90],'|',y[k][:160])
