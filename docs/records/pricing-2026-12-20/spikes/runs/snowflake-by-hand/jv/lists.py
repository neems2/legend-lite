"""A chain's text as separate statements: lists.py IN.sql OUT_TMP.sql OUT_SCAN.sql -> temporary tables S1, S2, ..; and reads of the earlier results by their place"""
import sys, re
st = open(sys.argv[1]).read().split('\n->> '); n = len(st)
ref = lambda s, f: re.sub(r'\$(\d+)(?!\w)', lambda m: f(int(m.group(1))), s)
t = [ref(s, lambda k, i=i: '"S%d"' % (i + 1 - k)) for i, s in enumerate(st)]
open(sys.argv[2], 'w').write('\n--;;\n'.join(['CREATE OR REPLACE TEMPORARY TABLE "S%d" AS %s' % (i + 1, s) for i, s in enumerate(t[:-1])] + [t[-1]]))
open(sys.argv[3], 'w').write('\n--;;\n'.join(ref(s, lambda k: 'TABLE(RESULT_SCAN(LAST_QUERY_ID(-%d)))' % k) for s in st))
