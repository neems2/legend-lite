import pymysql, sys
B='/tmp/claude-0/s/192911261376/scratchpad/probe/'
MODE="SET SESSION sql_mode = 'ANSI_QUOTES,PIPES_AS_CONCAT,NO_BACKSLASH_ESCAPES,STRICT_ALL_TABLES,NO_ENGINE_SUBSTITUTION'"
def conn(d):
    c=pymysql.connect(unix_socket=B+d+'/s.sock',user='root',autocommit=True,charset='utf8mb4'); k=c.cursor()
    k.execute(MODE); k.execute("SET SESSION time_zone='+00:00'"); k.execute("SET NAMES utf8mb4 COLLATE utf8mb4_bin"); k.execute("SET SESSION div_precision_increment = 30")
    if d=='maria': k.execute("SET SESSION optimizer_switch = 'condition_pushdown_for_derived=off'")
    return k
K={'MariaDB':conn('maria'),'MySQL':conn('mysqlx')}
R={}
for l in open(sys.argv[1]):
    _,name,db,sql=l.rstrip('\n').split('@@',3)
    try: K[db].execute(sql); r=sorted(map(str,K[db].fetchall()))
    except Exception as x: r='RAISES '+str(x)[:90]
    R.setdefault(name,{})[db]=(r,sql)
for n,v in R.items():
    a,b=v['MariaDB'][0],v['MySQL'][0]
    print(('SAME ' if a==b else 'DIFF '),n,'|',a if a==b else f'MariaDB {a} MySQL {b}')
    if len(sys.argv)>2: print('   ',v['MariaDB'][1])
