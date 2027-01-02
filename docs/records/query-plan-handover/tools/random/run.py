import duckdb
def load(v):
    d={};q=None
    for l in open(f'rev830/all-{v}.out'):
        p=l.rstrip('\n').split('\t')
        if p[0]=='Q': q=p[1]
        elif q not in d: d[q]=(p[0],p[1])
    return d
a,b=load('T18bdbg'),load('T19cdbg')
c=duckdb.connect(); c.execute("create table T_PERSON(NAME varchar,AGE bigint,FIRM varchar); create table T_FIRM(F_NAME varchar,CITY varchar); create table T_CITY(C_NAME varchar,COUNTRY varchar)")
c.execute("insert into T_PERSON values('a',9,'x'),('a',8,'a'),('b',7,'b'),('a',1,'z')"); c.execute("insert into T_FIRM values('a','p'),('a','q'),('b','p'),('x','p')"); c.execute("insert into T_CITY values('p','u'),('a','v')")
for q in a:
    if a[q]==b[q]: continue
    r=[]
    for s in (a[q],b[q]):
        try: r.append(c.execute(s[1]).fetchall() if s[0]=='SQL' else s[1][:80])
        except Exception as e: r.append('DBERR '+str(e)[:120])
    print(q,'same' if r[0]==r[1] else ('ORDER' if sorted(map(str,r[0]))==sorted(map(str,r[1])) else 'DIFF'), len(a[q][1]),len(b[q][1]), '' if r[0]==r[1] else r)
    print('   A',a[q][1],'\n   B',b[q][1]); print(r)
