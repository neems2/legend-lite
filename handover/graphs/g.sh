cd /tmp/claude-0/s/062577429011/scratchpad
N=$1 M=${2:-test_graphs.OnFiles}
env LEGEND_LITE_TYPED_ANSWERS=/home/user/step2/engine-client/test/fixtures/typed-answers.json PYTHONPATH=/home/user/step2/python:/home/user/step2/python/tests LEGEND_LITE_LIBRARY=$PWD/lib2.so venv/bin/python -W ignore -c "
import sys,time,unittest,$(echo $M|cut -d. -f1) as m
c=getattr(m,'$(echo $M|cut -d. -f2)'); c.WORLDS=range($N)
t=time.time(); r=unittest.main(module=m,argv=['x','$(echo $M|cut -d. -f2)'],exit=False).result; print('took',time.time()-t,'failed',len(r.failures),len(r.errors))"
