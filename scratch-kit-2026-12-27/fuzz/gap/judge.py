"""judge.py <answers> [shown]: RandomGaps' answers, two SQL texts taken as one where they differ in left joins alone that
nothing reads, and in how their tables are numbered."""
import collections,re,sys
STOP=(' LEFT OUTER JOIN ',' INNER JOIN ',' JOIN ',' WHERE ',' GROUP BY ',' ORDER BY ',' UNION ALL ',' UNION ',' HAVING ',' LIMIT ',' QUALIFY ')
def upto(s,i):
    """where the clause at i ends: the next one's keyword at its depth, or the parenthesis that closes it"""
    depth=0; quoted=False
    while i<len(s):
        c=s[i]
        if c=="'": quoted=not quoted
        elif not quoted:
            if c=='(': depth+=1
            elif c==')':
                if depth==0: return i
                depth-=1
            elif depth==0 and c==' ' and any(s.startswith(k,i) for k in STOP): return i
        i+=1
    return i
def lean(s):
    again=True; dropped=[]
    while again:
        again=False
        for m in re.finditer(r' LEFT OUTER JOIN ',s):
            j=m.end()
            k=j
            if s[k]=='(':
                k=upto(s,k+1)+1
            a=re.match(r'\S* ?AS (t\d+|\w+) ON ',s[k:].lstrip()) 
            lead=len(s[k:])-len(s[k:].lstrip())
            if not a: continue
            alias=a.group(1); end=upto(s,k+lead+a.end())
            rest=s[:m.start()]+s[end:]
            if not re.search(r'\b%s\b'%re.escape(alias),rest):
                dropped.append(s[m.start():end]); s=rest; again=True; break
    s=re.sub(r'\s+\)',')',re.sub(r'\(\s+','(',s))
    names={}
    s=re.sub(r'\bt\d+\b',lambda m: names.setdefault(m.group(0),'t%d'%len(names)),s)
    return s,dropped
def sql(t):
    m=re.search(r'statement=(.*?), slots',t)
    return m.group(1) if m else t
def rest(t):
    return t.split('statement=')[0]
kinds=collections.Counter(); shown=collections.defaultdict(list); lines=[]
for l in open(sys.argv[1]):
    f=l.rstrip('\n').split('\t')
    if len(f)<5: kinds[f[1]]+=1; lines.append(f); continue
    name,kind,q,now,was=f[:5]; ran=f[5] if len(f)>5 else ''
    if kind in ('ANSWERED THOUGH IT READS THE LINE','ANSWERS OTHERWISE'):
        a,da=lean(sql(now)); b,db=lean(sql(was))
        if a==b and rest(now)==rest(was): kind='answers alike but for joins nothing reads'
        elif ran=='same rows': kind='answers alike when run: '+kind.lower()
        elif ran.startswith('CANNOT'): kind='CANNOT RUN: '+kind
    kinds[kind]+=1; shown[kind].append((name,q,now,was))
for k,n in kinds.most_common(): print('%6d %s'%(n,k))
if len(sys.argv)>2:
    for k in shown:
        if k.isupper() or sys.argv[2]==k:
            for name,q,now,was in shown[k][:int(sys.argv[3]) if len(sys.argv)>3 else 3]:
                print('===',k,name,q); print('  now',lean(sql(now))[0][:700]); print('  was',lean(sql(was))[0][:700])
