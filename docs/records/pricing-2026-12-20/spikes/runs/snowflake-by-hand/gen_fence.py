import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_asian import *
SRCROWS = 'SELECT n, m, w - floor(w) AS al FROM (SELECT f.VALUE::BIGINT AS n, g.VALUE::BIGINT AS m, exp(g.VALUE::BIGINT::DOUBLE * ln(%s)) AS w FROM (SELECT 1 AS x) t, %s, %s)' % (IG, N, M)
U = 'SELECT n, m, y - floor(y) AS u FROM (SELECT n, m, 0.5::DOUBLE + (n + 1)::DOUBLE * al AS y FROM (%s))' % SRCROWS
def pz(u, zs=None):
    p = 'SELECT n, m, u - 0.5::DOUBLE AS q, 0.180625::DOUBLE - (u - 0.5::DOUBLE) * (u - 0.5::DOUBLE) AS ra, sqrt(-ln(least(u, 1.0::DOUBLE - u))) AS rb FROM (%s)' % u
    return 'SELECT n, m, %s AS z FROM (%s)' % (zs or z_of(), p)
def top(z, inc=INC):
    ls = 'SELECT n, SUM(%s) OVER (PARTITION BY n ORDER BY m) AS ls FROM (%s)' % (inc, z)
    g = 'SELECT n, AVG(exp(ln(100.0::DOUBLE) + ls)) AS a, AVG(ls) AS g FROM (%s) GROUP BY n' % ls
    return 'SELECT exp(-0.05::DOUBLE) * AVG(greatest(a - 100.0, 0.0)) AS "ari", exp(-0.05::DOUBLE) * AVG(greatest(exp(ln(100.0::DOUBLE) + g) - 100.0, 0.0)) AS "geo" FROM (%s)' % g
Z = pz(U)
write('f0_none', top(Z))
write('f1_group_by', top('SELECT n, m, ANY_VALUE(z) AS z FROM (%s) GROUP BY n, m' % Z))
write('f2_distinct', top('SELECT DISTINCT n, m, z FROM (%s)' % Z))
write('f3_flatten', top('SELECT n, m, c.VALUE::DOUBLE AS z FROM (%s) q, LATERAL FLATTEN(INPUT => ARRAY_CONSTRUCT(q.z)) c' % Z))
write('f4_cte_read_once', 'WITH zz AS (%s) %s' % (Z, top('SELECT n, m, z FROM zz')))
write('f5_cte_read_twice', 'WITH zz AS (%s) %s' % (Z, top('SELECT n, m, z FROM zz UNION ALL SELECT n, m, z FROM zz WHERE n < 0')))
write('f6_union_empty', top('%s UNION ALL SELECT NULL::BIGINT, NULL::BIGINT, NULL::DOUBLE FROM (SELECT 1 AS x) WHERE x < 0' % Z))
# a lambda's parameter as a let: the number once as an array of one, its formula over the parameter
def lam(body, param, value): return 'TRANSFORM(ARRAY_CONSTRUCT(%s)::ARRAY(DOUBLE), %s DOUBLE -> %s)[0]::DOUBLE' % (value, param, body)
tailb = 'CASE WHEN rb <= 5.0 THEN %s ELSE %s END' % (Plain.div(horner(C, '(rb - 1.6::DOUBLE)'), horner(D, '(rb - 1.6::DOUBLE)')), Plain.div(horner(E, '(rb - 5.0::DOUBLE)'), horner(F, '(rb - 5.0::DOUBLE)')))
central = 'q * %s / %s' % (horner(A, 'ra'), horner(B, 'ra'))
write('f7_lambda_lets', top('SELECT n, m, CASE WHEN abs(q) <= 0.425 THEN %s ELSE sign(q) * %s END AS z FROM (SELECT n, m, u - 0.5::DOUBLE AS q, u FROM (%s))' % (
    lam(horner(A, 'ra') + ' / ' + horner(B, 'ra'), 'ra', '0.180625::DOUBLE - q * q').replace('TRANSFORM', 'q * TRANSFORM', 1),
    lam(tailb, 'rb', 'sqrt(-ln(least(u, 1.0::DOUBLE - u)))'), U)))
# Horner's rule as a fold over the coefficients: the variable read once
def red(cs, x): return 'REDUCE([%s]::ARRAY(DOUBLE), 0.0::DOUBLE, (acc DOUBLE, c DOUBLE) -> acc * %s + c)' % (', '.join(repr(float(c)) + '::DOUBLE' for c in reversed(cs)), x)
write('f8_horner_fold', top(pz(U, 'CASE WHEN abs(q) <= 0.425 THEN q * %s / %s WHEN rb <= 5.0 THEN sign(q) * %s / %s ELSE sign(q) * %s / %s END' % (
    red(A, 'ra'), red(B, 'ra'), red(C, '(rb - 1.6::DOUBLE)'), red(D, '(rb - 1.6::DOUBLE)'), red(E, '(rb - 5.0::DOUBLE)'), red(F, '(rb - 5.0::DOUBLE)')))))
