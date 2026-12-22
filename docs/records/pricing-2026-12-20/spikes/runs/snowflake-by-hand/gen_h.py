import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_fence import *
write('h1_dummy_unpivot', top('SELECT n, m, z FROM (SELECT n, m, z, 1 AS d0 FROM (%s)) UNPIVOT INCLUDE NULLS (d FOR c IN (d0))' % Z))
write('h2_chained', top('SELECT n, m, z FROM (SELECT n, m, z AS z0, 1 AS d0 FROM (%s)) UNPIVOT INCLUDE NULLS (z FOR c IN (z0)) UNPIVOT INCLUDE NULLS (d FOR e IN (d0))' % Z))
write('h3_values_lateral', top('SELECT n, m, c.z FROM (%s) q, LATERAL (SELECT q.z AS z) c' % Z))
write('h4_unpivot_ls_too', None or ('SELECT exp(-0.05::DOUBLE) * AVG(greatest(a - 100.0, 0.0)) AS "ari", exp(-0.05::DOUBLE) * AVG(greatest(exp(ln(100.0::DOUBLE) + g) - 100.0, 0.0)) AS "geo" FROM (SELECT n, AVG(exp(ln(100.0::DOUBLE) + ls)) AS a, AVG(ls) AS g FROM (SELECT n, SUM(%s) OVER (PARTITION BY n ORDER BY m) AS ls FROM (SELECT n, m, z FROM (SELECT n, m, z AS z0 FROM (%s)) UNPIVOT INCLUDE NULLS (z FOR c IN (z0)))) GROUP BY n)' % (INC, Z)))
