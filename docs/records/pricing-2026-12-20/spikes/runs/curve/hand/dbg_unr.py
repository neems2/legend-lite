import os, sys, duckdb
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "..", "..", "pr404-wt", "docs", "records", "pricing-2026-12-20", "spikes", "scripts"))
from curve_setup_tables import setup
import unrolled as U
U.NOCONV = "x%d" % 0  # placeholder replaced below
c = duckdb.connect(); c.execute("SET disabled_optimizers = 'projection_pullup'")
setup(c, "/home/user/legend-lite/core/src/test/resources/pricing-spike")
c.execute("DELETE FROM quotes"); c.execute("INSERT INTO quotes SELECT * FROM quotes_base")
st = dict(U.statements())
U.NOCONV = "NULL"
zw = U.eur_d(8).replace("ELSE NULL END", "ELSE -999.0E0 END")
c.execute("CREATE TABLE qw AS " + st["qw"])
c.execute("CREATE TABLE zw AS " + zw)
ref = c.execute("SELECT k, z FROM read_parquet('ref_1000.parquet') WHERE sid = 0 ORDER BY curve, k").fetchall()
print("ref EUR_3M then EUR_D:", ref)
print("zw:", c.execute("SELECT " + ", ".join("z_%d" % k for k in range(1, 13)) + " FROM zw").fetchone())
yw = U.eur_3m(8).replace("ELSE NULL END", "ELSE -999.0E0 END")
c.execute("CREATE TABLE yw AS " + yw)
print("yw:", c.execute("SELECT " + ", ".join("y_%d" % k for k in range(1, 12)) + " FROM yw").fetchone())
