import sys, io; sys.argv = ["x", "snowflake"]
from desk import *
c = opens(); k = c.cursor()
k.execute(f"CREATE SCHEMA {G}")
try:
    k.execute(f"USE SCHEMA {G}"); k.execute("CREATE TEMPORARY STAGE st FILE_FORMAT=(TYPE=JSON COMPRESSION=NONE)")
    k.upload_stream(io.BytesIO(b'{"a":1}\n\n{"a":2}\n{"a":\n3}\n{"a":4} {"a":5}\n{"a":6}'), "@st/j.json")
    print(k.execute("SELECT METADATA$FILE_ROW_NUMBER, $1 FROM @st").fetchall())
    k.execute("CREATE TEMPORARY FILE FORMAT ln TYPE=CSV COMPRESSION=NONE FIELD_DELIMITER=NONE RECORD_DELIMITER='\\n' SKIP_BLANK_LINES=FALSE EMPTY_FIELD_AS_NULL=FALSE NULL_IF=()")
    print(k.execute("SELECT METADATA$FILE_ROW_NUMBER, $1 FROM @st (FILE_FORMAT => 'ln')").fetchall())
    k.execute("CREATE TEMPORARY STAGE cs FILE_FORMAT=(TYPE=CSV COMPRESSION=NONE FIELD_OPTIONALLY_ENCLOSED_BY='\"' SKIP_BLANK_LINES=FALSE EMPTY_FIELD_AS_NULL=FALSE NULL_IF=())")
    k.upload_stream(io.BytesIO(b'A,B\n1,x\n\n2,"p\nq"\n3,z\n'), "@cs/c.csv")
    print(k.execute("SELECT METADATA$FILE_ROW_NUMBER, $1, $2, SUM(COALESCE(REGEXP_COUNT($1,'\\n'),0)+COALESCE(REGEXP_COUNT($2,'\\n'),0)) OVER (PARTITION BY METADATA$FILENAME ORDER BY METADATA$FILE_ROW_NUMBER ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING) FROM @cs").fetchall())
finally: k.execute(f"DROP SCHEMA {G} CASCADE")
