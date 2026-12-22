SELECT t6.trade AS trade, t6.v AS v
FROM (
  WITH RECURSIVE __WALK0 AS (SELECT t0."trade" AS trade, t0."k" AS k, 100 AS i, t2.j AS j, greatest(t0."k" - 100.0E0 * exp(CAST(2 * t2.j - 100 AS DOUBLE) * (0.3E0 * sqrt((1.0E0 / 100.0E0)))), 0.0E0) AS v
    FROM trades AS t0
    CROSS JOIN LATERAL (
      SELECT UNNEST(range(0, 100 + 1)) AS j
    ) AS t2
    UNION ALL
    SELECT t4.trade AS trade, t4.k AS k, t4.i - 1 AS i, t4.j AS j, greatest(t4.k - 100.0E0 * exp(CAST(2 * t4.j - (t4.i - 1) AS DOUBLE) * (0.3E0 * sqrt((1.0E0 / 100.0E0)))), exp(0.0E0 - 0.05E0 * (1.0E0 / 100.0E0)) * ((0.5E0 + CASE WHEN 0.3E0 * sqrt((1.0E0 / 100.0E0)) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(0.5E0 * ((0.05E0 - 0.02E0 - 0.5E0 * (0.3E0 * 0.3E0)) * (1.0E0 / 100.0E0)) AS DOUBLE) / CAST(0.3E0 * sqrt((1.0E0 / 100.0E0)) AS DOUBLE)) END) * t4.vup + (1.0E0 - (0.5E0 + CASE WHEN 0.3E0 * sqrt((1.0E0 / 100.0E0)) = 0 THEN error(chr(31) || ('LG#1') || chr(31)) ELSE (CAST(0.5E0 * ((0.05E0 - 0.02E0 - 0.5E0 * (0.3E0 * 0.3E0)) * (1.0E0 / 100.0E0)) AS DOUBLE) / CAST(0.3E0 * sqrt((1.0E0 / 100.0E0)) AS DOUBLE)) END)) * t4.v)) AS v
    FROM (
      SELECT t3.*, LEAD(t3.v) OVER (PARTITION BY t3.trade ORDER BY t3.j NULLS LAST) AS vup
      FROM __WALK0 AS t3
      WHERE t3.i > 0
      QUALIFY LEAD(t3.v) OVER (PARTITION BY t3.trade ORDER BY t3.j NULLS LAST) IS NOT NULL
    ) AS t4)
  SELECT *
  FROM __WALK0 AS t5
) AS t6
WHERE t6.i = 0
ORDER BY t6.trade NULLS LAST