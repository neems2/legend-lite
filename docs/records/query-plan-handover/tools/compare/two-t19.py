# two.py <name> <classes a> <classes b> [show]: the small set x/<name>.tsv on both builds (roads compared on b), outcomes compared
import subprocess,sys,collections,os
S='/tmp/claude-0/s/729287805208/scratchpad/'
name,a,b=sys.argv[1:4]
def run(v,both):
    env=dict(os.environ)
    if both: env['BOTH']='1'
    out=subprocess.run(['bash',S+'t18/swap.sh',v,S+'t19/x/'+name+'.pure',S+'t19/x/'+name+'.tsv','true'],capture_output=True,text=True,env=env,errors='replace').stdout
    res=[]; q=None; road=''; got=None
    for l in out.split('\n'):
        p=l.split('\t')
        if p[0]=='Q':
            if q: res.append((q,road,got))
            q=p[2]; road=''; got=None
        elif p[0]=='ROAD' and not road: road=p[1]+'|'+(p[3] if len(p)>3 else '')
        elif p[0] in ('SQL','ERR'): got=p[0]+' '+p[1]
    if q: res.append((q,road,got))
    return res
ra=run(a,False); rb=run(b,True)
tot=collections.Counter(); left=collections.Counter()
for (q,roada,ga),(_,roadb,gb) in zip(ra,rb):
    tot['all']+=1
    wa=roada.split('|')[0]; wb=roadb.split('|')[0]
    if str(gb).startswith('SQL'): tot['written']+=1
    if wa=='FOLD' and wb!='FOLD': tot['moved']+=1
    if wb=='FOLD': left[roadb.split('|')[1]]+=1
    if ga!=gb:
        tot['differ']+=1; print('DIFF',roada,'->',roadb,'\n   ',q[:330],'\n   A',str(ga)[:260],'\n   B',str(gb)[:260])
print(dict(tot)); print('left',left.most_common(10))
