"""The quote deltas as one statement: the triangular system solved by one fold a trade, in place of the matrix's inverse by repeated squaring: deltasone.py OUT_DIR"""
import sys, os, re
here = os.path.dirname(os.path.abspath(__file__)); out = sys.argv[1]
exec(open(os.path.join(here, 'flow.py')).read().split("if __name__")[0].replace("src, out, ks = sys.argv[1], sys.argv[2], sys.argv[3:]", "")); out = sys.argv[1]
t = open(os.path.join(here, 'hand/l_keys/curves-quote-deltas.sql')).read(); parts, rest = split(t)
keep = [(n, b) for n, b in parts if int(re.sub(r'\D', '', n)) <= 16]
g = rest[rest.index('  SELECT "t336"."ii" AS "ii"'):rest.index(') AS "t350" ON')]
def fence(sql, cols, n): return 'SELECT %s FROM (SELECT 1 AS "__d%s", "f%s".* FROM (%s) AS "f%s") UNPIVOT ("__o%s" FOR "__c%s" IN ("__d%s"))' % (', '.join('"%s"' % c for c in cols.split()), n, n, sql, n, n, n, n)
new = [
 # the instruments, last first: p is an instrument's place in the order they are solved
 ('ii', 'SELECT "trade" AS "it", "curve", "k", CASE WHEN "curve" = \'EUR_D\' THEN 0 ELSE 100 END + "k" AS "c", ROW_NUMBER() OVER (ORDER BY CASE WHEN "curve" = \'EUR_D\' THEN 0 ELSE 100 END + "k" DESC) - 1 AS "p" FROM "CINST"'),
 # the steps: for each c, one per instrument r solved before it, then one that keeps c's own value
 ('st', 'SELECT ARRAY_AGG(ARRAY_CONSTRUCT("c", "r")) WITHIN GROUP (ORDER BY "p", "r" DESC) AS "st" FROM (SELECT "a"."c", "a"."p", "b"."p" AS "r" FROM "ii" AS "a" JOIN "ii" AS "b" ON "b"."p" < "a"."p" UNION ALL SELECT "c", "p", -1 FROM "ii") AS "x"'),
 # a trade's deltas to the knots as one object, and beside every trade the instruments' own
 ('tr', 'SELECT "x".*, ARRAY_AGG(CASE WHEN "x"."c" IS NOT NULL THEN ARRAY_CONSTRUCT("x"."c", GET("x"."dd", "x"."c"::VARCHAR), "x"."dd") END) WITHIN GROUP (ORDER BY "x"."c" DESC) OVER () AS "inst" FROM (SELECT "d"."trade", "i"."c", OBJECT_AGG("d"."l"::VARCHAR, "d"."d"::VARIANT) AS "dd" FROM "__let15" AS "d" LEFT JOIN "ii" AS "i" ON "d"."trade" = "i"."it" GROUP BY "d"."trade", "i"."c") AS "x"'),
 ('w', fence('SELECT "trade", "inst", REDUCE("st", ARRAY_CONSTRUCT(NULL, ARRAY_CONSTRUCT()), (s, e) -> CASE WHEN e[1]::INT >= 0 THEN ARRAY_CONSTRUCT(CASE WHEN s[1][e[1]::INT]::DOUBLE IS NULL OR "inst"[e[1]::INT][2][e[0]::VARCHAR]::DOUBLE IS NULL THEN s[0]::DOUBLE ELSE COALESCE(s[0]::DOUBLE, 0) - "inst"[e[1]::INT][2][e[0]::VARCHAR]::DOUBLE / "inst"[e[1]::INT][1]::DOUBLE * s[1][e[1]::INT]::DOUBLE END, s[1])'
   ' ELSE ARRAY_CONSTRUCT(NULL, ARRAY_APPEND(s[1], CASE WHEN "dd"[e[0]::VARCHAR]::DOUBLE IS NULL THEN s[0]::DOUBLE ELSE "dd"[e[0]::VARCHAR]::DOUBLE + COALESCE(s[0]::DOUBLE, 0) END)) END)[1] AS "w" FROM "tr" CROSS JOIN "st"', 'trade inst w', 7)),
 ('g', g)]
fin = ('SELECT "w"."trade", "i"."curve", "i"."k", 0::DOUBLE - "f".VALUE::DOUBLE / "w"."inst"["f".INDEX][1]::DOUBLE * "g"."g" AS "delta" FROM "w", LATERAL FLATTEN("w"."w") AS "f" JOIN "ii" AS "i" ON "i"."p" = "f".INDEX JOIN "g" ON "g"."ii" = "i"."c" WHERE "f".VALUE::DOUBLE IS NOT NULL ORDER BY 1, 2, 3')
os.makedirs(out, exist_ok=True); s = 'WITH ' + ',\n'.join('%s AS (%s)' % (n, b) for n, b in keep) + ',\n' + ',\n'.join('"%s" AS (%s)' % p for p in new) + '\n' + fin
open(out + '/deltas.sql', 'w').write(s); print(len(s), 'characters against', len(t))
