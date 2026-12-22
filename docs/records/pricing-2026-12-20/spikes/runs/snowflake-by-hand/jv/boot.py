"""The curve bootstrap written by hand for Snowflake, as a chain of three statements: boot.py OUT_DIR
   s1: one wide row per knot (its terms, shapes, annuity and FRA parts); s2: EUR_D's knots; s3: EUR_3M's equations made straight from EUR_D's knots as an array, its knots, the answer"""
import re, sys, os
H = os.path.dirname(os.path.abspath(__file__)); out = sys.argv[1]; os.makedirs(out, exist_ok=True)
exec(open(H + '/flow.py').read().split('if __name__')[0].replace('src, out, ks = sys.argv[1], sys.argv[2], sys.argv[3:]', ''))
parts, rest = split(open(H + '/hand/l_keys/curves-bootstrap.sql').read()); body = dict(parts)
def q(s):
    """quote every lower-case name; string literals stay"""
    return ''.join(x if i % 2 else re.sub(r'(?<![\w"$])([a-z_][a-z0-9_]*)(?![\w"])', r'"\1"', x) for i, x in enumerate(re.split(r"('[^']*')", s)))
RAISE = "CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE)"
J = range(1, 21); D = range(1, 8)
fence = lambda sql, cols, n: '(SELECT %s FROM (SELECT 1 AS __d%d, %s FROM (%s)) UNPIVOT (__o%d FOR __c%d IN (__d%d)))' % (cols, n, cols, sql, n, n, n)
piv = lambda key, col, name, js: ', '.join('MAX(CASE WHEN %s = %d THEN %s END) AS %s_%d' % (key, j, col, name, j) for j in js)

# ---- s1 ----
b16 = body['"__let16"']; dfp = b16[b16.index('FROM (') + 6: b16.index(') AS "t131"')]
extra = [
 ('dfp', q('SELECT dpay, seg, da, db FROM (SELECT 1 AS __d5, dpay, seg, da, db FROM (') + dfp + q(')) UNPIVOT (__o5 FOR __c5 IN (__d5))')),
 ('trm', q(fence("SELECT t.curve, t.k, t.j, CASE t.role WHEN 'FIX' THEN 1 WHEN 'PREV' THEN 2 WHEN 'FLT' THEN 3 WHEN 'RAT' THEN 4 ELSE 0 END AS rl, t.fa, t.ca2, t.ca, t.cb,"
   " CASE WHEN t.role = 'PS' THEN t.t1 ELSE 0::DOUBLE END AS ps1, d.seg, d.da, d.db FROM __let11 AS t LEFT JOIN dfp AS d ON t.role = 'FLT' AND t.dp = d.dpay",
   'curve, k, j, rl, fa, ca2, ca, cb, ps1, seg, da, db', 1))),
 ('kt', q('SELECT curve, k, SUM(ps1) AS pst, COUNT_IF(rl = 2) AS np, MAX(CASE WHEN rl = 4 THEN 1 ELSE 0 END) AS rat, ' + ', '.join(piv('j', c, n, J) for c, n in
   (('rl', 'rl'), ('fa', 'fa'), ('ca2', 'a2'), ('ca', 'a'), ('cb', 'b'), ('seg', 'sg'), ('da', 'da'), ('db', 'db'))) + ' FROM trm GROUP BY curve, k')),
 ('ann', q("SELECT k, " + ', '.join(piv('i', c, n, J) for c, n in (('yf', 'ay'), ('seg', 'as'), ('da', 'aa'), ('db', 'ab'))) + " FROM " + fence("SELECT f.k, ROW_NUMBER() OVER (PARTITION BY f.k ORDER BY f.pay) AS i, f.yf, d.seg, d.da, d.db"
   " FROM __let5 AS f JOIN dfp AS d ON f.pay = d.dpay WHERE f.ikind = 'SWAP' AND f.kind = 'FIXED'", 'k, i, yf, seg, da, db', 6) + " GROUP BY k")),
 ('fra', q("SELECT k, " + ', '.join(piv('m', c, n, range(1, 5)) for c, n in (('fk', 'fk'), ('yf', 'fy'), ('seg', 'fs'), ('da', 'fd'), ('db', 'fb'))) +
   " FROM " + fence("SELECT f.k, ROW_NUMBER() OVER (PARTITION BY f.k ORDER BY g.k) AS m, g.k AS fk, f.yf, d.seg, d.da, d.db FROM __let6 AS f JOIN __let8 AS p ON f.curve = p.pc AND f.k = p.pk AND f.mat <= p.pp"
   " JOIN __let7 AS g ON f.curve = g.curve AND f.v = g.v AND f.mat = g.mat JOIN dfp AS d ON f.pay = d.dpay", 'k, m, fk, yf, seg, da, db', 7) + " GROUP BY k")),
]
names = [n for n, _ in parts]; use = ['"__let%d"' % i for i in range(12)]
s1 = 'WITH ' + ',\n'.join('%s AS (%s)' % (n, body[n]) for n in use) + ',\n' + ',\n'.join('"%s" AS (%s)' % (n, b) for n, b in extra) + '\n' + q(
 "SELECT kt.*, i.ilabel AS label, p.pdate, DATEDIFF(DAY, g.v, g.mat)::DOUBLE / 360::DOUBLE AS tau, a.k IS NOT NULL AS has_a, f.k IS NOT NULL AS has_f, a.* EXCLUDE (k), f.* EXCLUDE (k)"
 " FROM kt JOIN __let4 AS i ON kt.curve = i.icurve AND kt.k = i.ik JOIN __let8 AS p ON kt.curve = p.pc AND kt.k = p.pk LEFT JOIN __let7 AS g ON kt.curve = g.curve AND kt.k = g.k"
 " LEFT JOIN ann AS a ON kt.curve = 'EUR_3M' AND kt.k = a.k LEFT JOIN fra AS f ON kt.curve = 'EUR_3M' AND kt.k = f.k")
