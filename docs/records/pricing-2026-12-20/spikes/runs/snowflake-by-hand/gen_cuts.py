import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_asian import *
def upto(level, zs=None):
    src = 'SELECT n, m, w - floor(w) AS al FROM (SELECT f.VALUE::BIGINT AS n, g.VALUE::BIGINT AS m, exp(g.VALUE::BIGINT::DOUBLE * ln(%s)) AS w FROM (SELECT 1 AS x) t, %s, %s)' % (IG, N, M)
    u = 'SELECT n, m, y - floor(y) AS u FROM (SELECT n, m, 0.5::DOUBLE + (n + 1)::DOUBLE * al AS y FROM (%s))' % src
    if level == 'u': return 'SELECT AVG(u) FROM (%s)' % u
    p = 'SELECT n, m, u - 0.5::DOUBLE AS q, 0.180625::DOUBLE - (u - 0.5::DOUBLE) * (u - 0.5::DOUBLE) AS ra, sqrt(-ln(least(u, 1.0::DOUBLE - u))) AS rb FROM (%s)' % u
    if level == 'p': return 'SELECT AVG(q), AVG(ra), AVG(rb) FROM (%s)' % p
    z = 'SELECT n, m, %s AS z FROM (%s)' % (zs or z_of(), p)
    if level == 'z': return 'SELECT AVG(z) FROM (%s)' % z
    if level == 'zgroup': return 'SELECT AVG(s) FROM (SELECT n, SUM(z) AS s FROM (%s) GROUP BY n)' % z
    ls = 'SELECT n, SUM(%s) OVER (PARTITION BY n ORDER BY m) AS ls FROM (%s)' % (INC, z)
    if level == 'ls': return 'SELECT AVG(ls) FROM (%s)' % ls
    if level == 'ls2': return 'SELECT AVG(exp(ls)), AVG(ls) FROM (%s)' % ls
    g = 'SELECT n, AVG(exp(ln(100.0::DOUBLE) + ls)) AS a, AVG(ls) AS g FROM (%s) GROUP BY n' % ls
    if level == 'g': return 'SELECT AVG(a), AVG(g) FROM (%s)' % g
    return 'SELECT AVG(greatest(a - 100.0, 0.0)) AS "ari", AVG(greatest(exp(ln(100.0::DOUBLE) + g) - 100.0, 0.0)) AS "geo" FROM (%s)' % g
for i, l in enumerate(['u', 'p', 'z', 'zgroup', 'ls', 'ls2', 'g', 'all']): write('cut%d_%s' % (i, l), upto(l))
