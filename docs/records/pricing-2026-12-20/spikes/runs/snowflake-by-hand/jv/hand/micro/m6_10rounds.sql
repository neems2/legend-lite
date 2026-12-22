WITH RECURSIVE "Z" AS (SELECT "id", "x" AS "u", 0 AS "k" FROM "R" UNION ALL SELECT "Z"."id", "Z"."u" * 0.99::DOUBLE, "Z"."k" + 1 FROM "Z" WHERE "Z"."k" < 10)
SELECT COUNT(*), SUM("u") FROM "Z"