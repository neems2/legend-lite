import sys
T='''=== %s
#Q %s
###Pure
Class t::C { e: Integer[0..1]; }
Association t::A { s: t::C[*]; r: t::C[*]; }
###Relational
Database t::DB
(
  Table T (ID INTEGER PRIMARY KEY, N VARCHAR(20), K INTEGER, Q DOUBLE, X INTEGER, FK INTEGER)
  Table F (ID INTEGER PRIMARY KEY, K INTEGER)
  Join TF(T.FK = F.ID)
  Join TF2(T.ID = F.ID)
  Join FF(F.K = {target}.ID)
  Join TT(T.FK = {target}.ID)
)
###Mapping
%s
###Connection
RelationalDatabaseConnection t::X { store: t::DB; type: %s; auth: %s; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::X ] ]; }
'''
setup=r"""LocalH2 { testDataSetupSqls: [ 'drop table if exists T cascade;', 'drop table if exists F cascade;', 'create table T(ID int primary key, N varchar(20), K int, Q double, X int, FK int);', 'create table F(ID int primary key, K int);', 'insert into T values(1,\'a\',1,1.5,10,1);', 'insert into T values(2,\'b\',1,2.5,10,2);', 'insert into T values(3,\'c\',2,3.5,30,1);', 'insert into T values(4,\'d\',2,4.5,31,2);', 'insert into T values(5,\'a\',3,5.5,50,2);', 'insert into F values(1,100);', 'insert into F values(2,200);' ]; }"""
q="|t::C.all()->project([x|$x.e, x|$x.r.e], ['k', 's'])->from(t::M, t::RT)"
sets='t::C[s0]: Relational { ~mainTable [t::DB]F  e: [t::DB]F.K }\n  *t::C[s1]: Relational { ~mainTable [t::DB]T  e: [t::DB]T.ID%s }'
two='r[s1, s0]: [t::DB]@TF, r[s1, s0]: [t::DB]@TF2, s[s0, s1]: [t::DB]@TF, s[s0, s1]: [t::DB]@TF2'
def assoc(l): return 't::A: Relational { AssociationMapping ( %s ) }'%l
inc='Mapping t::M0\n(\n  '+sets%''+'\n  %s\n)\nMapping t::M\n(\n  include mapping t::M0\n  %s\n)'
cases={
 'two-routes':'Mapping t::M\n(\n  '+sets%''+'\n  '+assoc(two)+'\n)',
 'one-route':'Mapping t::M\n(\n  '+sets%''+'\n  '+assoc('r[s1, s0]: [t::DB]@TF, s[s0, s1]: [t::DB]@TF')+'\n)',
 'included-routes':inc%(assoc(two),''),
 'own-unnamed-elsewhere':inc%(assoc(two),assoc('r: [t::DB]@FF, s: [t::DB]@FF')),
 'own-unnamed-here':inc%(assoc(two),assoc('r: [t::DB]@TT, s: [t::DB]@TT')),
 'one-included-own-unnamed-elsewhere':inc%(assoc('r[s1, s0]: [t::DB]@TF, s[s0, s1]: [t::DB]@TF'),assoc('r: [t::DB]@FF, s: [t::DB]@FF')),
 'line-unnamed-first':'Mapping t::M\n(\n  '+sets%', r: [t::DB]@TT, r[s0]: [t::DB]@TF'+'\n)',
 'line-unnamed-last':'Mapping t::M\n(\n  '+sets%', r[s0]: [t::DB]@TF, r: [t::DB]@TT'+'\n)',
}
lite,engine=open(sys.argv[1],'w'),open(sys.argv[2],'w')
for n,m in cases.items():
    lite.write((T%(n,q,m,"DuckDB; specification: DuckDB { path: ''; }",'Test')).replace('t::','r::'))
    engine.write(T%(n,q,m,'H2; specification: '+setup,'DefaultH2'))