s1 = s1.replace('"kt".*', '"kt".*').replace('CAST(0.0 AS NUMBER(1,1))', '0::DOUBLE').replace('CAST(1.0 AS NUMBER(2,1))', '1::DOUBLE')

# ---- the Newton step: f and f' at x, over the slots js, each row's own numbers ----
def ff(x, js, c, k0, k1, ps='w.ps'):
    e = lambda j: '%s * EXP(-(k.a2_%d * w.zpp + k.a_%d * w.zp + k.b_%d * %s))' % (c(j), j, j, j, x)
    return ('%s + %s * %s + ' % (k0, k1, ps) if k1 else '%s + ' % k0) + ' + '.join(e(j) for j in js), ' + '.join('-k.b_%d * %s' % (j, e(j)) for j in js)
def step(x, *a):
    f, g = ff(x, *a)
    return 'CASE WHEN (%s) = 0 THEN %s ELSE (%s) / (%s) END' % (g, RAISE, f, g)
def walk(name, seed, frm, js, c, k0, k1, steps, state=(), mode='step'):
    """a recursion over the knots; mode step: one Newton step a round, on to the next knot when it is below 1e-10, as lite's; fold: one knot a round, its steps a REDUCE, a last one checking that it converged"""
    if mode == 'step':
        ok = '(w.it > 0 AND ABS(w.dl) <= 1.0E-10::DOUBLE)'; x = 'w.x'   # x = u - dl, already computed
        ex = ''.join(', CASE WHEN %s THEN %s ELSE w.%s END AS %s' % (ok, v, n, n) for n, v in state)
        return ('%s AS (SELECT %s UNION ALL SELECT w.sid, CASE WHEN %s THEN w.k + 1 ELSE w.k END, CASE WHEN %s THEN 0 ELSE w.it + 1 END, ' % (name, seed, ok, ok)
          + 'CASE WHEN %s THEN w.x ELSE w.x - %s END, CASE WHEN %s THEN 0::DOUBLE ELSE %s END, ' % (ok, step(x, js, c, k0, k1), ok, step(x, js, c, k0, k1))
          + 'CASE WHEN %s THEN w.x ELSE w.zp END, CASE WHEN %s THEN w.zp ELSE w.zpp END, CASE WHEN %s AND w.k = 1 THEN EXP(-k.pst * w.x) ELSE w.ps END%s FROM %s)' % (ok, ok, ok, ex, frm))
    red = 'REDUCE(ARRAY_GENERATE_RANGE(0, %d), w.x, (x DOUBLE, i INT) -> CASE WHEN i < %d THEN x - %s WHEN ABS(%s) <= 1.0E-10::DOUBLE THEN x ELSE %s END)' % (steps + 1, steps, step('x', js, c, k0, k1), step('x', js, c, k0, k1), RAISE)
    return None, red
