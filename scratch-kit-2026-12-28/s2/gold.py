# gold.py <test file> <out java> <report>: each test that reads a function through the Pure writer compares its typed code as text instead
import re,sys
src,out,rep=sys.argv[1:4]; L=open(src).read().split('\n')
W=['PureWriter','navCondBody(','ctorOf(','spine(','spineNames(','navStep(','synthCtor(']
keep=set(open(sys.argv[4]).read().split()) if len(sys.argv)>4 else set()
starts=[k for k,l in enumerate(L) if re.match(r'    (?:private |public |static |final )*(?:[\w<>\[\],.]+ )+\w+\([^;]*$',l) and not re.match(r'\s+(return|new|assert\w*|throw)\b',l)]
cuts=[]; R=open(rep,'w')
for s in starts:
    e=next(k for k in range(s,len(L)) if L[k]=='    }'); name=re.search(r'(\w+)\(',L[s]).group(1)
    istest=any('@Test' in L[k] for k in range(max(0,s-4),s))
    u=[k for k in range(s+1,e) if any(w in L[k] for w in W)]
    if not u or not istest or name in keep: 
        if u: R.write(f'## left alone: {name} {s+1}-{e+1} {"" if istest else "(helper)"}\n')
        continue
    c=u[0]
    # back to the start of the statement, then over the comment lines before it
    while not re.search(r'[;{}]\s*$',L[c-1].split('//')[0].rstrip() or ';') : c-=1
    m=re.search(r'(?:PureWriter\.\w+|navCondBody|ctorOf|spine|spineNames|navStep)\((\w+)',L[u[0]]) or re.search(r'synthCtor\((\w+), ("[^"]+")\)',L[u[0]])
    var=m.group(1) if m else '?'
    models=re.findall(r'NormalizedModel (\w+) =','\n'.join(L[s:c])); model=models[-1] if models else '?'
    k=c
    while L[k-1].strip().startswith('//') or not L[k-1].strip(): k-=1
    cuts.append((k,e,name,model,var)); R.write(f'== {name} {s+1}-{e+1} model {model} fn {var}\n')
    for x in range(k,e):
        t=L[x].strip()
        if t: R.write('   '+t+'\n')
N=[];at=0
for k,e,name,model,var in cuts:
    N+=L[at:k]+['',f'        assertWritten({model}, {var}, "@{name}@");']; at=e
N+=L[at:]
open(out,'w').write('\n'.join(N)); R.close(); print(len(cuts),'tests cut')
