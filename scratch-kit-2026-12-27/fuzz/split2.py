"""split2.py <A> <B>: the functions typed otherwise and the failures that differ, by what they were and are"""
import sys,re,collections
sys.argv=[sys.argv[0]]+sys.argv[1:]
src=open('split.py').read().split("for w,n in k.most_common()")[0]
exec(src)
def kind(t):
    if 'RAISED' not in t: return 'typed'
    t=t.split('RAISED ')[-1]
    return re.sub(r"'[^']*'|\d+|\[[^\]]*\]|\"[^\"]*\"",'#',t)[:120]
c=collections.Counter(); e={}
for m,t in ex['A FUNCTION OTHERWISE']:
    a,b=[x.strip()[2:] for x in t.split('\n')[1:]]
    key=(kind(a),kind(b)); c[key]+=1; e.setdefault(key,(m,t))
print('FUNCTIONS OTHERWISE')
for key,n in c.most_common(14): print(n,key[0],'=>',key[1],e[key][0])
c=collections.Counter(); e={}
for m,t in ex['FAILURES DIFFER']:
    for l in t.split('\n')[1:]:
        l=l.strip(); key=l[0]+' '+re.sub(r"'[^']*'|\d+|\[[^\]]*\]|r::\S+",'#',l[2:])[:130]
        c[key]+=1; e.setdefault(key,m)
print('FAILURES')
for key,n in c.most_common(40): print(n,key,e[key])