Q = "SELECT sid, qk AS k, q, LAG(q) OVER (PARTITION BY sid ORDER BY qk) AS qp FROM quotes WHERE qcurve = '%s'"
up = lambda s: s.replace('"quotes"', '"QUOTES"').replace('"wd"', '"WD"').replace('"wt"', '"WT"').replace('"cinst"', '"CINST"')

# ---- s2: EUR_D ----
rat = 'CASE WHEN q.qp = 0 THEN %s ELSE q.q / q.qp END' % RAISE
cd = lambda j: 'e.c_%d' % j
eqd = ("SELECT q.sid, q.k, q.q, CASE WHEN q.k = 1 THEN 0::DOUBLE ELSE 1::DOUBLE - CASE WHEN k.np > 0 THEN %s ELSE 0::DOUBLE END END AS k1, " % rat
   + ', '.join('CASE k.rl_%d WHEN 1 THEN -q.q * k.fa_%d WHEN 2 THEN %s WHEN 0 THEN k.fa_%d ELSE 0::DOUBLE END AS c_%d' % (j, j, rat, j, j) for j in D) + ', '
   + ', '.join('COALESCE(k.%s_%d, 0::DOUBLE) AS %s_%d' % (n, j, n, j) for n in ('a2', 'a', 'b') for j in D) + ', k.pst'
   + " FROM (%s) AS q JOIN $1 AS k ON k.curve = 'EUR_D' AND q.k = k.k" % (Q % 'EUR_D'))
seed = "e.sid, 1 AS k, 0 AS it, e.q AS x, e.q - e.q AS dl, e.q - e.q AS zp, e.q - e.q AS zpp, e.q - e.q + 1::DOUBLE AS ps FROM (SELECT sid, q FROM quotes WHERE qcurve = '%s' AND qk = 1) AS e"
s2 = ('WITH RECURSIVE eqd AS (' + eqd + '),\n' + walk('wd', seed % 'EUR_D', 'wd AS w JOIN eqd AS e ON w.sid = e.sid AND w.k = e.k AND w.it < 30', D, cd, '0::DOUBLE', 'e.k1', 0).replace('k.', 'e.').replace('w.e.', 'w.k')
   + '\nSELECT sid, k - 1 AS k, zp AS z FROM wd WHERE it = 0 AND k >= 2')
s2 = up(q(s2))

