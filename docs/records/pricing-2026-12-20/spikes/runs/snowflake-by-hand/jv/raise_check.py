import os,re,sys,uuid
import snowflake.connector
props={}
for line in open(os.path.expanduser('~/.legendlite/cloud-snowflake.properties')):
    line=line.strip()
    if line and not line.startswith('#') and '=' in line:
        k,v=line.split('=',1); props[k.strip()]=v.strip().replace('\\:',':').replace('\\=','=')
host=re.match(r'jdbc:snowflake://([^/?]+)',props['snowflake.url']).group(1)
role=re.search(r'role=([^&]+)',props['snowflake.url'])
a=dict(host=host,account=host.split('.snowflakecomputing.com')[0],user=props['snowflake.property.user'],
  private_key_file=props['snowflake.property.private_key_file'],private_key_file_pwd=props.get('snowflake.property.private_key_file_pwd'),
  warehouse=props['snowflake.warehouse'],database=props['snowflake.database'],
  session_parameters={'USE_CACHED_RESULT':False,'QUERY_TAG':'lite compile probe','STATEMENT_TIMEOUT_IN_SECONDS':60})
if role: a['role']=role.group(1)
con=snowflake.connector.connect(**a); c=con.cursor()
s='LITE_PROBE_'+uuid.uuid4().hex[:12].upper(); c.execute(f'CREATE SCHEMA "{s}"')
try:
    c.execute(f'USE SCHEMA "{s}"')
    c.execute('CREATE TABLE T1 (ID INT, O INT, X DOUBLE)'); c.execute('INSERT INTO T1 VALUES (1,5,2.0),(2,6,0.0),(3,5,4.0)')
    c.execute('CREATE TABLE T2 (K INT, N INT)'); c.execute('INSERT INTO T2 VALUES (5,1)')
    v="CASE WHEN X = 0 THEN CAST(CHR(31) || 'LG#1' AS DOUBLE) ELSE 1 / X END"
    plain=f'(SELECT ID, O, {v} AS V FROM T1) AS A'
    kept=f'(SELECT ID, O, {v} AS V, 1 AS "__d" FROM T1) UNPIVOT ("__o" FOR "__c" IN ("__d")) AS A'
    for what,q in (('the program filters the level','SELECT A.ID, A.V FROM {} WHERE A.O = 5 ORDER BY 1'),
                   ('a filter on the other side of a join (derived)','SELECT A.ID, A.V FROM {} JOIN T2 ON A.O = T2.K WHERE T2.K = 5 ORDER BY 1'),
                   ('a join drops the row, no filter','SELECT A.ID, A.V FROM {} JOIN T2 ON A.O = T2.K ORDER BY 1'),
                   ('the reader skips the value under a test','SELECT A.ID, CASE WHEN A.O = 5 THEN A.V END FROM {} ORDER BY 1'),
                   ('nothing drops or skips it','SELECT A.ID, A.V FROM {} ORDER BY 1')):
        for form,src in (('today',plain),('kept',kept)):
            try: c.execute(q.format(src)); out=c.fetchall()
            except Exception as e: out='RAISES '+re.sub(r'\(request_id.*','',str(e).replace('\n',' '))[:90]
            print(f'{what:50} {form:6} {out}')
finally:
    c.execute(f'DROP SCHEMA IF EXISTS "{s}"'); con.close()
