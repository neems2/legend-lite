import sys,re
src=open('splitq.py').read().split("print('alike'")[0]
args=sys.argv[1:]; sys.argv=['x',args[0],args[1]]; exec(src)
whole=open(args[2]).read(); models={}
for part in re.split(r'^=== ',whole,flags=re.M)[1:]:
    n,_,b=part.partition('\n'); models[n]=b
def sql(t):
    if t is None: return 'NOT ASKED'
    m=re.search(r'statement=(.*?), slots',t); return m.group(1) if m else t
def sets(m,cls):
    out=[]; cur=None
    for l in models[m].split('###Mapping')[1].split('###')[0].split('\n'):
        a=re.match(r'\s*Mapping (r::\w+)',l)
        if a: cur=a.group(1); continue
        if re.match(r'\s*\*?'+re.escape(cls)+r'(?:\[(\w+)\])?(?: extends \[(\w+)\])?: (\w+)(.*)',l): out.append(cur+' '+l.strip()[:420])
    return out
for name in args[4:]:
    n=0
    for key in e:
        for m,q,x,y in e[key]:
            if m==name and (args[3] in (y or "")) and n<1:
                n+=1; print('##',m,q[:170]); 
                for s in sets(m,re.match(r'\|(r::\w+)',q).group(1)): print('   |',s)
                print('  was',sql(x)[:330]); print('  now',sql(y)[:420])
