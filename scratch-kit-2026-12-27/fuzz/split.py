"""split.py <answers A> <answers B> [show]: two builds' answers of the same models, by kind of difference"""
import re,sys,collections
def load(p):
    out={};cur=None
    for l in open(p,errors='replace'):
        m=re.match(r'^=+\s*(\S+)',l)
        if m: cur=m.group(1); out[cur]=[]
        elif cur: out[cur].append(re.sub(r' withheld=\w*:?\[[^\]]*\],','',l.rstrip('\n')))
    return out
A,B=load(sys.argv[1]),load(sys.argv[2]); show=sys.argv[3] if len(sys.argv)>3 else None
def parts(ls):
    fn,md,other={}, {}, []
    for l in ls:
        t=l.strip()
        m=re.match(r'(\S+?)#(\d+)\t(.*)',t)
        if m: fn[m.group(1)+'#'+m.group(2)]=m.group(3)
        elif ' MappingDefinition(' in t: md[t.split(' ')[0]]=t
        else: other.append(t)
    return fn,md,other
k=collections.Counter(); ex=collections.defaultdict(list)
def add(w,m,t):
    k[w]+=1; ex[w].append((m,t))
for m in A:
    if A[m]==B.get(m): k['same']+=1; continue
    fa,ma,oa=parts(A[m]); fb,mb,ob=parts(B[m]); before=sum(k.values())
    if oa!=ob: add('FAILURES DIFFER',m,'\n      '.join(['']+['- '+x[:260] for x in oa if x not in ob]+['+ '+x[:260] for x in ob if x not in oa]))
    for f in sorted(set(fa)|set(fb)):
        x,y=fa.get(f),fb.get(f)
        if x==y: continue
        if x is None: add('a function more, '+('refused: '+re.sub(r"'[^']*'|\d+",'#',y.split('is not supported: ')[-1])[:70] if 'RAISED' in y else 'typed'),m,f+' '+y[:300])
        elif y is None: add('A FUNCTION LESS',m,f+' '+x[:300])
        else: add('A FUNCTION OTHERWISE',m,f+'\n      - '+x[:260]+'\n      + '+y[:260])
    for f in sorted(set(ma)|set(mb)):
        x,y=ma.get(f,''),mb.get(f,'')
        if x==y: continue
        bx=re.findall(r"functionFqn='([^']*)'",x); by=re.findall(r"functionFqn='([^']*)'",y)
        px=dict(re.findall(r"([^\s{]\S*)=Withheld\(reason='(.*?)', feature=",x)); py=dict(re.findall(r"([^\s{]\S*)=Withheld\(reason='(.*?)', feature=",y))
        if [b for b in bx if b not in by]: add('A BINDING LESS',m,str([b for b in bx if b not in by]))
        if [b for b in by if b not in bx]: add('a binding more',m,str([b for b in by if b not in bx]))
        gone=[q for q in px if q not in py]; new=[q for q in py if q not in px]; ch=[q for q in px if q in py and px[q]!=py[q]]
        if gone: add('a reason less',m,str([(q,px[q][:120]) for q in gone]))
        if new: add('a reason more: '+('by set' if all('[' in q for q in new) else 'BY CLASS'),m,str([(q,py[q][:120]) for q in new]))
        if ch: add('A REASON OTHERWISE',m,'\n      '.join(q+': '+px[q][:200]+' => '+py[q][:200] for q in ch))
for w,n in k.most_common(): print('%5d %s'%(n,w))
if show:
    for w in ex:
        if show in w:
            for m,t in ex[w][:int(sys.argv[4]) if len(sys.argv)>4 else 4]: print('##',w,m,t)
