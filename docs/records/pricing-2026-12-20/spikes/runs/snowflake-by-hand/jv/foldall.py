"""The whole bootstrap as one statement with no recursion: foldall.py OUT_DIR [M] -> one.sql (lite's own answer) and one_sum.sql (per-knot sums)"""
import sys, os
here = os.path.dirname(os.path.abspath(__file__)); exec(open(os.path.join(here, 'foldsf.py')).read())
out = sys.argv[1]; M = int(sys.argv[2]) if len(sys.argv) > 2 else 5
f1 = open(os.path.join(here, 'hand/boot/final.sql')).read().split('\n->> ')[0]
assert f1.rstrip().endswith('SELECT * FROM "lng"'); head = f1.rstrip()[:-len('SELECT * FROM "lng"')].rstrip()
tag = lambda part, cols: 'COALESCE(ARRAY_AGG(CASE WHEN "part" = \'%s\' THEN %s END) WITHIN GROUP (ORDER BY "j"), [])' % (part, arr(cols))
K3 = ('SELECT ARRAY_AGG("e") WITHIN GROUP (ORDER BY "k") AS "k3" FROM (SELECT "k", ' + arr(['"k"', 'MAX(CASE WHEN "rl" = 4 THEN 1 ELSE 0 END)', 'MAX(CASE WHEN "part" = \'K\' THEN "tau" END)', 'SUM("ps1")',
       tag('T', ['"rl"', '"fa"', '"seg"', '"da"', '"db"']), tag('A', ['"fa"', '"seg"', '"da"', '"db"']), tag('F', ['"fk"', '"fa"', '"seg"', '"da"', '"db"'])] + [slot(c, j) for j in J for c in ('ca2', 'ca', 'cb')])
      + ' AS "e" FROM "lng" WHERE "curve" = \'EUR_3M\' GROUP BY "k")')
QS = ('SELECT "sid", ' + ', '.join('ARRAY_AGG(CASE WHEN "qcurve" = \'%s\' THEN "q" END) WITHIN GROUP (ORDER BY "qk") AS "%s"' % p for p in (('EUR_D', 'qd'), ('EUR_3M', 'q3'))) + ' FROM "QUOTES" GROUP BY "sid"')
Z = 'SELECT "sid", "q3", ' + low(zd2(M)) + ' AS "zs" FROM "qs" CROSS JOIN "kd" CROSS JOIN "pst"'
# EUR_3M's equations' own numbers, from the first curve's rates; zs = [0, 0, z1, ..]: the segment s reads z(s-1), z(s) = zs[s], zs[s + 1]
def dv(t, i): return 'EXP(-({t}[{b}]::DOUBLE * "zs"[{t}[{a}]::INT]::DOUBLE + {t}[{c}]::DOUBLE * "zs"[{t}[{a}]::INT + 1]::DOUBLE))'.format(t=t, a=i, b=i + 1, c=i + 2)
E = ('SELECT "sid", "q3", "zs", TRANSFORM("k3", e -> TRANSFORM(e[4]::ARRAY, t -> CASE t[0]::INT WHEN 3 THEN t[1]::DOUBLE * %s ELSE t[1]::DOUBLE END)) AS "cs", ' % dv('t', 2)
     + 'TRANSFORM("k3", e -> CASE WHEN ARRAY_SIZE(e[5]) = 0 THEN NULL ELSE REDUCE(e[5]::ARRAY, 0::DOUBLE, (a DOUBLE, t) -> a + CASE WHEN t[1]::INT = 0 THEN 0::DOUBLE ELSE t[0]::DOUBLE * %s END) END) AS "an", ' % dv('t', 1)
     + 'TRANSFORM("k3", e -> CASE WHEN ARRAY_SIZE(e[6]) = 0 THEN NULL ELSE REDUCE(e[6]::ARRAY, 0::DOUBLE, (a DOUBLE, t) -> a + CASE WHEN t[2]::INT = 0 THEN 0::DOUBLE ELSE t[1]::DOUBLE * "q3"[t[0]::INT - 1]::DOUBLE * %s END) END) AS "fr" FROM "z" CROSS JOIN "k3"' % dv('t', 2))
