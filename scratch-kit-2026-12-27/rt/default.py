import sys
T='''=== %s
#Q %s
###Pure
Class t::P { k: Integer[0..1]; r: t::Q[*]; f: t::F[0..1]; }
Class t::Q { s: String[0..1]; }
Class t::Q1 extends t::Q { }
Class t::Q2 extends t::Q { }
Class t::F { v: Integer[0..1]; }
Association t::PF { fs: t::F[*]; ps: t::P[*]; }
###Relational
Database t::DB
(
  Table T (ID INTEGER PRIMARY KEY, N VARCHAR(20), K INTEGER, Q DOUBLE, X INTEGER, FK INTEGER)
  Table F (ID INTEGER PRIMARY KEY, K INTEGER)
  Join TV(T.FK = V.I)
  Join TT(T.FK = {target}.ID)
  Join TF(T.FK = F.ID)
  Filter FF(F.K > 100)
  View V (I: T.ID, N: T.N, K: T.K)
)
###Mapping
Mapping t::M
(
  %s
)
###Connection
RelationalDatabaseConnection t::C { store: t::DB; type: %s; auth: %s; }
###Runtime
Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
'''
setup=r"""LocalH2 { testDataSetupSqls: [ 'drop table if exists T cascade;', 'drop table if exists F cascade;', 'create table T(ID int primary key, N varchar(20), K int, Q double, X int, FK int);', 'create table F(ID int primary key, K int);', 'insert into T values(1,\'a\',1,1.5,10,1);', 'insert into T values(2,\'b\',1,2.5,10,2);', 'insert into T values(3,\'c\',2,3.5,30,1);', 'insert into T values(4,\'d\',2,4.5,31,2);', 'insert into T values(5,\'a\',3,5.5,50,2);', 'insert into F values(1,100);', 'insert into F values(2,200);' ]; }"""
K="|t::P.all()->project([x|$x.k%s], ['k'%s])->from(t::M, t::RT)"
one=K%('','')
def two(p): return K%(', x|$x.'+p, ", 's'")
F="*t::F[f]: Relational { ~mainTable [t::DB]%sF v: [t::DB]F.K }"
Q="*t::Q[q]: Operation { meta::pure::router::operations::inheritance_OperationSetImplementation_1__SetImplementation_MANY_() }\n  *t::Q1[q1]: Relational { ~mainTable [t::DB]%s s: [t::DB]T.N }\n  *t::Q2[q2]: Relational { ~mainTable [t::DB]%s s: [t::DB]T.N }"
cases={
 'plain':(one,'*t::P: Relational { ~mainTable [t::DB]%sT k: [t::DB]T.ID }'),
 'join-column':(one,'*t::P: Relational { ~mainTable [t::DB]%sT k: [t::DB]@TF | F.K }'),
 'to-class':(two('f.v'),'*t::P: Relational { ~mainTable [t::DB]%sT k: [t::DB]T.ID, f: [t::DB]@TF }\n  '+F.replace('%s','')),
 'to-class-landing':(two('f.v'),'*t::P: Relational { ~mainTable [t::DB]T k: [t::DB]T.ID, f: [t::DB]@TF }\n  '+F),
 'filter-inner':(one,'*t::P: Relational { ~filter [t::DB](INNER)@TF | [t::DB]FF ~mainTable [t::DB]%sT k: [t::DB]T.ID }'),
 'filter-joins':(one,'*t::P: Relational { ~filter [t::DB]@TF | [t::DB]FF ~mainTable [t::DB]%sT k: [t::DB]T.ID }'),
 'association':(two('fs.v'),'*t::P: Relational { ~mainTable [t::DB]%sT k: [t::DB]T.ID }\n  '+F.replace('%s','')+'\n  t::PF: Relational { AssociationMapping ( fs: [t::DB]@TF, ps: [t::DB]@TF ) }'),
 'association-back':('|t::F.all()->project([x|$x.v, x|$x.ps.k], [\'k\', \'s\'])->from(t::M, t::RT)','*t::P: Relational { ~mainTable [t::DB]%sT k: [t::DB]T.ID }\n  '+F.replace('%s','')+'\n  t::PF: Relational { AssociationMapping ( fs: [t::DB]@TF, ps: [t::DB]@TF ) }'),
 'routes':(two('r.s'),'*t::P: Relational { ~mainTable [t::DB]%sT k: [t::DB]T.ID, r[q1]: [t::DB]@TT, r[q2]: [t::DB]@TT }\n  '+Q.replace('%s','T')),
 'routes-landing':(two('r.s'),'*t::P: Relational { ~mainTable [t::DB]T k: [t::DB]T.ID, r[q1]: [t::DB]@TT, r[q2]: [t::DB]@TT }\n  '+Q.replace('%s','%sT')),
 'groupby':(one,'*t::P: Relational { ~groupBy([t::DB]T.K) ~mainTable [t::DB]%sT k: [t::DB]T.K }'),
}
lite,engine=open(sys.argv[1],'w'),open(sys.argv[2],'w')
for n,(q,m) in cases.items():
    for s in ('','default.'):
        nm=n+('-default' if s else ''); mm=m.replace('%s',s)
        lite.write(T%(nm,q,mm,"DuckDB; specification: DuckDB { path: ''; }",'Test'))
        engine.write(T%(nm,q,mm,'H2; specification: '+setup,'DefaultH2'))
