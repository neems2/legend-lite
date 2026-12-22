import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen import *
def z_of(k=Plain, fence=lambda x: x):
    central = k.div('q * ' + horner(A, 'ra'), horner(B, 'ra'))
    tail = 'CASE WHEN rb <= 5.0 THEN %s ELSE %s END' % (k.div(horner(C, '(rb - 1.6::DOUBLE)'), horner(D, '(rb - 1.6::DOUBLE)')),
                                                       k.div(horner(E, '(rb - 5.0::DOUBLE)'), horner(F, '(rb - 5.0::DOUBLE)')))
    return 'CASE WHEN abs(q) <= 0.425 THEN %s ELSE sign(q) * %s END' % (central, tail)
DT = '(1.0::DOUBLE / 12.0::DOUBLE)'
INC = '(0.05::DOUBLE - 0.02 - 0.5 * (0.3 * 0.3)) * %s + 0.3::DOUBLE * sqrt(%s) * z' % (DT, DT)
IG = '(1.0::DOUBLE / 1.0570505752212285::DOUBLE)'
N = 'LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0, 100000)) f'
M = 'LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(1, 13)) g'
def asian(al='inline', zsel=None, tail=None, inc=INC):
    if al == 'inline':
        src = ('SELECT f.VALUE::BIGINT AS n, g.VALUE::BIGINT AS m, exp(g.VALUE::BIGINT::DOUBLE * ln(%s)) AS w FROM (SELECT 1 AS x) t, %s, %s' % (IG, N, M))
        src = 'SELECT n, m, w - floor(w) AS al FROM (%s)' % src
    elif al == 'grouped':   # the step's number made once a step, in rows of its own, grouped, then joined
        steps = 'SELECT m, max(w - floor(w)) AS al FROM (SELECT g.VALUE::BIGINT AS m, exp(g.VALUE::BIGINT::DOUBLE * ln(%s)) AS w FROM (SELECT 1 AS x) t, %s) GROUP BY m' % (IG, M)
        src = 'SELECT f.VALUE::BIGINT AS n, s.m, s.al FROM (SELECT 1 AS x) t, %s, (%s) s' % (N, steps)
    elif al == 'joined':
        steps = 'SELECT m, w - floor(w) AS al FROM (SELECT g.VALUE::BIGINT AS m, exp(g.VALUE::BIGINT::DOUBLE * ln(%s)) AS w FROM (SELECT 1 AS x) t, %s)' % (IG, M)
        src = 'SELECT f.VALUE::BIGINT AS n, s.m, s.al FROM (SELECT 1 AS x) t, %s, (%s) s' % (N, steps)
    u = 'SELECT n, m, y - floor(y) AS u FROM (SELECT n, m, 0.5::DOUBLE + (n + 1)::DOUBLE * al AS y FROM (%s))' % src
    p = 'SELECT n, m, u - 0.5::DOUBLE AS q, 0.180625::DOUBLE - (u - 0.5::DOUBLE) * (u - 0.5::DOUBLE) AS ra, sqrt(-ln(least(u, 1.0::DOUBLE - u))) AS rb FROM (%s)' % u
    z = 'SELECT n, m, %s AS z FROM (%s)' % (zsel or z_of(), p)
    ls = 'SELECT n, SUM(%s) OVER (PARTITION BY n ORDER BY m) AS ls FROM (%s)' % (inc, z)
    g = 'SELECT n, AVG(exp(ln(100.0::DOUBLE) + ls)) AS a, AVG(ls) AS g FROM (%s) GROUP BY n' % ls
    return ('SELECT exp(-0.05::DOUBLE) * AVG(greatest(a - 100.0, 0.0)) AS "ari", exp(-0.05::DOUBLE) * AVG(greatest(exp(ln(100.0::DOUBLE) + g) - 100.0, 0.0)) AS "geo" FROM (%s)' % g)
if __name__ == '__main__':
    write('as1_hand_no_checks', asian())
    write('as2_hand_step_joined', asian('joined'))
    write('as3_hand_step_grouped', asian('grouped'))
    write('as4_hand_checked', asian(zsel=z_of(Checked)))
