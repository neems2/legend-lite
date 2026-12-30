import duckdb, random, itertools
R=random.Random(1)
J="header=false,auto_detect=false,columns={'line':'VARCHAR'},delim='\x01',quote='',escape='',strict_mode=true,nullstr=''"
C="header=true,auto_detect=false,columns={'a':'VARCHAR','b':'VARCHAR'},delim=',',quote='\"',escape='\"',strict_mode=true,nullstr=''"
bad={}
def run(kind,opts,b,want):
    open('/tmp/q.csv','wb').write(b); c=duckdb.connect()
    try: got=c.execute(f"SELECT * FROM read_csv('/tmp/q.csv',{opts})").fetchall()
    except Exception as e: bad.setdefault((kind,'loud'),[]).append(b); return
    if got!=want: bad.setdefault((kind,'SILENT'),[]).append((b,got))
    else: bad.setdefault((kind,'right'),[]).append(b)
for _ in range(400):
    n=R.randint(1,5); rows=[f'{{"a":{i}}}' for i in range(n)]; ends=[R.choice(["\n","\r\n"]) for _ in rows]
    run('json mixed ends',J,"".join(r+e for r,e in zip(rows,ends)).encode(),[(r,) for r in rows])
    cells=[(str(i),R.choice(["x","x\ny","x\r\ny","x\ry"])) for i in range(n)]
    for e in ("\n","\r\n","\r"):
        run('csv one end, any break '+repr(e),C,("a,b"+e+"".join(f'{a},"{b}"{e}' for a,b in cells)).encode(),cells)
    run('csv mixed ends',C,("a,b"+R.choice(["\n","\r\n"])+"".join(f'{a},{b}{e}' for (a,b),e in zip([(a,"x") for a,_ in cells],ends))).encode(),[(a,"x") for a,_ in cells])
for k,v in sorted(bad.items()): print(k,len(v),v[0] if k[1]!='right' else '', v[-1] if k[1]=='SILENT' else '')