# ---- s3: EUR_3M ----
df = lambda p, s, d1, d2, j: 'EXP(-(k.%s_%d * z.zs[k.%s_%d - 1]::DOUBLE + k.%s_%d * z.zs[k.%s_%d]::DOUBLE))' % (d1, j, s, j, d2, j, s, j)
zl = 'SELECT sid, ARRAY_PREPEND(ARRAY_AGG(z) WITHIN GROUP (ORDER BY k), 0::DOUBLE) AS zs FROM $1 GROUP BY sid'
q4 = "SELECT sid, " + ', '.join('MAX(CASE WHEN qk = %d THEN q END) AS q_%d' % (m, m) for m in range(1, 5)) + " FROM quotes WHERE qcurve = 'EUR_3M' AND qk <= 4 GROUP BY sid"
eq3 = ("SELECT q.sid, q.k, q.q, q.qp, k.rat, k.tau, " + ', '.join('CASE WHEN k.fa_%d IS NULL OR k.rl_%d = 4 THEN COALESCE(k.fa_%d, 0::DOUBLE) ELSE k.fa_%d * %s END AS c_%d' % (j, j, j, j, df('', 'sg', 'da', 'db', j), j) for j in J)
   + ', CASE WHEN k.has_a THEN ' + ' + '.join('CASE WHEN k.ay_%d IS NULL THEN 0::DOUBLE ELSE k.ay_%d * %s END' % (j, j, df('', 'as', 'aa', 'ab', j)) for j in J) + ' END AS an'
   + ', CASE WHEN k.has_f THEN ' + ' + '.join('CASE WHEN k.fy_%d IS NULL THEN 0::DOUBLE ELSE k.fy_%d * CASE k.fk_%d WHEN 1 THEN f.q_1 WHEN 2 THEN f.q_2 WHEN 3 THEN f.q_3 ELSE f.q_4 END * %s END' % (m, m, m, df('', 'fs', 'fd', 'fb', m)) for m in range(1, 5)) + ' END AS fr'
   + ", " + ', '.join('COALESCE(k.%s_%d, 0::DOUBLE) AS %s_%d' % (n, j, n, j) for n in ('a2', 'a', 'b') for j in J) + ', k.pst'
   + " FROM (%s) AS q JOIN zl AS z ON q.sid = z.sid JOIN q4 AS f ON q.sid = f.sid JOIN $2 AS k ON k.curve = 'EUR_3M' AND q.k = k.k" % (Q % 'EUR_3M'))
cols = ['sid', 'k', 'q', 'qp', 'rat', 'tau'] + ['c_%d' % j for j in J] + ['an', 'fr'] + ['%s_%d' % (n, j) for n in ('a2', 'a', 'b') for j in J] + ['pst']
eqt = ("SELECT *, CASE WHEN tau IS NOT NULL THEN -(1::DOUBLE + q * tau) ELSE CASE WHEN anp IS NULL THEN fr ELSE qp * anp END - q * an END - CASE WHEN rat = 1 THEN 0::DOUBLE ELSE %s END AS k0"
       " FROM (SELECT *, LAG(an) OVER (PARTITION BY sid, an IS NULL ORDER BY k) AS anp FROM (%s))") % (' + '.join('c_%d' % j for j in J), fence(eq3, ', '.join(cols), 3))
s3w = walk('wt', seed % 'EUR_3M', 'wt AS w JOIN eqt AS e ON w.sid = e.sid AND w.k = e.k AND w.it < 30', J, cd, 'e.k0', None, 0).replace('k.', 'e.').replace('w.e.', 'w.k')
ans = ("SELECT sid, 'EUR_D' AS curve, k, z FROM $1 UNION ALL SELECT sid, 'EUR_3M' AS curve, k - 1 AS k, zp AS z FROM wt WHERE it = 0 AND k >= 2")
s3 = 'WITH RECURSIVE zl AS (' + zl + '), q4 AS (' + q4 + '),\neqt AS (' + eqt + '),\n' + s3w + ',\nkn AS (' + ans + ')\n'
full = ("SELECT * FROM (SELECT n.sid, n.curve, n.k, k.label, k.pdate AS kd, n.z FROM kn AS n JOIN $2 AS k ON n.curve = k.curve AND n.k = k.k WHERE n.sid <= 20 OR n.sid IN (97, 1000, 9999, 99999)"
        " UNION ALL SELECT -1, curve, COUNT(*), '', DATE '2026-12-21', 0::DOUBLE FROM kn GROUP BY curve) ORDER BY sid, curve, k")
