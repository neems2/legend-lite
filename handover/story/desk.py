"""The desk: three regions' trades and one price file an evening. python desk.py duckdb|postgres|snowflake"""
import contextlib, os, re, sys, time, uuid, tempfile, json
from pathlib import Path
sys.path.insert(0, os.environ.get("LITE_PY", "/home/user/legend-lite/python"))
import legend_lite as ll
ON = sys.argv[1]
D = Path(tempfile.mkdtemp(prefix="desk_", dir=os.path.dirname(__file__)))
G = f"desk_{uuid.uuid4().hex[:8]}"
if ON == "duckdb":
    import duckdb
    conn = f"type: DuckDB; specification: DuckDB {{ path: '{D}/lake.duckdb'; }}; auth: Test;"
    def opens():
        c = duckdb.connect(f"{D}/lake.duckdb"); c.execute("SET disabled_optimizers = 'projection_pullup'"); return c
elif ON == "postgres":
    import psycopg
    conn = "type: Postgres; specification: Static { name: 'lake'; host: 'localhost'; port: 54329; }; auth: Test;"
    opens = lambda user="postgres": psycopg.connect(f"host=127.0.0.1 port=54329 user={user} dbname=lake")
else:
    import snowflake.connector
    SAID = {n.strip(): re.sub(r"\\(.)", r"\1", v.strip()) for n, _, v in (l.partition("=") for l in Path("/root/.legendlite/cloud-pct.properties").read_text().split("\n") if "=" in l and not l.startswith("#"))}
    A, R, C, ROLE = re.search(r"//([^.]+)\.([^.]+)\.([^.]+)\.snowflakecomputing\.com/.*[?&]role=([^&]+)", SAID["snowflake.url"]).groups()
    conn = f"type: Snowflake; specification: Snowflake {{ name: '{SAID['snowflake.database']}'; account: '{A}'; warehouse: '{SAID['snowflake.warehouse']}'; region: '{R}'; cloudType: '{C}'; role: '{ROLE}'; }}; auth: SnowflakePublic {{ publicUserName: 'u'; privateKeyVaultReference: 'K'; passPhraseVaultReference: 'P'; }};"
    def opens(**m):
        return snowflake.connector.connect(account=f"{A}.{R}.{C}", user=SAID["snowflake.property.user"], authenticator="SNOWFLAKE_JWT", private_key_file=SAID["snowflake.property.private_key_file"], private_key_file_pwd=SAID["snowflake.property.private_key_file_pwd"], warehouse=SAID["snowflake.warehouse"], database=SAID["snowflake.database"], role=ROLE, **m)
def model(fmt="CSV(parseHeader=true, quoteCharacter='\"')", tag="", write="BatchMilestoned", more="", kind="Delta"):
    return f"""###Pure
Profile lake::landing {{ tags: [keepAtLeast]; }}
Class desk::Info {{ businessDate: StrictDate[1]; }}
###Lakehouse
Ingest {tag} desk::Trades {kind}<{fmt}> writeMode={write} datasetGroup={G} batchAttributesType=desk::Info
[ TRADE( ID: Varchar(20)[1], DAY: StrictDate[1], BOOK: Varchar(12), SKU: Varchar(12)[1], QTY: BigInt[1]{more} ) pk=[ ID ];
  PRICE( SKU: Varchar(12)[1], PX: Decimal(18,4) ) pk=[ SKU ]; ]
Ingest desk::Views datasetGroup={G} autoTrigger=true batchAttributesType=desk::Info
[ VALUED( |#I{{desk::Trades.TRADE}}#{'' if write=='AppendOnly' else '->latest()'}->select(~[ID, SKU, QTY])->join(#I{{desk::Trades.PRICE}}#{'' if write=='AppendOnly' else '->latest()'}->select(~[SKU, PX])->rename(~SKU, ~PSKU), meta::pure::functions::relation::JoinKind.LEFT, {{t, p|$t.SKU == $p.PSKU}})->select(~[ID, SKU, QTY, PX]) ) pk=[ ID ] writeMode=BatchMilestoned; ]
Deployment desk::D {{ deploys: [ desk::Trades, desk::Views, {G}::Desk ]; history: desk::H; }}
###DataProduct
DataProduct {G}::Desk {{ title: 'Desk' accessPoints: [ tables ('Its tables') [ valued ('Trades at their prices'): LH(|#I{{desk::Views.VALUED}}#->latest()) ] ] }}
###Relational
Database desk::DB ( )
###Connection
RelationalDatabaseConnection desk::H {{ store: desk::DB; {conn} }}
"""
def sql(text, **k):
    with contextlib.closing(opens(**k)) as c:
        r = c.cursor().execute(text) if ON != "duckdb" else c.execute(text)
        try: rows = r.fetchall()
        except Exception: rows = []
        if ON == "postgres": c.commit()
        return rows
def file(name, text, folder=""):
    p = D / folder / name; p.parent.mkdir(parents=True, exist_ok=True)
    p.write_bytes(text if isinstance(text, bytes) else text.encode()); return str(p)
def rows(r): return [' '.join(f'{k}={v}' for k, v in x.items() if v is not None) for x in r]
def load(m, day, files, **k):
    t = time.time()
    try: said = rows(ll.load(m, "desk::D", "desk::Trades", files, attributes={"businessDate": day}, opens=opens, **k))
    except Exception as e: said = f"{type(e).__name__}: {str(e).splitlines()[0][:300]}"
    return said, round(time.time() - t, 2)
def show(what, got): print(f"- {what}\n    {got}", flush=True)
def drop():
    if ON != "duckdb":
        for g in (G, G + "__desk"): sql(f"DROP SCHEMA IF EXISTS {g} CASCADE")
