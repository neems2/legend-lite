import duckdb
t="auto_detect=false,columns={'a':'VARCHAR','b':'VARCHAR'},delim=',',quote='\"',escape='\"',strict_mode=%s"
for b in (b'ID,"N\nx"\r\na,1\r\nb,"2\n3"\r\n', b'ID,"N\nx"\na,1\n', b'ID,"N\r\nx"\na,1\n',b'ID,"N\r\nx"\r\na,1\r\n',b'"ID\nx",N\r\na,1\r\n'):
  open('/tmp/q.csv','wb').write(b)
  for st in ("true","false"):
   for h in ("header=true","header=false","header=false,skip=1","header=false,skip=2"):
    c=duckdb.connect()
    try: r=c.execute(f"SELECT * FROM read_csv('/tmp/q.csv',{h},{t%st})").fetchall()
    except Exception as e: r=str(e).replace("\n"," ")[:90]
    print(b,st,h,r)
