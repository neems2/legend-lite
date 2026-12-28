"""reach.py <classes> <entry regex> [verbose]: the lookups of the model by name that code reachable from the entries makes, by method.
Reads `javap -v -p` of the normalizer's classes; a lambda body belongs to the method that makes it."""
import re,subprocess,sys,os,collections
cl,entry=sys.argv[1],re.compile(sys.argv[2])
J=os.environ['J']
d=cl+'/com/legend/normalizer'
files=sorted(d+'/'+f for f in os.listdir(d) if f.endswith('.class'))
out=subprocess.run([J+'/javap','-v','-p']+files,capture_output=True,text=True).stdout
calls=collections.defaultdict(set); look=collections.defaultdict(collections.Counter)
cls=None; meth=None; boots=[]; cur={}
LOOK=re.compile(r'com/legend/compiler/(ModelBuilder|KnowledgeLayer|RelationalArrayRules)\.(\w+)')
pend=[]
def key(c,m): return c.split('/')[-1]+'.'+m
for l in out.split('\n'):
    if l.startswith('Classfile '): 
        cls=l.split('/com/')[1]; cls='com/'+cls[:-6]; meth=None; inboot=False; pend=[]
        continue
    if cls is None: continue
    m=re.match(r'^  (?! )(.*)\((.*)\)( throws .*)?;$',l)
    if m and not l.startswith('    '):
        n=m.group(1).split(' ')[-1]
        meth='<init>' if '.' in n else n
        continue
    if l.strip()=='static {};': meth='<clinit>'; continue
    if l.startswith('BootstrapMethods:'): inboot=True; bi=-1; continue
    m=re.search(r'// (Interface)?Method ([\w/$]+)?\.?"?([\w$<>]+)"?:',l)
    if meth and re.match(r'^\s+\d+: invoke',l):
        if 'invokedynamic' in l:
            i=int(re.search(r'#(\d+):',l.split('InvokeDynamic')[1]).group(1)); pend.append((meth,i)); continue
        x=re.search(r'// (?:Interface)?Method (.*?):',l).group(1).replace('"','')
        owner,name=x.rsplit('.',1) if '.' in x else (cls,x)
        t=LOOK.match(owner+'.'+name)
        if t: look[key(cls,meth)][t.group(1)+'.'+name]+=1
        elif owner.startswith('com/legend/normalizer/'): calls[key(cls,meth)].add(key(owner,name))
        continue
    if inboot:
        m=re.match(r'^\s+(\d+): #',l)
        if m: bi=int(m.group(1)); continue
        m=re.search(r'REF_\w+ ([\w/$]+)\."?([\w$<>]+)"?:',l)
        if m:
            for (mm,i) in pend:
                if i==bi:
                    o,nm=m.group(1),m.group(2)
                    t=LOOK.match(o+'.'+nm)
                    if t: look[key(cls,mm)][t.group(1)+'.'+nm]+=1
                    elif o.startswith('com/legend/normalizer/'): calls[key(cls,mm)].add(key(o,nm))
seen=set(); st=[k for k in set(calls)|set(look) if entry.search(k)]; via={k:None for k in st}
print('entries',sorted(st)[:12])
while st:
    k=st.pop()
    if k in seen: continue
    seen.add(k)
    for n in calls.get(k,()):
        if n not in via: via[n]=k
        st.append(n)
tot=0
for k in sorted(look):
    if k in seen:
        c=sum(look[k].values()); tot+=c
        p=[];x=k
        while x and len(p)<7: p.append(x); x=via.get(x)
        print('%2d %-48s %s'%(c,k,dict(look[k])), ('  <- '+' <- '.join(p[1:]) if len(sys.argv)>3 else ''))
print('reachable methods',len(seen),'lookups',tot,'of',sum(sum(c.values()) for c in look.values()))
