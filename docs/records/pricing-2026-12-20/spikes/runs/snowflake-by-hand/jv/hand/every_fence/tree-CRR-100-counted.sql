SELECT "t7"."trade" AS "trade", "t7"."v" AS "v"
FROM (
  WITH RECURSIVE "__WALK0" AS (SELECT "t3"."trade" AS "trade", "t3"."k" AS "k", 100 AS "i", "t3"."j" AS "j", greatest_ignore_nulls("t3"."k" - CAST(100.0 AS NUMBER(4,1)) * exp(CAST(2 * "t3"."j" - 100 AS DOUBLE) * (0.3 * sqrt((CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))))), CAST(0.0 AS NUMBER(1,1))) AS "v"
    FROM (
      SELECT 1 AS "__d", "t3".*
      FROM (
        WITH RECURSIVE "__WALK0" AS (SELECT "t0"."trade" AS "trade", "t0"."k" AS "k", 0 AS "j"
          FROM "TRADES" AS "t0"
          UNION ALL
          SELECT "t1"."trade" AS "trade", "t1"."k" AS "k", "t1"."j" + 1 AS "j"
          FROM "__WALK0" AS "t1"
          WHERE "t1"."j" < 100)
        SELECT *
        FROM "__WALK0" AS "t2"
      ) AS "t3"
    ) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS "t3"
    UNION ALL
    SELECT "t5"."trade" AS "trade", "t5"."k" AS "k", "t5"."i" - 1 AS "i", "t5"."j" AS "j", greatest_ignore_nulls("t5"."k" - CAST(100.0 AS NUMBER(4,1)) * exp(CAST(2 * "t5"."j" - ("t5"."i" - 1) AS DOUBLE) * (0.3 * sqrt((CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))))), exp(CAST(0.0 AS NUMBER(1,1)) - 0.05 * (CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) * ((0.5 + CASE WHEN 0.3 * sqrt((CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(0.5 * ((0.05 - 0.02 - 0.5 * (0.3 * 0.3)) * (CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) AS DOUBLE) / CAST(0.3 * sqrt((CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) AS DOUBLE)) END) * "t5"."vup" + (CAST(1.0 AS NUMBER(2,1)) - (0.5 + CASE WHEN 0.3 * sqrt((CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(0.5 * ((0.05 - 0.02 - 0.5 * (0.3 * 0.3)) * (CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) AS DOUBLE) / CAST(0.3 * sqrt((CAST(CAST(1.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(100.0 AS NUMBER(4,1)) AS DOUBLE))) AS DOUBLE)) END)) * "t5"."v")) AS "v"
    FROM (
      SELECT "t4".*, LEAD("t4"."v") OVER (PARTITION BY "t4"."trade" ORDER BY "t4"."j" NULLS LAST) AS "vup"
      FROM "__WALK0" AS "t4"
      WHERE "t4"."i" > 0
      QUALIFY LEAD("t4"."v") OVER (PARTITION BY "t4"."trade" ORDER BY "t4"."j" NULLS LAST) IS NOT NULL
    ) AS "t5")
  SELECT *
  FROM "__WALK0" AS "t6"
) AS "t7"
WHERE "t7"."i" = 0
ORDER BY "t7"."trade" NULLS LAST