# a view reached through a database that includes its own and declares a join, or a table, of the same name
import sys
T='''=== %s
#Q %s
###Pure
Class t::C { e: Integer[0..1]; n: String[0..1]; d: t::D[*]; }
Class t::D { v: Integer[0..1]; w: String[0..1]; }
###Relational
Database t::B
(
  Table T (ID INTEGER PRIMARY KEY, N VARCHAR(20), K INTEGER, Q DOUBLE, X INTEGER, FK INTEGER)
  Table F (ID INTEGER PRIMARY KEY, K INTEGER)
  Join J(T.FK = F.ID)
  View V (id: T.ID PRIMARY KEY, k: T.K, f: @J | F.K)
  View W (id: @J | F.ID, k: @J | F.K)
  View P (id: T.ID PRIMARY KEY, k: T.K, n: T.N)
  Join VF(V.id = F.ID)
  Join PF(P.k = F.ID)
  Join WF(W.id = F.ID)
)
Database t::DB
(
  include t::B
  %s
)
###Mapping
%s
###Connection
RelationalDatabaseConnection t::X { store: t::DB; type: %s; auth: %s; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::X ] ]; }
'''
setup=r"""LocalH2 { testDataSetupSqls: [ 'drop table if exists T cascade;', 'drop table if exists F cascade;', 'create table T(ID int primary key, N varchar(20), K int, Q double, X int, FK int);', 'create table F(ID int primary key, K int);', 'insert into T values(1,\'a\',1,1.5,10,1);', 'insert into T values(2,\'b\',1,2.5,10,2);', 'insert into T values(3,\'c\',2,3.5,30,1);', 'insert into T values(4,\'d\',2,4.5,31,2);', 'insert into T values(5,\'a\',3,5.5,50,2);', 'insert into F values(1,100);', 'insert into F values(2,200);' ]; }"""
q="|t::C.all()->project([x|$x.e, x|$x.d.v], ['k', 's'])->from(t::M, t::RT)"
def m(main,e,join): return 'Mapping t::M\n(\n  t::C: Relational { ~mainTable [t::DB]%s  e: [t::DB]%s, d: [t::DB]@%s }\n  t::D: Relational { ~mainTable [t::DB]F  v: [t::DB]F.K }\n)'%(main,e,join)
again={'none':'', 'join-of-another-table':'Table U (ID INTEGER PRIMARY KEY)\n  Join J(U.ID = F.ID)', 'join-the-other-way':'Join J(F.ID = T.K)'}
lite,engine=open(sys.argv[1],'w'),open(sys.argv[2],'w')
for a,db in again.items():
    for n,(main,e,j) in {'by-the-view':('V','V.id','VF'),'plain-from-its-table':('T','T.ID','PF'),'from-its-table':('T','T.ID','VF'),'joined-view':('W','W.id','WF')}.items():
        x=T%(a+'-'+n,q,db,m(main,e,j),'%s','%s')
        lite.write((x%('DuckDB; specification: DuckDB { path: \'\'; }','Test')).replace('t::','r::'))
        engine.write(x%('H2; specification: '+setup,'DefaultH2'))
