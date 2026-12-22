exec(open('/tmp/claude-0/s/192911261376/scratchpad/probe/ifz/run.py').read().split("K={'MariaDB'")[0])
k=conn('maria')
for l in open(sys.argv[1]):
    _,name,db,sql=l.rstrip('\n').split('@@',3)
    if db!='MySQL': continue
    try: k.execute(sql); r=f'{len(k.fetchall())} rows'
    except Exception as x: r='RAISES '+str(x)[:60]
    print(f'{name:48} {r}')
