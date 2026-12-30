import duckdb
f="/tmp/claude-0/s/873238964811/scratchpad/blank.csv"; open(f,"w").write('A,B\n1,x\n\n2,"p\nq"\n\n\n3,z\n')
c=duckdb.connect()
o="header=true, delim=',', quote='\"', escape='\"', auto_detect=false, nullstr='', columns={'A':'VARCHAR','B':'VARCHAR'}"
for extra in ("strict_mode=true","strict_mode=true, null_padding=true","strict_mode=false, null_padding=true, parallel=false","strict_mode=true, ignore_errors=true, store_rejects=true"):
    try: print(extra, c.execute(f"SELECT row_number() OVER (), * FROM read_csv('{f}', {o}, {extra})").fetchall())
    except Exception as e: print(extra, str(e)[:200])
print(c.execute(f"SELECT row_number() OVER (), line FROM read_csv('{f}', header=false, delim=chr(1), quote='', escape='', auto_detect=false, strict_mode=true, nullstr='', columns={{'line':'VARCHAR'}})").fetchall())
print(c.execute("SELECT count(*) FROM read_csv($1, header=false, delim=chr(1), quote='', escape='', auto_detect=false, columns={'line':'VARCHAR'}), read_text($1)", [f]).fetchall())
print(c.execute("SELECT length(content)-length(replace(content,chr(10),'')) FROM read_text(?)", [f]).fetchall())
open(f,"w").write('A,B\n1,x\n2\n3,z,9\n')
print(c.execute(f"SELECT * FROM read_csv('{f}', {o}, strict_mode=true, ignore_errors=true, store_rejects=true)").fetchall()); print(c.execute("SELECT line, line_byte_position, column_idx, error_type, error_message FROM reject_errors").fetchall())
