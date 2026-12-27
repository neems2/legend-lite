# ring.py <seed> <in> <out>: the random models, their views made to read each other
import random,re,sys
r=random.Random(int(sys.argv[1])); out=[]
def rewire(line):
    m=re.match(r'^(\s*View (\w+) \( )(.*)( \)\s*)$',line)
    if not m: return line
    head,name,body,tail=m.groups()
    clause=re.match(r'^((?:~\w+ (?:\([^)]*\) |\w+ )?|~distinct )*)(.*)$',body); pre,cols=clause.groups()
    parts=re.split(r', (?=\w+: )',cols); how=r.random(); to='V%d'%r.randrange(4)
    if how<0.45:      # the whole view reads another, or itself
        parts=[re.sub(r'\bT\d\.',to+'.',p) for p in parts]
        if r.random()<0.7: pre=re.sub(r'\bT\d\.',to+'.',pre)
    elif how<0.75:    # one column does, through a join
        i=r.randrange(len(parts)); c=parts[i].split(':')[0]; a=r.randrange(4); b=r.randrange(4)
        parts[i]='%s: @J_%d_%d | %s.%s'%(c,a,b,to,r.choice([c,'K','N']))
    elif how<0.9:     # one column is worked out from one
        i=r.randrange(len(parts)); c=parts[i].split(':')[0]
        parts[i]='%s: %s'%(c,r.choice(['plus(%s.N, 1)','max(%s.N)','concat(%s.S, \'x\')'])%to)
    return head+pre+', '.join(parts)+tail
for l in open(sys.argv[2]): out.append(rewire(l.rstrip('\n'))+'\n' if ' View V' in l or l.lstrip().startswith('View V') else l)
open(sys.argv[3],'w').writelines(out)
