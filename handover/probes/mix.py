import duckdb
o="header=false,skip=1,auto_detect=false,columns={'a':'VARCHAR','b':'VARCHAR'},delim=',',quote='\"',escape='\"',strict_mode=true"
files={'mix-short':b'ID,N\r\na,"x\ny"\r\nb,2\r\nc\r\nd,1\r\n','mix-long':b'ID,N\r\na,"x\ny"\r\nb,2\r\nc,1,2\r\nd,1\r\n','crlf-short':b'ID,N\r\na,xy\r\nb,2\r\nc\r\nd,1\r\n','lf-crlfcell':b'ID,N\na,"x\r\ny"\nb,2\nc\nd,1\n','mix-good':b'ID,N\r\na,"x\ny"\r\nb,2\r\n'}
for n,b in files.items():
  open('/tmp/q.csv','wb').write(b); 
  i=b.find(b'c')
  for x in ("",",new_line='\\r\\n'",",new_line='\\n'"):
    c=duckdb.connect()
    r=[]
    for extra in (",store_rejects=true",""):
      try: r.append(c.execute(f"SELECT * FROM read_csv('/tmp/q.csv',{o}{extra}{x})").fetchall())
      except Exception as e: r.append(str(e).replace("\n"," ")[:90])
    try: r.append(c.execute("select line, line_byte_position,byte_position,error_type,csv_line from reject_errors").fetchall())
    except Exception as e: r.append("no table")
    print(n,x,"true byte (1-based)",i+1,r)
print("----")
for n,b in files.items():
  for eol in (b"",b"tail"):
    open('/tmp/q.csv','wb').write(b if not eol else b.rstrip(b"\r\n"))
    i=b.find(b'c')
    for what in ("count(*)","count(a)+count(b)","count(concat(a,b))"):
      c=duckdb.connect()
      try: r=c.execute(f"SELECT {what} FROM read_csv('/tmp/q.csv',{o},store_rejects=true)").fetchall()
      except Exception as e: r=str(e)[:200]
      try: r=(r,c.execute("select line_byte_position from reject_errors").fetchall())
      except Exception as e: r=(r,"no table")
      print(n,eol,what,i+1,r)