summ = 'SELECT curve, k, COUNT(*) AS n, SUM(z) AS s, SUM(z * MOD(sid, 1009)) AS w FROM kn GROUP BY 1, 2 ORDER BY 1, 2'
for nm, tail in (('step', full), ('step_sum', summ)):
    t = '\n->> '.join([s1, s2, up(q(s3 + tail))]); open(out + '/' + nm + '.sql', 'w').write(t); print(nm, len(t))
open(out + '/s1.sql', 'w').write(s1)


# ---- the final form ----
# s1: the structure as one long table (a row a term, annuity payment, FRA part and knot), not turned into columns
long_ = [e for e in extra if e[0] in ('dfp', 'trm')] + [
 ('lng', q("SELECT 'T' AS part, curve, k, j, rl, fa, ca2, ca, cb, ps1, seg, da, db, 0 AS fk, '' AS label, NULL::DATE AS pdate, NULL::DOUBLE AS tau FROM trm"
  " UNION ALL SELECT 'A', 'EUR_3M', f.k, ROW_NUMBER() OVER (PARTITION BY f.k ORDER BY f.pay), 0, f.yf, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, d.seg, d.da, d.db, 0, '', NULL::DATE, NULL::DOUBLE"
  " FROM __let5 AS f JOIN dfp AS d ON f.pay = d.dpay WHERE f.ikind = 'SWAP' AND f.kind = 'FIXED'"
  " UNION ALL SELECT 'F', 'EUR_3M', f.k, ROW_NUMBER() OVER (PARTITION BY f.k ORDER BY g.k), 0, f.yf, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, d.seg, d.da, d.db, g.k, '', NULL::DATE, NULL::DOUBLE"
  " FROM __let6 AS f JOIN __let8 AS p ON f.curve = p.pc AND f.k = p.pk AND f.mat <= p.pp JOIN __let7 AS g ON f.curve = g.curve AND f.v = g.v AND f.mat = g.mat JOIN dfp AS d ON f.pay = d.dpay"
  " UNION ALL SELECT 'K', i.icurve, i.ik, 0, 0, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, 0::DOUBLE, 0, 0::DOUBLE, 0::DOUBLE, 0, i.ilabel, p.pdate, DATEDIFF(DAY, g.v, g.mat)::DOUBLE / 360::DOUBLE"
  " FROM __let4 AS i JOIN __let8 AS p ON i.icurve = p.pc AND i.ik = p.pk LEFT JOIN __let7 AS g ON i.icurve = g.curve AND i.ik = g.k"))]
f1 = ('WITH ' + ',\n'.join('%s AS (%s)' % (n, body[n]) for n in use) + ',\n' + ',\n'.join('"%s" AS (%s)' % (n, b) for n, b in long_) + '\nSELECT * FROM "lng"').replace('CAST(0.0 AS NUMBER(1,1))', '0::DOUBLE').replace('CAST(1.0 AS NUMBER(2,1))', '1::DOUBLE')
def cols_(part, key, pairs, js, zero=True):
    c = lambda col, j: "MAX(CASE WHEN part = '%s' AND j = %d THEN %s END)" % (part, j, col)
    return ', '.join((('COALESCE(%s, 0)' if zero else '%s') % c(col, j)) + ' AS %s_%d' % (n, j) for col, n in pairs for j in js)
