import sys, io, zlib; sys.argv = ["x", "snowflake"]
from desk import *
c = opens(); k = c.cursor()
def run(q):
    try: return k.execute(q).fetchall()
    except Exception as e: return "FAILED " + str(e.raw_msg).replace("\n", " | ")[:420]
k.execute(f"CREATE SCHEMA {G}")
try:
    k.execute(f"USE SCHEMA {G}"); k.execute("CREATE TEMPORARY STAGE st FILE_FORMAT = (TYPE = CSV COMPRESSION = NONE FIELD_OPTIONALLY_ENCLOSED_BY='\"')")
    k.execute("CREATE TEMPORARY TABLE a (id VARCHAR, n BIGINT)")
    lines = [f'r{i},{i}\n' for i in range(1, 300)]
    lines[116] = "r117,x\n"; lines[200] = "r201,y\n"
    k.upload_stream(io.BytesIO(("ID,N\n" + "".join(lines)).encode()), "@st/f.csv")
    R = "'LG#5'"
    k.upload_stream(io.BytesIO(("ID,N\n" + "".join(f"r{i},{i}\n" for i in range(1,300))).encode()), "@st/g.csv")
    for h in (0, 1): print("good ::", run(f"SELECT METADATA$FILE_ROW_NUMBER, $1, $2, REGEXP_SUBSTR($2, '^[0-9]+$') = $2 FROM @st/g.csv LIMIT 3")[:200])
    print("good copy ::", run("COPY INTO a FROM (SELECT $1, CAST(CASE WHEN $2 IS NULL OR REGEXP_SUBSTR($2, '^[0-9]+$') = $2 THEN $2 ELSE 'LG#5,' || METADATA$FILE_ROW_NUMBER || $2 END AS BIGINT) FROM @st) FILES=('g.csv') FILE_FORMAT = (TYPE = CSV SKIP_HEADER=1 COMPRESSION = NONE) FORCE=TRUE"))
    print("bad copy, its text ::", run("COPY INTO a FROM (SELECT $1, CAST(CASE WHEN $2 IS NULL OR REGEXP_SUBSTR($2, '^[0-9]+$') = $2 THEN $2 ELSE 'LG#5,' || METADATA$FILE_ROW_NUMBER || ',' || $2 END AS BIGINT) FROM @st) FILES=('f.csv') FILE_FORMAT = (TYPE = CSV SKIP_HEADER=1 COMPRESSION = NONE) FORCE=TRUE"))
    P = "REGEXP_SUBSTR($2, '^[0-9]+$') = $2"
    for name, e in {
      "as now": f"CASE WHEN $2 IS NULL OR {P} THEN CAST($2 AS BIGINT) ELSE CAST(CAST(CHR(31) || ('LG#5') || CHR(31) AS INTEGER) AS BIGINT) END",
      "as now, with the row": f"CASE WHEN $2 IS NULL OR {P} THEN CAST($2 AS BIGINT) ELSE CAST(CAST(CHR(31) || ('LG#5,' || METADATA$FILE_ROW_NUMBER) || CHR(31) AS INTEGER) AS BIGINT) END",

      "cast outside": f"CAST(CASE WHEN $2 IS NULL OR {P} THEN $2 ELSE 'LG#5' END AS BIGINT)",
      "cast outside, row": f"CAST(CASE WHEN $2 IS NULL OR {P} THEN $2 ELSE 'LG#5,' || METADATA$FILE_ROW_NUMBER END AS BIGINT)",
      "a check beside": f"CASE WHEN CAST(CASE WHEN $2 IS NULL OR {P} THEN NULL ELSE 'LG#5' END AS INTEGER) IS NULL THEN CAST($2 AS BIGINT) END",
      "coalesce": f"COALESCE(CAST(CASE WHEN $2 IS NULL OR {P} THEN NULL ELSE 'LG#5' END AS INTEGER), CAST($2 AS BIGINT))",
    }.items():
        print(name, "::", run(f"COPY INTO a FROM (SELECT $1, {e} FROM @st) FILES=('f.csv') FILE_FORMAT = (TYPE = CSV SKIP_HEADER=1 COMPRESSION = NONE) ON_ERROR = ABORT_STATEMENT FORCE=TRUE")[:200])
finally: k.execute(f"DROP SCHEMA {G} CASCADE")
