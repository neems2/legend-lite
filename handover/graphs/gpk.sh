cd /tmp/claude-0/s/062577429011/scratchpad
env LEGEND_LITE_TYPED_ANSWERS=/home/user/step2/engine-client/test/fixtures/typed-answers.json PYTHONPATH=/home/user/step2/python:/home/user/step2/python/tests LEGEND_LITE_LIBRARY=$PWD/lib2.so venv/bin/python -W ignore -c "
import os,time,unittest,psycopg,test_graphs_postgres as m
def up(): m.PORT=54329
m.setUpModule=up
c=m.OnPostgres; c.WORLDS=range($1); o=c.begins
def b(self,w):
    m.OnPostgres.worlds=os.getpid()*1000+m.OnPostgres.worlds%1000
    old=getattr(self,'database',None)
    o(self,w)
    if old:
        with psycopg.connect(host='127.0.0.1',port=54329,user='postgres',dbname='postgres',autocommit=True) as a: a.execute('drop database '+old+' with (force)')
c.begins=b
import collections,legend_lite._runs as R; K=collections.Counter()
q=c.landed_meanwhile
def lm(self,w,r,s):
    q(self,w,r,s); x=s[-1]; K['nothing' if x.endswith('nothing') else 'waited' if 'waited' in x else 'step' if 'before its' not in x else x.split(' ')[9]+' '+x.split(' ')[10] if False else 'landed']+=1
c.landed_meanwhile=lm
z=R._clashed
g=R.getattr if hasattr(R,'getattr') else getattr
def ga(o,n,*d):
    v=getattr(o,n,*d)
    if n=='raise_kind' and v=='PRODUCT_MOVED': K['rerun']+=1
    return v
R.getattr=ga
t=time.time(); r=unittest.main(module=m,argv=['x','OnPostgres'],exit=False).result; print('took',time.time()-t,'failed',len(r.failures),len(r.errors)); print(K)"
