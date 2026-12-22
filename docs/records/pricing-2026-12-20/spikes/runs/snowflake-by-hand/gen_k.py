import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_fence import *
P0 = 'SELECT n, m, u - 0.5::DOUBLE AS q, 0.180625::DOUBLE - (u - 0.5::DOUBLE) * (u - 0.5::DOUBLE) AS ra, sqrt(-ln(least(u, 1.0::DOUBLE - u))) AS rb FROM (%s)' % U
D = lambda cols, q, k: 'SELECT %s FROM (SELECT %s, 1 AS d%d FROM (%s)) UNPIVOT (o%d FOR c%d IN (d%d))' % (cols, cols, k, q, k, k, k)
write('k1_one_dummy', top(D('n, m, z', Z, 1)))
write('k2_two_dummies', top(D('n, m, z', 'SELECT n, m, %s AS z FROM (%s)' % (z_of(), D('n, m, q, ra, rb', P0, 1)), 2)))
write('k3_cast_dummy_null', top(D('n, m, z', 'SELECT n, m, %s AS z FROM (%s)' % (z_of(), D('n, m, q, ra, rb', P0, 1)), 2).replace('1 AS d1', 'NULL::INT AS d1').replace('1 AS d2', 'NULL::INT AS d2')))
