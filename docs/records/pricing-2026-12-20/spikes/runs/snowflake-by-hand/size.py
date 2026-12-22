"""expanded.py's measure with every column's table named first (hand-written files leave it out)."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sqlglot
from sqlglot.optimizer.qualify import qualify
import expanded
def size(sql):
    t = sqlglot.parse_one(sql, read='snowflake')
    t = qualify(t, dialect='snowflake', schema={'ONE': {'x': 'INT'}}, identify=False, quote_identifiers=False, validate_qualify_columns=False)
    return expanded.measure(t.sql(dialect='snowflake'))
if __name__ == '__main__':
    for f in sys.argv[1:]:
        try: e, w = size(open(f).read()); print('%8d written out, %6d as written  %s' % (e, w, os.path.basename(f)))
        except Exception as x: print('ERR', type(x).__name__, str(x)[:200], f)