def shape(curve, js, src): return ("SELECT k, SUM(ps1) AS pst, " + cols_('T', 'j', (('ca2', 'a2'), ('ca', 'a'), ('cb', 'b')), js) + " FROM %s WHERE curve = '%s' AND part = 'T' GROUP BY k" % (src, curve))
def qcols(curve, n): return "SELECT sid, " + ', '.join('MAX(CASE WHEN qk = %d THEN q END) AS q_%d' % (m, m) for m in range(1, n + 1)) + " FROM quotes WHERE qcurve = '%s' GROUP BY sid" % curve
OK, X = '(w.it > 0 AND ABS(w.dl) <= 1.0E-10::DOUBLE)', '(w.u - w.dl)'
def wlk(name, seed, frm, stp, more=(), kinc=1):
    return ('%s AS (SELECT %s UNION ALL SELECT w.sid, CASE WHEN %s THEN w.k + 1 ELSE w.k END, CASE WHEN %s THEN 0 ELSE w.it + 1 END, %s, CASE WHEN %s THEN 0::DOUBLE ELSE %s END, ' % (name, seed, OK, OK, X, OK, stp)
      + 'CASE WHEN %s THEN %s ELSE w.zp END, CASE WHEN %s THEN w.zp ELSE w.zpp END, CASE WHEN %s AND w.k = 1 THEN EXP(-k.pst * %s) ELSE w.ps END%s FROM %s)' % (OK, X, OK, OK, X, ''.join(', ' + m for m in more), frm))
Z = '0 * e.q'
# s2: EUR_D: the quotes joined a round (each knot's own and the one before it, by a window), the terms' numbers from the knot's row
R_ = 'CASE WHEN e.qp = 0 THEN %s ELSE e.q / e.qp END' % RAISE
cc = lambda j: '(CASE k.rl_%d WHEN 1 THEN -e.q * k.fa_%d WHEN 2 THEN %s WHEN 0 THEN k.fa_%d ELSE 0::DOUBLE END)' % (j, j, R_, j)
f2 = ("WITH RECURSIVE kd AS (SELECT s.*, t.* EXCLUDE (k) FROM (" + shape('EUR_D', D, '$1') + ") AS s JOIN (SELECT k, SUM(CASE WHEN rl = 2 THEN 1 ELSE 0 END) AS np, " + cols_('T', 'j', (('rl', 'rl'), ('fa', 'fa')), D)
   + " FROM $1 WHERE curve = 'EUR_D' AND part = 'T' GROUP BY k) AS t ON s.k = t.k),\nqd AS (" + Q % 'EUR_D' + "),\n"
   + wlk('wd', "e.sid, 1 AS k, 0 AS it, e.q AS u, 0 * e.q AS dl, 0 * e.q AS zp, 0 * e.q AS zpp, 1 + 0 * e.q AS ps FROM (SELECT sid, q FROM quotes WHERE qcurve = 'EUR_D' AND qk = 1) AS e",
         'wd AS w JOIN qd AS e ON w.sid = e.sid AND w.k = e.k AND w.it < 30 JOIN kd AS k ON w.k = k.k', step(X, D, cc, '0::DOUBLE', '(CASE WHEN w.k = 1 THEN 0::DOUBLE ELSE 1::DOUBLE - CASE WHEN k.np > 0 THEN %s ELSE 0::DOUBLE END END)' % R_))
   + '\nSELECT sid, k - 1 AS k, zp AS z FROM wd WHERE it = 0 AND k >= 2')
# s3: EUR_3M: the equations' own numbers only (21 a knot) beside the quote sets; the shapes from the knot's row
kt = ("SELECT k, MAX(CASE WHEN rl = 4 THEN 1 ELSE 0 END) AS rat, MAX(CASE WHEN part = 'K' THEN tau END) AS tau, COUNT_IF(part = 'A') > 0 AS has_a, COUNT_IF(part = 'F') > 0 AS has_f, "
   + cols_('T', 'j', (('rl', 'rl'), ('fa', 'fa'), ('seg', 'sg'), ('da', 'da'), ('db', 'db')), J) + ', ' + cols_('A', 'j', (('fa', 'ay'), ('seg', 'as'), ('da', 'aa'), ('db', 'ab')), J) + ', '
   + cols_('F', 'j', (('fk', 'fk'), ('fa', 'fy'), ('seg', 'fs'), ('da', 'fd'), ('db', 'fb')), range(1, 5)) + " FROM $2 WHERE curve = 'EUR_3M' GROUP BY k")
