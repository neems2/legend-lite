import sf
own,_,_=sf.roles(); c=sf.connect(own)
q=lambda s:c.cursor().execute(s).fetchall()
print('now',q("select current_timestamp()::varchar")[0][0])
for r in q("show terse schemas like 'T\\\\_\\\\_%'")+q("show terse schemas like 'LITE_%'"):
    print(r[0],r[1], [ (v[0].strftime('%H:%M:%S'),v[1]) for v in q(f'show terse views in schema "{r[1]}"')][:6], len(q(f'show terse tables in schema "{r[1]}"')))
