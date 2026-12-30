import json,sys
D='s1c'; tot=0
def cls(x): return 'refused' if isinstance(x,str) else 'rows'
for f in ('out.json','out2.json','out3.json','out4.json','out5.json','out6.json','out7.json','out8.json','out10.json','out11.json'):
    m=json.load(open('main/'+f));s=json.load(open(D+'/'+f)); m=m.get('out',m); s=s.get('out',s)
    n=0;diff=[]
    for k in m:
        a,b=m[k],s[k]
        if f in('out.json','out2.json'): a,b=a[0],b[0]
        n+=1
        if a!=b: diff.append((k,a,b))
    print('##',f,n,'asked',len(diff),'differ')
    for k,a,b in diff: print('  ',k,'\n      main',str(a)[-230:],'\n      now ',str(b)[-230:])
