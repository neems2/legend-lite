# cmp0.py (neither build compares its roads: the product's setting)
# cmp.py <classes a> <classes b> <file list or 'listcols'> : each question on both builds (roads compared on b); outcomes compared
import subprocess,glob,collections,sys,os
S='/tmp/claude-0/s/729287805208/scratchpad/'
a,b=sys.argv[1:3]
if sys.argv[3]=='listcols':
    names=set(l.split('\t')[0] for l in open(S+'t17/wa-fold.tsv') if l.split('\t')[3]=='step Project')
    files=[t for t in sorted(glob.glob(S+'t17/wa/*.tsv')) if any(l.split('\t')[0] in names for l in open(t))]
else:
    files=[l.strip() for l in open(sys.argv[3]) if l.strip()]
def run(v,t,both):
    env=dict(os.environ)
    if both: env['BOTH']='1'
    out=subprocess.run([S+('t18/swap.sh' if os.path.basename(t).startswith('tds') else 't17/one.sh'),v,t[:-4]+'.pure',t,'true'],capture_output=True,text=True,env=env).stdout
    res=[]; q=None; road=''; got=None
    for l in out.split('\n'):
        p=l.split('\t')
        if p[0]=='Q':
            if q: res.append((q,road,got))
            q=(p[1],p[2]); road=''; got=None
        elif p[0]=='ROAD' and not road: road=p[1]+'|'+(p[3] if len(p)>3 else '')
        elif p[0] in ('SQL','ERR'): got=p[0]+' '+p[1]
    if q: res.append((q,road,got))
    return res
tot=collections.Counter(); moved=collections.Counter(); left=collections.Counter(); bad=[]
for t in files:
    ra=run(a,t,False); rb=run(b,t,False)
    for (qa,roada,ga),(qb,roadb,gb) in zip(ra,rb):
        wa=roada.split('|')[0]; wb=roadb.split('|')[0]
        tot['all']+=1; tot['written' if str(gb).startswith('SQL') else 'refused']+=1
        if wb and wb!='FOLD' and str(gb).startswith('SQL'): tot['planned']+=1
        if wa=='FOLD' and wb!='FOLD': moved[roada.split('|')[1]]+=1
        if wb=='FOLD': left[roadb.split('|')[1]]+=1
        if ga!=gb:
            tot['differ']+=1; tot[str(ga)[:3]+'->'+str(gb)[:3]]+=1; bad.append((os.path.basename(t),qa[0],qa[1],roada,roadb,ga,gb))
print(dict(tot)); print('moved',dict(moved)); print('left',left.most_common(12))
open(S+"t19/gen/bad0.tsv","w").write("".join("\t".join(str(y) for y in x)+"\n" for x in bad))
for x in bad[:int(sys.argv[4]) if len(sys.argv)>4 else 6]:
    print('==',x[0],x[1],'|',x[3],'->',x[4]); print('   ',x[2][:200]); print('   A',str(x[5])[:700]); print('   B',str(x[6])[:700])
