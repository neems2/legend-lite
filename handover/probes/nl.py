import duckdb
o="header=true,auto_detect=false,columns={'a':'VARCHAR','b':'VARCHAR'},delim=',',quote='\"',escape='\"',strict_mode=true"
for b in (b'ID,"N\nx"\r\na,1\r\nb,"2\n3"\r\n', b'ID,"N\nx"\r\n', b'ID,N\r\na,"1\n2"\r\n',b'ID,"N\r\nx"\na,1\n'):
  open('/tmp/q.csv','wb').write(b)
  for x in ("",",new_line=E'\\r\\n'",",new_line=E'\\n'",",new_line='\\r\\n'",",new_line=getvariable('nl')"):
    c=duckdb.connect(); c.execute("SET VARIABLE nl=chr(13)||chr(10)")
    try: r=c.execute(f"SELECT * FROM read_csv('/tmp/q.csv',{o}{x})").fetchall()
    except Exception as e: r=str(e).replace("\n"," ")[:130]
    print(b,x,r)
