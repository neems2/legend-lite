# every type, its NULL and odd values through a one-column UNPIVOT, compared with the value that did not go through it
T = [('DOUBLE', "0.30000000000000004::DOUBLE, 'NaN'::DOUBLE, 'inf'::DOUBLE, -0.0::DOUBLE, 5e-324::DOUBLE, NULL::DOUBLE"),
     ('NUMBER(38,9)', "12345678901234567890123456789.123456789::NUMBER(38,9), NULL::NUMBER(38,9)"),
     ('NUMBER(38,0)', "99999999999999999999999999999999999999::NUMBER(38,0), NULL::NUMBER(38,0)"),
     ('VARCHAR', "''::VARCHAR, 'null'::VARCHAR, 'a \"b\"  '::VARCHAR, NULL::VARCHAR"),
     ('BOOLEAN', "TRUE, FALSE, NULL::BOOLEAN"),
     ('DATE', "'2026-12-22'::DATE, NULL::DATE"),
     ('TIMESTAMP_NTZ', "'2026-12-22 01:02:03.123456789'::TIMESTAMP_NTZ(9), NULL::TIMESTAMP_NTZ(9)"),
     ('TIMESTAMP_TZ', "'2026-12-22 01:02:03.123456789 +05:30'::TIMESTAMP_TZ(9), NULL::TIMESTAMP_TZ(9)"),
     ('TIME', "'01:02:03.123456789'::TIME(9), NULL::TIME(9)"),
     ('VARIANT', "PARSE_JSON('null'), PARSE_JSON('{\"a\":[1,2.50,\"x\"]}'), NULL::VARIANT"),
     ('ARRAY', "ARRAY_CONSTRUCT(1, NULL, 'x'), NULL::ARRAY"),
     ('ARRAY(DOUBLE)', "ARRAY_CONSTRUCT(1.5, NULL)::ARRAY(DOUBLE), NULL::ARRAY(DOUBLE)"),
     ('OBJECT', "OBJECT_CONSTRUCT('a', 1), NULL::OBJECT")]
import re
def split(s):
    out, depth, cur, q = [], 0, '', False
    for ch in s:
        if ch == "'": q = not q
        if not q and ch in '([': depth += 1
        if not q and ch in ')]': depth -= 1
        if ch == ',' and depth == 0 and not q: out.append(cur.strip()); cur = ''
        else: cur += ch
    return out + [cur.strip()]
qs = []
for t, vals in T:
    src = ' UNION ALL '.join('SELECT %d AS i, %s AS v' % (i, v) for i, v in enumerate(split(vals)))
    src = 'SELECT i, v AS v0, v AS w FROM (%s)' % src
    q = ("SELECT '%s' AS t, COUNT(*) AS n, COUNT(v) AS notnull, COUNT_IF(EQUAL_NULL(v, w)) AS same, MIN(SYSTEM$TYPEOF(v)) AS ty, MIN(SYSTEM$TYPEOF(w)) AS ty0 FROM (SELECT i, w, v FROM (%s) UNPIVOT INCLUDE NULLS (v FOR c IN (v0)))" % (t, src))
    qs.append(q)
import json, sys
json.dump(qs, open(sys.argv[1], 'w'))
