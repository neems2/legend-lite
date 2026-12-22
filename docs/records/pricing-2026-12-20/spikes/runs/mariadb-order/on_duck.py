import duckdb
c = duckdb.connect()
c.execute("create table e(id int, bonus double, dept text)")
c.execute("insert into e values (1,10.5,'a'),(2,null,'a'),(3,5.25,'b'),(4,2,'b'),(5,1,null),(6,0,'a')")
G = "(CASE WHEN {x} = 0 THEN CAST(error('div') AS DOUBLE) ELSE 100 / {x} END) > 1"
shapes = {
 'two levels': f"select id from (select * from e where bonus <> 0) a where {G.format(x='a.bonus')}",
 'inner join ON one-sided, WHERE raises': f"select a.id from e a join e b on a.id = b.id and a.bonus <> 0 where {G.format(x='a.bonus')}",
 'inner join ON one-sided, a level above raises': f"select id from (select a.id, a.bonus from e a join e b on a.id = b.id and a.bonus <> 0) j where {G.format(x='j.bonus')}",
 'EXISTS filter below, WHERE raises': f"select id from (select * from e x where exists (select 1 from e y where y.id = x.id and y.bonus <> 0)) a where {G.format(x='a.bonus')}",
 'join of a filtered level, raises on the other side': f"select a.id from (select * from e where bonus <> 0) a join e b on a.id = b.id where {G.format(x='b.bonus')}",
}
for n, s in shapes.items():
    try: print('answers', sorted(c.execute(s).fetchall()), '|', n)
    except Exception as x: print('RAISES ', str(x).splitlines()[0][:60], '|', n)
