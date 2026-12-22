"""Run small statements on Snowflake and print the answer, or the error's number, SQLSTATE and words."""
import sys, os, re
sys.argv = ['x', '1', '60', '1'] + sys.argv[1:]
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0]
exec(src)
con = connect(); cur = con.cursor()
for s in sys.argv[4:]:
    try:
        cur.execute(s); print('OK   ', s[:150].replace('\n', ' '), '->', cur.fetchall()[:6])
    except Exception as x:
        print('RAISE', s[:150].replace('\n', ' '), '->', getattr(x, 'errno', None), getattr(x, 'sqlstate', None), re.sub(r'\(request_id.*?\)', '', getattr(x, 'raw_msg', None) or str(x)).strip()[:150])
con.close()
