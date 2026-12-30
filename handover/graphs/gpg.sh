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
t=time.time(); r=unittest.main(module=m,argv=['x','OnPostgres'],exit=False).result; print('took',time.time()-t,'failed',len(r.failures),len(r.errors))"