dv = lambda s, a, b, j: 'EXP(-(k.%s_%d * z.zs[k.%s_%d - 1]::DOUBLE + k.%s_%d * z.zs[k.%s_%d]::DOUBLE))' % (a, j, s, j, b, j, s, j)
e3 = ("SELECT q.sid, q.k, q.q, q.qp, k.rat, k.tau, " + ', '.join('CASE k.rl_%d WHEN 3 THEN k.fa_%d * %s WHEN 4 THEN k.fa_%d ELSE 0::DOUBLE END AS c_%d' % (j, j, dv('sg', 'da', 'db', j), j, j) for j in J)
   + ', CASE WHEN k.has_a THEN ' + ' + '.join('CASE WHEN k.as_%d = 0 THEN 0::DOUBLE ELSE k.ay_%d * %s END' % (j, j, dv('as', 'aa', 'ab', j)) for j in J) + ' END AS an'
   + ', CASE WHEN k.has_f THEN ' + ' + '.join('CASE WHEN k.fs_%d = 0 THEN 0::DOUBLE ELSE k.fy_%d * CASE k.fk_%d WHEN 1 THEN f.q_1 WHEN 2 THEN f.q_2 WHEN 3 THEN f.q_3 ELSE f.q_4 END * %s END' % (m, m, m, dv('fs', 'fd', 'fb', m)) for m in range(1, 5)) + ' END AS fr'
   + " FROM (%s) AS q JOIN zl AS z ON q.sid = z.sid JOIN q4 AS f ON q.sid = f.sid JOIN kt AS k ON q.k = k.k" % (Q % 'EUR_3M'))
ec = ['sid', 'k', 'q', 'qp', 'rat', 'tau'] + ['c_%d' % j for j in J] + ['an', 'fr']
et = ("SELECT sid, k, " + ', '.join('c_%d' % j for j in J) + ", CASE WHEN tau IS NOT NULL THEN -(1::DOUBLE + q * tau) ELSE CASE WHEN anp IS NULL THEN fr ELSE qp * anp END - q * an END - CASE WHEN rat = 1 THEN 0::DOUBLE ELSE %s END AS k0"
      " FROM (SELECT *, LAG(an) OVER (PARTITION BY sid, an IS NULL ORDER BY k) AS anp FROM %s)") % (' + '.join('c_%d' % j for j in J), fence(e3, ', '.join(ec), 3))
q4b = "SELECT sid, " + ', '.join('MAX(CASE WHEN qk = %d THEN q END) AS q_%d' % (m, m) for m in range(1, 5)) + " FROM quotes WHERE qcurve = 'EUR_3M' AND qk <= 4 GROUP BY sid"
f3 = ('WITH RECURSIVE zl AS (' + zl + '), q4 AS (' + q4b + '),\nkt AS (' + kt + '),\nks AS (' + shape('EUR_3M', J, '$2') + '),\neqt AS (' + et + '),\n'
   + wlk('wt', "e.sid, 1 AS k, 0 AS it, e.q AS u, 0 * e.q AS dl, 0 * e.q AS zp, 0 * e.q AS zpp, 1 + 0 * e.q AS ps FROM (SELECT sid, q FROM quotes WHERE qcurve = 'EUR_3M' AND qk = 1) AS e",
         'wt AS w JOIN eqt AS e ON w.sid = e.sid AND w.k = e.k AND w.it < 30 JOIN ks AS k ON w.k = k.k', step(X, J, cd, 'e.k0', None)) + ',\nkn AS (' + ans + ')\n')
fullL = full.replace('JOIN $2 AS k ON n.curve = k.curve AND n.k = k.k', "JOIN $2 AS k ON k.part = 'K' AND n.curve = k.curve AND n.k = k.k")
for nm, tail in (('final', fullL), ('final_sum', summ)):
    tt = '\n->> '.join([f1, up(q(f2)), up(q(f3 + tail))]); open(out + '/' + nm + '.sql', 'w').write(tt); print(nm, [len(x) for x in tt.split('\n->> ')])
