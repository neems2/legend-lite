# the test methods of a file that use a word: name, lines, first use, and what follows it (assertion part), short
import re,sys
p,word=sys.argv[1],sys.argv[2]; lo=int(sys.argv[3]) if len(sys.argv)>3 else 0; hi=int(sys.argv[4]) if len(sys.argv)>4 else 10**9; full=len(sys.argv)>5
L=open(p).read().split('\n'); i=0; out=[]
starts=[k for k,l in enumerate(L) if re.match(r'    (private |public |static |final )*[\w<>\[\], .@]+ \w+\(.*',l) and not l.strip().startswith(('return','new','assert','@'))]
for n,s in enumerate(starts):
    e=next(k for k in range(s,len(L)) if L[k]=='    }')
    uses=[k for k in range(s,e) if word in L[k]]
    if uses: out.append((s,e,uses))
for s,e,u in out:
    if not lo<=s+1<=hi: continue
    name=re.search(r'(\w+)\(',L[s]).group(1); print(f'== {name} {s+1}-{e+1} uses {[k+1 for k in u]}')
    if full:
        for k in range(u[0],e):
            l=L[k].strip()
            if l and not l.startswith('//'): print('  ',l[:170])