zp, zpp, k_ = 's[e[0]::INT]::DOUBLE', 's[e[0]::INT - 1]::DOUBLE', 'e[0]::INT'
at = lambda j, i: 'e[%d]::DOUBLE' % (7 + 3 * (j - 1) + i)
k0 = ('CASE WHEN NOT IS_NULL_VALUE(e[2]) THEN -(1::DOUBLE + "q3"[{k} - 1]::DOUBLE * e[2]::DOUBLE) ELSE CASE WHEN "an"[{k} - 2]::DOUBLE IS NULL THEN "fr"[{k} - 1]::DOUBLE ELSE "q3"[{k} - 2]::DOUBLE * "an"[{k} - 2]::DOUBLE END - "q3"[{k} - 1]::DOUBLE * "an"[{k} - 1]::DOUBLE END'
      ' - CASE WHEN e[1]::INT = 1 THEN 0::DOUBLE ELSE REDUCE("cs"[{k} - 1]::ARRAY, 0::DOUBLE, (a DOUBLE, u) -> a + u::DOUBLE) END').format(k=k_)
V3 = arr([k0] + [x for j in J for x in ('COALESCE("cs"[%s - 1][%d]::DOUBLE, 0) * EXP(-(%s * %s + %s * %s))' % (k_, j - 1, at(j, 0), zpp, at(j, 1), zp), at(j, 2))] + ['CASE WHEN e[0]::INT = 1 THEN "q3"[0]::DOUBLE ELSE %s END' % zp])
W = 'SELECT "sid", "zs", REDUCE("k3", [0::DOUBLE, 0::DOUBLE], (s, e) -> ARRAY_CAT(s, %s)) AS "zt" FROM "eq" CROSS JOIN "k3"' % solve(V3, 20, M)
KN = ('SELECT "z"."sid", \'EUR_D\' AS "curve", "f".INDEX - 1 AS "k", "f".VALUE::DOUBLE AS "z" FROM "w" AS "z", LATERAL FLATTEN("z"."zs") AS "f" WHERE "f".INDEX >= 2'
      ' UNION ALL SELECT "z"."sid", \'EUR_3M\' AS "curve", "f".INDEX - 1 AS "k", "f".VALUE::DOUBLE AS "z" FROM "w" AS "z", LATERAL FLATTEN("z"."zt") AS "f" WHERE "f".INDEX >= 2')
parts = [('kd', kd('"lng"')), ('pst', 'SELECT SUM("ps1") AS "pst1" FROM "lng" WHERE "curve" = \'EUR_D\' AND "part" = \'T\' AND "k" = 1'), ('k3', K3), ('qs', QS), ('z', fence(Z, 'sid q3 zs', 1)), ('eq', fence(E, 'sid q3 zs cs an fr', 2)), ('w', fence(W, 'sid zs zt', 3)), ('kn', KN)]
full = ('SELECT "n"."sid", "n"."curve", "n"."k", "k"."label", "k"."pdate" AS "kd", "n"."z" FROM "kn" AS "n" JOIN "lng" AS "k" ON "k"."part" = \'K\' AND "n"."curve" = "k"."curve" AND "n"."k" = "k"."k" WHERE "n"."sid" <= 20 OR "n"."sid" IN (97, 1000, 9999, 99999)'
        ' UNION ALL SELECT -1, "curve", COUNT(*), \'\', DATE \'2026-12-21\', 0::DOUBLE FROM "kn" GROUP BY "curve"')
summ = 'SELECT "curve", "k", COUNT(*) AS "n", SUM("z") AS "s", SUM("z" * MOD("sid", 1009)) AS "w" FROM "kn" GROUP BY 1, 2 ORDER BY 1, 2'
os.makedirs(out, exist_ok=True)
for nm, tail in (('one', full), ('one_sum', summ)):
    t = head + ',\n' + ',\n'.join('"%s" AS (%s)' % p for p in parts) + '\n' + tail; open('%s/%s.sql' % (out, nm), 'w').write(t); print(nm, len(t), 'characters,', len(t) - len(head), 'of them the curves')
