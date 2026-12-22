-- American puts on a tree, as one fold a trade: spot 100, volatility 0.3, rate 0.05, dividend yield 0.02, one year,
-- 1,000 steps. t(trade INT, k DOUBLE) holds each trade's strike. The fold carries one step's list of [the option's value,
-- the stock's price], because the inner lambda cannot read `s` to work the price out. A step pairs each element with the
-- next one ($1 and $2) and works both back.
SELECT trade,
  GET(GET(REDUCE(
    ARRAY_GENERATE_RANGE(0, 1000),
    TRANSFORM(ARRAY_GENERATE_RANGE(0, 1001), l INT -> ARRAY_CONSTRUCT(
      GREATEST(k - 100 * EXP((2 * l - 1000) * 0.009486832980505138::DOUBLE), 0::DOUBLE),
      100 * EXP((2 * l - 1000) * 0.009486832980505138::DOUBLE))),
    (v ARRAY, s INT) -> TRANSFORM(ARRAYS_ZIP(ARRAY_SLICE(v, 0, 1000 - s), ARRAY_SLICE(v, 1, 1001 - s)), e OBJECT -> ARRAY_CONSTRUCT(
      GREATEST(
        k - GET(GET(e, '$1'), 1)::DOUBLE * 1.0095319756211412::DOUBLE,
        0.49918447073743005::DOUBLE * GET(GET(e, '$2'), 0)::DOUBLE + 0.5007655305125491::DOUBLE * GET(GET(e, '$1'), 0)::DOUBLE),
      GET(GET(e, '$1'), 1)::DOUBLE * 1.0095319756211412::DOUBLE))
  ), 0), 0)::DOUBLE AS value
FROM t
