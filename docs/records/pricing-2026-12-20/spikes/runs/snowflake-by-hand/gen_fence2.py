import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_fence import *
write('g0_flatten_outer', top('SELECT n, m, c.VALUE AS z FROM (%s) q, LATERAL FLATTEN(INPUT => ARRAY_CONSTRUCT(q.z)::ARRAY(DOUBLE), OUTER => TRUE) c' % Z))
write('g1_unpivot', top('SELECT n, m, z FROM (SELECT n, m, z AS z0 FROM (%s)) UNPIVOT INCLUDE NULLS (z FOR c IN (z0))' % Z))
write('g2_limit', top('SELECT n, m, z FROM (%s) LIMIT 9223372036854775807' % Z))
write('g3_sample', top('SELECT n, m, z FROM (%s) SAMPLE (100)' % Z))
write('g4_random', top('SELECT n, m, IFF(r IS NULL, NULL, z) AS z FROM (SELECT n, m, z, RANDOM() AS r FROM (%s))' % Z))
write('g5_order_limit', top('SELECT n, m, z FROM (%s) ORDER BY n LIMIT 9223372036854775807' % Z))
write('g6_row_number', top('SELECT n, m, z FROM (%s) QUALIFY ROW_NUMBER() OVER (PARTITION BY n, m ORDER BY z) = 1' % Z))
write('g7_left_join', top('SELECT q.n, q.m, q.z FROM (%s) q LEFT JOIN (SELECT 1 AS k FROM (SELECT 1 AS x)) d ON d.k = q.z' % Z))
write('g8_flatten_split', top('SELECT n, m, q.z FROM (%s) q, LATERAL FLATTEN(INPUT => ARRAY_CONSTRUCT(1)) c' % Z))
write('g9_unpivot_twice', top('SELECT n, m, z FROM (SELECT n, m, %s AS z0 FROM (SELECT n, m, q, ra, rb FROM (SELECT n, m, q, ra, rb0 FROM (%s)) UNPIVOT INCLUDE NULLS (rb FOR c IN (rb0)))) UNPIVOT INCLUDE NULLS (z FOR d IN (z0))' % (
    z_of(), 'SELECT n, m, u - 0.5::DOUBLE AS q, 0.180625::DOUBLE - (u - 0.5::DOUBLE) * (u - 0.5::DOUBLE) AS ra, sqrt(-ln(least(u, 1.0::DOUBLE - u))) AS rb0 FROM (%s)' % U)))
