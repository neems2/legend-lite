CREATE TABLE cals (cal String, ci Int64) ENGINE = Memory;
INSERT INTO cals VALUES ('TARGET', 1);
CREATE TABLE holiday (hcal String, hd Date32) ENGINE = Memory;
INSERT INTO holiday VALUES ('TARGET', '2026-12-25');
SELECT count() FROM (SELECT "t12"."ci" AS "ci", "t12"."k" AS "k", "t12"."d" AS "d", CASE WHEN toInt64(toDayOfWeek("t12"."d")) <= toInt64(5) AND "t13"."hd" IS NULL THEN toInt64(1) ELSE toInt64(0) END AS "biz", toInt64(toYear("t12"."d")) * toInt64(12) + toInt64(toMonth("t12"."d")) AS "ym", "t12"."ci" * toInt64(100000) + "t12"."k" AS "dk", CAST("t12"."ci" * toInt64(100000) + sumOrNull(CASE WHEN toInt64(toDayOfWeek("t12"."d")) <= toInt64(5) AND "t13"."hd" IS NULL THEN toInt64(1) ELSE toInt64(0) END) OVER (PARTITION BY "t12"."ci" ORDER BY "t12"."k" NULLS LAST) AS Nullable(Int128)) AS "bk"
FROM (
  SELECT "t9"."cal" AS "cal", "t9"."ci" AS "ci", "t11"."k" AS "k", CAST(CASE WHEN (toInt128(toUnixTimestamp64Micro(toDateTime64(toDate32('2026-12-01'), 6, 'UTC'))) + toInt128("t11"."k") * 86400000000) NOT BETWEEN -2208988800000000 AND 10413791999999999 THEN CAST(toInt64(concat(char(31), replaceAll(toString('LG#1'), '\'', char(29)), char(31), substring(toString(rand(2)), 1, 0))) AS Nullable(DateTime64(6, 'UTC'))) ELSE addDays(toDate32('2026-12-01'), "t11"."k") END AS Nullable(Date32)) AS "d"
  FROM "cals" AS "t9"
  ARRAY JOIN arrayMap("__g" -> toInt64("__g"), range(toInt64(0), toInt64(9000))) AS "t11.k"
) AS "t12"
LEFT OUTER JOIN "holiday" AS "t13" ON "t12"."cal" = "t13"."hcal" AND "t12"."d" = "t13"."hd") ;