# ---- the structure gathered into one row, so the statement reads it once ----
def gather(carry):
    ed = arr(['"k"', 'MAX(CASE WHEN "rl" = 2 THEN 1 ELSE 0 END)', 'SUM("ps1")'] + [slot(c, j) for j in D for c in ('rl', 'fa', 'ca2', 'ca', 'cb')])
    e3 = arr(['"k"', 'MAX(CASE WHEN "rl" = 4 THEN 1 ELSE 0 END)', 'MAX(CASE WHEN "part" = \'K\' THEN "tau" END)', 'SUM("ps1")',
       tag('T', ['"rl"', '"fa"', '"seg"', '"da"', '"db"']), tag('A', ['"fa"', '"seg"', '"da"', '"db"']), tag('F', ['"fk"', '"fa"', '"seg"', '"da"', '"db"'])] + [slot(c, j) for j in J for c in ('ca2', 'ca', 'cb')])
    kk = 'SELECT "curve", "k", SUM("ps1") AS "ps", ARRAY_CONSTRUCT(MAX("label"), TO_CHAR(MAX("pdate"), \'YYYY-MM-DD\')) AS "lb", CASE WHEN "curve" = \'EUR_D\' THEN %s END AS "ed", CASE WHEN "curve" = \'EUR_3M\' THEN %s END AS "e3" FROM "lng" GROUP BY "curve", "k"' % (ed, e3)
    g = lambda x, c: 'ARRAY_AGG(CASE WHEN "curve" = \'%s\' THEN %s END) WITHIN GROUP (ORDER BY "k")' % (c, x)
    k = 'SELECT %s AS "kd", %s AS "k3", %s AS "ld", %s AS "l3", MAX(CASE WHEN "curve" = \'EUR_D\' AND "k" = 1 THEN "ps" END) AS "pst1" FROM (%s)' % (g('"ed"', 'EUR_D'), g('"e3"', 'EUR_3M'), g('"lb"', 'EUR_D'), g('"lb"', 'EUR_3M'), kk)
    if carry:
        ks = ', "k3", "ld", "l3"'; kc = ' k3 ld l3'
        z = Z.replace(' FROM "qs" CROSS JOIN "kd" CROSS JOIN "pst"', ks + ' FROM "qs" CROSS JOIN "kall"'); e = E.replace('SELECT "sid", "q3", "zs",', 'SELECT "sid", "q3", "zs"' + ks + ',').replace(' FROM "z" CROSS JOIN "k3"', ' FROM "z"')
        w = W.replace('SELECT "sid", "zs",', 'SELECT "sid", "zs", "ld", "l3",').replace(' CROSS JOIN "k3"', '')
        ps = [('kall', k), ('qs', QS), ('z', fence(z, 'sid q3 zs' + kc, 1)), ('eq', fence(e, 'sid q3 zs cs an fr' + kc, 2)), ('w', fence(w, 'sid zs zt ld l3', 3))]; frm = '"w"'
    else:
        z = Z.replace(' CROSS JOIN "kd" CROSS JOIN "pst"', ' CROSS JOIN "kall"'); e = E.replace('CROSS JOIN "k3"', 'CROSS JOIN "kall"'); w = W.replace('CROSS JOIN "k3"', 'CROSS JOIN "kall"')
        ps = [('kall', k), ('qs', QS), ('z', fence(z, 'sid q3 zs', 1)), ('eq', fence(e, 'sid q3 zs cs an fr', 2)), ('w', fence(w, 'sid zs zt', 3))]; frm = '"w" CROSS JOIN "kall"'
    kn = 'SELECT "sid", CASE WHEN "h".INDEX = 0 THEN \'EUR_D\' ELSE \'EUR_3M\' END AS "curve", "f".INDEX - 1 AS "k", CASE WHEN "h".INDEX = 0 THEN "ld" ELSE "l3" END["f".INDEX - 2] AS "lb", "f".VALUE::DOUBLE AS "z" FROM %s, LATERAL FLATTEN([0, 1]) AS "h", LATERAL FLATTEN(CASE WHEN "h".INDEX = 0 THEN "zs" ELSE "zt" END) AS "f" WHERE "f".INDEX >= 2' % frm
    return ps + [('kn', kn)]
full2 = ('SELECT "sid", "curve", "k", "lb"[0]::VARCHAR AS "label", "lb"[1]::VARCHAR::DATE AS "kd", "z" FROM "kn" WHERE "sid" <= 20 OR "sid" IN (97, 1000, 9999, 99999)'
         ' UNION ALL SELECT -1, "curve", COUNT(*), \'\', DATE \'2026-12-21\', 0::DOUBLE FROM "kn" GROUP BY "curve"')
for c, tg in ((True, 'carry'), (False, 'join')):
    for nm, tail in (('', full2), ('_sum', summ)):
        t = head + ',\n' + ',\n'.join('"%s" AS (%s)' % p for p in gather(c)) + '\n' + tail; open('%s/%s%s.sql' % (out, tg, nm), 'w').write(t); print(tg + nm, len(t))
