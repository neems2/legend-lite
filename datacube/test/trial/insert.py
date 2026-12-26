import sys
sys.path.insert(0, '/tmp/claude-0/s/376982745063/scratchpad/snow')
from sf import run
own = open('/tmp/claude-0/s/376982745063/scratchpad/trial/own.txt').read().strip()
assert own.startswith('lite_grid_')
n = int(sys.argv[1])


def pick(values, salt):
    return f"GET(ARRAY_CONSTRUCT({', '.join(repr(v) for v in values)}), MOD(ABS(HASH(S, '{salt}')), {len(values)}))::VARCHAR"


V = {'ID': "'T' || S", 'SYMBOL': pick(['AAPL', 'MSFT', 'IBM', 'GOOG', 'AMZN', 'TSLA', 'NVDA', 'JPM', 'GS', 'MS', 'BAC', 'C'], 's'),
     'DESK': pick(['Rates', 'Credit', 'FX', 'Equities', 'Commodities', 'Options'], 'd'), 'REGION': pick(['EMEA', 'AMER', 'APAC'], 'r'),
     'TRADER': "'trader' || MOD(ABS(HASH(S, 't')), 200)", 'TRADE_DATE': "DATEADD(DAY, MOD(ABS(HASH(S, 'y')), 700), '2023-01-02'::DATE)",
     'BOOKED_AT': "DATEADD(MICROSECOND, MOD(ABS(HASH(S, 'b')), 60000000000000), '2023-01-02'::TIMESTAMP_NTZ)", 'QTY': "MOD(ABS(HASH(S, 'q')), 100000)",
     'PRICE': "(MOD(ABS(HASH(S, 'p')), 500000000) / 1000000)::NUMBER(18,6)", 'NOTIONAL': "(MOD(ABS(HASH(S, 'n')), 10000000000) / 100)::NUMBER(20,2)",
     'PNL': "(MOD(HASH(S, 'l'), 1000000) / 7)::DOUBLE", 'HEDGED': "MOD(ABS(HASH(S, 'h')), 2) = 0", 'LAKE_DIGEST': "MD5(S::VARCHAR)", 'LAKE_IN_ID': '1', 'LAKE_OUT_ID': '999999999'}
s, a, rows = run(f"SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = '{own.upper()}' AND TABLE_NAME = 'TRADE' ORDER BY ORDINAL_POSITION")
names = [r[0] for r in rows]
run(f"INSERT INTO {own}.TRADE ({', '.join(chr(34) + x + chr(34) for x in names)}) SELECT {', '.join(V.get(x, 'NULL') for x in names)} FROM (SELECT SEQ8() AS S FROM TABLE(GENERATOR(ROWCOUNT => {n})))")
