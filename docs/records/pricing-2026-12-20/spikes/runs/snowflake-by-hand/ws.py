import sys, os
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SELECT SCHEMA_NAME, CREATED FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = 'LITE_WS_2971F102_9413_442F_ACFC_69072D734AF5'")
print('my last workspace still there:', cur.fetchall()); con.close()
