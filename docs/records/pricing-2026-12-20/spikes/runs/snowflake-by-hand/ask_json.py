import sys, os, re, json
qs = json.load(open(sys.argv[1])); sys.argv = ['x', '1', '60', '1']
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0]
exec(src)
con = connect(); cur = con.cursor()
for s in qs:
    try:
        cur.execute(s); print('OK   ', [tuple(r) for r in cur.fetchall()][:4])
    except Exception as x:
        print('RAISE', getattr(x, 'errno', None), getattr(x, 'sqlstate', None), re.sub(r'\(request_id.*?\)', '', getattr(x, 'raw_msg', None) or str(x)).strip()[:230], '|', s[:120])
con.close()
