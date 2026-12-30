import duckdb, random
C="auto_detect=false,columns={'a':'VARCHAR','b':'VARCHAR'},delim=',',quote='\"',escape='\"',strict_mode=true,nullstr=''"
for end in ("\n","\r\n","\r"):
  for brk in ("\n","\r\n","\r"):
    b=f'a,"b{brk}c"{end}1,x{end}2,y{end}'.encode(); open('/tmp/q.csv','wb').write(b)
    out=[]
    for h in ("header=true","header=false"):
      try: r=duckdb.connect().execute(f"SELECT * FROM read_csv('/tmp/q.csv',{h},{C})").fetchall(); r="right" if len(r)==(2 if h=="header=true" else 3) else f"ROWS {len(r)}"
      except Exception as e: r="loud"
      out.append(r)
    print("lines end in",repr(end),"header breaks by",repr(brk),out)
R=random.Random(3); c=duckdb.connect(); bad=0
q='''SELECT length(t)-length(replace(t,chr(10),'')) + length(s)-length(replace(s,chr(13),'')) FROM (SELECT t, replace(regexp_replace(t,'"[^"]*"','','g'),chr(13)||chr(10),'') AS s FROM (SELECT ? AS t))'''
for _ in range(2000):
  end=R.choice(["\n","\r\n","\r"]); t="";n=0
  for i in range(R.randint(0,6)):
    v=R.choice(["x","p\nq","p\rq","p\r\nq",'say ""hi""\n','""','a,b\r'])
    t+=f'{i},"{v}"{end}'; n+=1+v.count("\n")
  if c.execute(q,[t]).fetchone()[0]!=n: bad+=1
print("counted otherwise:",bad)
