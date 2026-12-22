WITH "__let0" AS (SELECT "t28"."j" AS "nj", "t28"."d" * (CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t28"."__v1" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t28"."e" * "t28"."e" AS DOUBLE) / CAST("t28"."__v1" AS DOUBLE)) END - CASE WHEN CASE WHEN CAST("t28"."__v1" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE sqrt("t28"."__v1") END = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t28"."e" * sqrt(CAST(3.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(CASE WHEN CAST("t28"."__v1" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE sqrt("t28"."__v1") END AS DOUBLE)) END AS DOUBLE) / CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE)) AS "wd", "t28"."d" * (CAST(CAST(2.0 AS NUMBER(2,1)) - CASE WHEN "t28"."__v1" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t28"."e" * "t28"."e" AS DOUBLE) / CAST("t28"."__v1" AS DOUBLE)) END AS DOUBLE) / CAST(CAST(3.0 AS NUMBER(2,1)) AS DOUBLE)) AS "wm", "t28"."d" * (CAST(CAST(1.0 AS NUMBER(2,1)) + CASE WHEN "t28"."__v1" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t28"."e" * "t28"."e" AS DOUBLE) / CAST("t28"."__v1" AS DOUBLE)) END + CASE WHEN CASE WHEN CAST("t28"."__v1" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE sqrt("t28"."__v1") END = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST("t28"."e" * sqrt(CAST(3.0 AS NUMBER(2,1))) AS DOUBLE) / CAST(CASE WHEN CAST("t28"."__v1" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#2') || CHR(31) AS DOUBLE) ELSE sqrt("t28"."__v1") END AS DOUBLE)) END AS DOUBLE) / CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE)) AS "wu"
  FROM (
    SELECT 1 AS "__d", "t27"."j" AS "j", exp(CAST(0.0 AS NUMBER(1,1)) - CAST("t27"."j" AS DOUBLE) * (CASE WHEN CAST("t27"."__v0" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#3') || CHR(31) AS DOUBLE) ELSE sqrt("t27"."__v0") END * sqrt(CAST(3.0 AS NUMBER(2,1)))) * (CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(600.0 AS NUMBER(4,1)) AS DOUBLE))) AS "d", CAST("t27"."j" AS DOUBLE) * (CASE WHEN CAST("t27"."__v0" AS DOUBLE) < 0 THEN CAST(CHR(31) || ('LG#3') || CHR(31) AS DOUBLE) ELSE sqrt("t27"."__v0") END * sqrt(CAST(3.0 AS NUMBER(2,1)))) * (exp(CAST(0.0 AS NUMBER(1,1)) - 0.1 * (CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(600.0 AS NUMBER(4,1)) AS DOUBLE))) - CAST(1.0 AS NUMBER(2,1))) AS "e", CASE WHEN CAST(2.0 AS NUMBER(2,1)) * 0.1 = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(0.01 * 0.01 AS DOUBLE) / CAST(CAST(2.0 AS NUMBER(2,1)) * 0.1 AS DOUBLE)) END * (CAST(1.0 AS NUMBER(2,1)) - exp(CAST(0.0 AS NUMBER(1,1)) - CAST(2.0 AS NUMBER(2,1)) * 0.1 * (CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(600.0 AS NUMBER(4,1)) AS DOUBLE)))) AS "__v1"
    FROM (
      SELECT 1 AS "__d", CAST("t2".VALUE AS BIGINT) AS "j", CASE WHEN CAST(2.0 AS NUMBER(2,1)) * 0.1 = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(0.01 * 0.01 AS DOUBLE) / CAST(CAST(2.0 AS NUMBER(2,1)) * 0.1 AS DOUBLE)) END * (CAST(1.0 AS NUMBER(2,1)) - exp(CAST(0.0 AS NUMBER(1,1)) - CAST(2.0 AS NUMBER(2,1)) * 0.1 * (CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(600.0 AS NUMBER(4,1)) AS DOUBLE)))) AS "__v0"
      FROM "ONE" AS "t0"
      CROSS JOIN LATERAL FLATTEN(INPUT => ARRAY_GENERATE_RANGE(0 - 108, 108 + 1)) AS "t2"
    ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t27"
  ) UNPIVOT INCLUDE NULLS ("__o" FOR "__c" IN ("__d")) AS "t28"), "__let1" AS (SELECT "t9"."n" AS "n", "t9"."j" AS "j", "t9"."v" AS "v"
  FROM (
    WITH RECURSIVE "__WALK0" AS (SELECT 0 AS "n", "t4"."nj" AS "j", CAST(1.0 AS NUMBER(2,1)) AS "v"
      FROM "__let0" AS "t4"
      UNION ALL
      SELECT "t6"."n" + 1 AS "n", "t6"."j" AS "j", "t7"."wd" * CASE WHEN "t6"."dn" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t6"."dn" END + "t7"."wm" * "t6"."v" + "t7"."wu" * CASE WHEN "t6"."up" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t6"."up" END AS "v"
      FROM (
        SELECT "t5"."n" AS "n", "t5"."j" AS "j", "t5"."v" AS "v", LAG("t5"."v") OVER (ORDER BY "t5"."j" NULLS LAST) AS "dn", LEAD("t5"."v") OVER (ORDER BY "t5"."j" NULLS LAST) AS "up"
        FROM "__WALK0" AS "t5"
        WHERE "t5"."n" < 600
      ) AS "t6"
      JOIN "__let0" AS "t7" ON "t6"."j" = "t7"."nj")
    SELECT "t8"."n" AS "n", "t8"."j" AS "j", "t8"."v" AS "v"
    FROM "__WALK0" AS "t8"
  ) AS "t9"), "__let2" AS (SELECT "t10"."n" AS "t", CASE WHEN "t10"."v" = 0 THEN CAST(CHR(31) || ('LG#1') || CHR(31) AS DOUBLE) ELSE (CAST(exp(CAST(0.0 AS NUMBER(1,1)) - 0.03 * (CAST("t10"."n" AS DOUBLE) * (CAST(CAST(6.0 AS NUMBER(2,1)) AS DOUBLE) / CAST(CAST(600.0 AS NUMBER(4,1)) AS DOUBLE)))) AS DOUBLE) / CAST("t10"."v" AS DOUBLE)) END AS "c"
  FROM "__let1" AS "t10"
  WHERE "t10"."j" = 0 AND MOD(MOD("t10"."n", 100) + 100, 100) = 0), "__let3" AS (SELECT "t16"."xi" AS "xi", "t16"."j" AS "xj", CAST(100.0 AS NUMBER(4,1)) * "t16"."xc" - "t16"."last" AS "e", "t16"."y" AS "y"
  FROM (
    SELECT "t12"."xi" AS "xi", "t12"."xc" AS "xc", "t15"."j" AS "j", SUM(CASE WHEN "t13"."t" = 600 THEN CAST(100.0 AS NUMBER(4,1)) * "t13"."c" * "t15"."v" ELSE CAST(0.0 AS NUMBER(1,1)) END) AS "last", SUM(CAST(100.0 AS NUMBER(4,1)) * "t13"."c" * "t15"."v") AS "y"
    FROM (
      SELECT "t11"."t" AS "xi", "t11"."c" AS "xc"
      FROM "__let2" AS "t11"
      WHERE "t11"."t" > 0 AND "t11"."t" < 600
    ) AS "t12"
    JOIN "__let2" AS "t13" ON "t13"."t" > "t12"."xi"
    JOIN (
      SELECT "t14"."n" AS "n", "t14"."j" AS "j", "t14"."v" AS "v"
      FROM "__let1" AS "t14"
      WHERE "t14"."n" > 0 AND MOD(MOD("t14"."n", 100) + 100, 100) = 0
    ) AS "t15" ON "t15"."n" = "t13"."t" - "t12"."xi"
    GROUP BY "t12"."xi", "t12"."xc", "t15"."j"
  ) AS "t16")
SELECT "t26"."trade" AS "trade", "t26"."v" AS "o"
FROM (
  WITH RECURSIVE "__WALK0" AS (SELECT "t19"."trade" AS "trade", "t19"."k" AS "k", "t18"."xi" AS "i", "t18"."xj" AS "j", greatest_ignore_nulls("t18"."e" - "t19"."k" * "t18"."y", CAST(0.0 AS NUMBER(1,1))) AS "v"
    FROM (
      SELECT "t17"."xi" AS "xi", "t17"."xj" AS "xj", "t17"."e" AS "e", "t17"."y" AS "y"
      FROM "__let3" AS "t17"
      WHERE "t17"."xi" = 5 * 100
    ) AS "t18"
    JOIN "TRADES" AS "t19" ON TRUE
    UNION ALL
    SELECT "t23"."trade" AS "trade", "t23"."k" AS "k", "t23"."i" - 1 AS "i", "t23"."j" AS "j", CASE WHEN "t24"."e" IS NULL THEN "t23"."w" ELSE greatest_ignore_nulls("t23"."w", "t24"."e" - "t23"."k" * "t24"."y") END AS "v"
    FROM (
      SELECT "t21"."trade" AS "trade", "t21"."k" AS "k", "t21"."i" AS "i", "t21"."j" AS "j", "t22"."wd" * CASE WHEN "t21"."dn" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t21"."dn" END + "t22"."wm" * "t21"."v" + "t22"."wu" * CASE WHEN "t21"."up" IS NULL THEN CAST(0.0 AS NUMBER(1,1)) ELSE "t21"."up" END AS "w"
      FROM (
        SELECT "t20"."trade" AS "trade", "t20"."k" AS "k", "t20"."i" AS "i", "t20"."j" AS "j", "t20"."v" AS "v", LAG("t20"."v") OVER (PARTITION BY "t20"."trade" ORDER BY "t20"."j" NULLS LAST) AS "dn", LEAD("t20"."v") OVER (PARTITION BY "t20"."trade" ORDER BY "t20"."j" NULLS LAST) AS "up"
        FROM "__WALK0" AS "t20"
        WHERE "t20"."i" > 0
      ) AS "t21"
      JOIN "__let0" AS "t22" ON "t21"."j" = "t22"."nj"
    ) AS "t23"
    LEFT OUTER JOIN "__let3" AS "t24" ON "t24"."xi" = "t23"."i" - 1 AND "t24"."xj" = "t23"."j")
  SELECT "t25"."trade" AS "trade", "t25"."i" AS "i", "t25"."j" AS "j", "t25"."v" AS "v"
  FROM "__WALK0" AS "t25"
) AS "t26"
WHERE "t26"."i" = 0 AND "t26"."j" = 0
ORDER BY "t26"."trade" NULLS LAST