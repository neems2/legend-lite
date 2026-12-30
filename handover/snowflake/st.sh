cd /tmp/claude-0/s/062577429011/scratchpad
env LEGEND_LITE_TYPED_ANSWERS=/home/user/step2/engine-client/test/fixtures/typed-answers.json PYTHONPATH=/home/user/step2/python:/home/user/step2/python/tests LEGEND_LITE_LIBRARY=$PWD/lib2.so venv/bin/python -W ignore -c "
import unittest,psycopg,sys
import test_teams, test_teams_postgres as m
def up():
    m.PORT=54329
    with psycopg.connect(host='127.0.0.1',port=54329,user='postgres',dbname='postgres',autocommit=True) as a:
        for i in range(1,40): a.execute(f'drop database if exists shared{i} with (force)')
        for t in m.TEAMS:
            if not a.execute('select 1 from pg_roles where rolname=%s',[t]).fetchone(): a.execute('create role '+t+' login')
m.setUpModule=up
unittest.main(module=m,argv=['x'],exit=False); unittest.main(module=test_teams,argv=['x'],exit=False)"
