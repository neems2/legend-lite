"""A query's steps with rows and time: tree.py QUERY_ID [min_rows]"""
import sys, os, json
qid = sys.argv[1]; least = int(sys.argv[2]) if len(sys.argv) > 2 else 0
sys.argv = ['x', '1', '60', '1']
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'bench.py')).read().rsplit('main()', 1)[0])
con = connect(); cur = con.cursor()
cur.execute("SELECT OPERATOR_ID, PARENT_OPERATORS, OPERATOR_TYPE, OPERATOR_STATISTICS, EXECUTION_TIME_BREAKDOWN, OPERATOR_ATTRIBUTES FROM TABLE(GET_QUERY_OPERATOR_STATS('%s')) ORDER BY STEP_ID, OPERATOR_ID" % qid)
rows = {}
for oid, parents, typ, st, br, at in cur.fetchall():
    st, br, at = json.loads(st or '{}'), json.loads(br or '{}'), json.loads(at or '{}')
    rows[oid] = dict(p=json.loads(parents) if parents else [], t=typ, i=st.get('input_rows'), o=st.get('output_rows'), pct=br.get('overall_percentage', 0), at=at)
kids = {}
for o, r in rows.items():
    for p in r['p'] or [None]: kids.setdefault(p, []).append(o)
def label(r):
    a = r['at']
    if 'equality_join_condition' in a or 'additional_join_condition' in a or 'join_type' in a:
        return '%s ON %s %s' % (a.get('join_type', ''), a.get('equality_join_condition', ''), ('AND ' + str(a['additional_join_condition'])) if a.get('additional_join_condition') else '')
    if 'table_name' in a: return a['table_name'].split('.')[-1]
    if 'filter_condition' in a: return a['filter_condition']
    if 'grouping_keys' in a: return 'by ' + ','.join(a['grouping_keys'])
    if 'functions' in a: return ','.join(a['functions'])
    return ''
seen = set()
def show(o, d):
    r = rows[o]
    print('%s%s %s in %s out %s %.0f%% %s' % ('  ' * d, o, r['t'], r['i'], r['o'], 100 * float(r['pct']), label(r)[:150]) + (' (again)' if o in seen else ''))
    if o in seen: return
    seen.add(o)
    for k in sorted(kids.get(o, [])): show(k, d + 1)
if least:
    for o, r in sorted(rows.items(), key=lambda kv: -(kv[1]['o'] or 0)):
        if (r['o'] or 0) >= least: print(o, r['t'], 'in', r['i'], 'out', r['o'], '%.0f%%' % (100 * float(r['pct'])), label(r)[:220])
else:
    for o in kids.get(None, []): show(o, 0)
con.close()
