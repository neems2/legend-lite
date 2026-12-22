"""The bootstrap's curves as folds inside each quote set's row (no recursion): pieces shared by the tests and the whole statement."""
import re
D, J = range(1, 8), range(1, 21)
def q(s): return s
def arr(xs): return '[' + ', '.join(xs) + ']'
def slot(col, j, part='T', z='0::DOUBLE'): return 'COALESCE(MAX(CASE WHEN "part" = \'%s\' AND "j" = %d THEN "%s" END), %s)' % (part, j, col, z)
# a knot of EUR_D: [k, np > 0, pst, then a slot a term: rl, fa, a2, a, b]
def kd(src): return ('SELECT ARRAY_AGG("e") WITHIN GROUP (ORDER BY "k") AS "kd" FROM (SELECT "k", ' + arr(['"k"', 'MAX(CASE WHEN "rl" = 2 THEN 1 ELSE 0 END)', 'SUM("ps1")'] + [slot(c, j) for j in D for c in ('rl', 'fa', 'ca2', 'ca', 'cb')])
  + ' AS "e" FROM %s WHERE "curve" = \'EUR_D\' AND "part" = \'T\' GROUP BY "k")') % src
def dbl(e): return e + '::DOUBLE'
def newton(n, x='x', v='v', first=1, typed=False):
    g = (lambda i: '%s[%d]' % (v, i)) if typed else (lambda i: '%s[%d]::DOUBLE' % (v, i))
    t = lambda j: '%s * EXP(-%s * %s)' % (g(first + 2 * j), g(first + 2 * j + 1), x)
    return '%s - (%s + %s) / (%s)' % (x, g(0), ' + '.join(t(j) for j in range(n)), ' + '.join('-%s * %s' % (g(first + 2 * j + 1), t(j)) for j in range(n)))
# the outer lambda: s = [0, 0, z1, z2, ..], e = the knot; zp = s[k], zpp = s[k - 1]
def outer_d(M, typed=False):
    k = 'e[0]::INT'; zp, zpp = 's[e[0]::INT]::DOUBLE', 's[e[0]::INT - 1]::DOUBLE'; qk, qp = 'qd[e[0]::INT - 1]::DOUBLE', 'qd[e[0]::INT - 2]::DOUBLE'
    at = lambda j, i: 'e[%d]::DOUBLE' % (3 + 5 * (j - 1) + i)
    c = lambda j: '(CASE e[%d]::INT WHEN 1 THEN -%s * %s WHEN 2 THEN %s / %s ELSE %s END)' % (3 + 5 * (j - 1), qk, at(j, 1), qk, qp, at(j, 1))
    g0 = 'CASE WHEN e[0]::INT = 1 THEN 0::DOUBLE ELSE (1 - CASE WHEN e[1]::INT = 1 THEN %s / %s ELSE 0 END) * ps1 END' % (qk, qp)
    V = arr(['0::DOUBLE' if False else g0.replace('ps1', "EXP(-pst1 * s[2]::DOUBLE)")] + [x for j in D for x in ('%s * EXP(-(%s * %s + %s * %s))' % (c(j), at(j, 2), zpp, at(j, 3), zp), at(j, 4))])
    if typed: V += '::ARRAY(DOUBLE)'
    return 'ARRAY_APPEND(s, REDUCE(%s, CASE WHEN e[0]::INT = 1 THEN qd[0]::DOUBLE ELSE %s END, (x DOUBLE, v) -> %s))' % (arr([V] * M), zp, newton(7, typed=typed))
def zd(M, typed=False): return 'REDUCE(kd, [0::DOUBLE, 0::DOUBLE], (s, e) -> %s)' % outer_d(M, typed)
def low(s): return re.sub(r'(?<![\w"\'\[.])(qd|kd|pst1|sid|q3|k3)(?![\w"\'(])', r'"\1"', s)
def fence(sql, cols, n): return 'SELECT %s FROM (SELECT 1 AS "__d%s", "f%s".* FROM (%s) AS "f%s") UNPIVOT ("__o%s" FOR "__c%s" IN ("__d%s"))' % (', '.join('"%s"' % c for c in cols.split()), n, n, sql, n, n, n, n)
def newton2(n, skip=False):
    g = lambda i: 'w[%d]::DOUBLE' % i
    t = lambda j: '%s * EXP(-%s * x)' % (g(1 + 2 * j), g(2 + 2 * j))
    if skip: t = lambda j: 'CASE WHEN w[%d]::DOUBLE = 0 THEN 0 ELSE %s * EXP(-%s * x) END' % (2 + 2 * j, g(1 + 2 * j), g(2 + 2 * j))
    return 'x - (%s + %s) / (%s)' % (g(0), ' + '.join(t(j) for j in range(n)), ' + '.join('-%s * %s' % (g(2 + 2 * j), t(j)) for j in range(n)))
def solve(V, n, M, skip=False):
    """V = [g, A1, b1, .., An, bn, x0]: the root, by M Newton steps, as a one-element array"""
    return 'TRANSFORM([%s], v -> REDUCE(%s, v[%d]::DOUBLE, (x DOUBLE, w) -> %s))' % (V, arr(['v'] * M), 1 + 2 * n, newton2(n, skip))
def outer_d2(M, skip=False):
    zp, zpp = 's[e[0]::INT]::DOUBLE', 's[e[0]::INT - 1]::DOUBLE'; qk, qp = 'qd[e[0]::INT - 1]::DOUBLE', 'qd[e[0]::INT - 2]::DOUBLE'
    at = lambda j, i: 'e[%d]::DOUBLE' % (3 + 5 * (j - 1) + i)
    c = lambda j: '(CASE e[%d]::INT WHEN 1 THEN -%s * %s WHEN 2 THEN %s / %s ELSE %s END)' % (3 + 5 * (j - 1), qk, at(j, 1), qk, qp, at(j, 1))
    g0 = 'CASE WHEN e[0]::INT = 1 THEN 0::DOUBLE ELSE (1 - CASE WHEN e[1]::INT = 1 THEN %s / %s ELSE 0 END) * EXP(-pst1 * s[2]::DOUBLE) END' % (qk, qp)
    V = arr([g0] + [x for j in D for x in ('%s * EXP(-(%s * %s + %s * %s))' % (c(j), at(j, 2), zpp, at(j, 3), zp), at(j, 4))] + ['CASE WHEN e[0]::INT = 1 THEN qd[0]::DOUBLE ELSE %s END' % zp])
    return 'ARRAY_CAT(s, %s)' % solve(V, 7, M, skip)
def zd2(M, skip=False): return 'REDUCE(kd, [0::DOUBLE, 0::DOUBLE], (s, e) -> %s)' % outer_d2(M, skip)
