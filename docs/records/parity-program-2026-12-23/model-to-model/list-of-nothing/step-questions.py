# step-questions.py <folder>: the rows after a step from a query's root (a project and a groupBy of the objects a step
# reaches), asked of legend-engine itself over tables. It writes j.pure and args for
#   bazel run --jobs=2 //tools/engine-runner:testable -- <folder>/j.pure $(cat <folder>/args) --report=<f> --dump=<dir>
# Ann (id 1) has two orders and a firm; Bob (id 2) has no orders; Cy (id 3) has one order and no firm.
# legend-engine's answers are in answers.txt (run 2027-01-02). The same questions are asked of lite in
# core/src/test/resources/use-cases/list-of-nothing.txt (Own/step*).
import sys
P=sys.argv[1]+'/'
MODEL='''###Pure
Class s::P { id: Integer[1]; first: String[1]; age: Integer[0..1]; firm: s::F[0..1]; orders: s::O[*]; }
Class s::F { name: String[1]; city: String[1]; }
Class s::O { item: String[1]; qty: Integer[1]; }
###Relational
Database s::DB
(
  Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20) NOT NULL, AGE INTEGER, FN VARCHAR(20))
  Table FI (NAME VARCHAR(20) PRIMARY KEY, CITY VARCHAR(20) NOT NULL)
  Table ORD (PID INTEGER PRIMARY KEY, ITEM VARCHAR(20) PRIMARY KEY, QTY INTEGER NOT NULL)
  Join PF (PE.FN = FI.NAME)
  Join PO (PE.ID = ORD.PID)
)
###Mapping
Mapping s::M
(
  *s::P[p]: Relational { ~primaryKey ([s::DB]PE.ID) ~mainTable [s::DB]PE id: [s::DB]PE.ID, first: [s::DB]PE.FI, age: [s::DB]PE.AGE, firm[f]: [s::DB]@PF, orders[o]: [s::DB]@PO }
  *s::F[f]: Relational { ~primaryKey ([s::DB]FI.NAME) ~mainTable [s::DB]FI name: [s::DB]FI.NAME, city: [s::DB]FI.CITY }
  *s::O[o]: Relational { ~primaryKey ([s::DB]ORD.PID, [s::DB]ORD.ITEM) ~mainTable [s::DB]ORD item: [s::DB]ORD.ITEM, qty: [s::DB]ORD.QTY }
)
###Connection
RelationalDatabaseConnection s::C { store: s::DB; type: H2; specification: LocalH2 { testDataSetupSqls: [%s]; }; auth: DefaultH2; }
###Runtime
Runtime s::R { mappings: [ s::M ]; connections: [ s::DB: [ c: s::C ] ]; }
'''
ddl=['Drop Table If Exists PE','Drop Table If Exists FI','Drop Table If Exists ORD',
     'Create Table PE(ID INTEGER, FI VARCHAR(20), AGE INTEGER, FN VARCHAR(20))','Create Table FI(NAME VARCHAR(20), CITY VARCHAR(20))',
     'Create Table ORD(PID INTEGER, ITEM VARCHAR(20), QTY INTEGER)',
     "Insert into PE (ID, FI, AGE, FN) values (1, \\'Ann\\', 30, \\'Acme\\')","Insert into PE (ID, FI, AGE, FN) values (2, \\'Bob\\', null, \\'Bolt\\')",
     "Insert into PE (ID, FI, AGE, FN) values (3, \\'Cy\\', 12, null)",
     "Insert into FI (NAME, CITY) values (\\'Acme\\', \\'Rome\\')","Insert into FI (NAME, CITY) values (\\'Bolt\\', \\'Oslo\\')",
     "Insert into ORD (PID, ITEM, QTY) values (1, \\'pen\\', 2)","Insert into ORD (PID, ITEM, QTY) values (1, \\'ink\\', 1)",
     "Insert into ORD (PID, ITEM, QTY) values (3, \\'cup\\', 30)"]
Q={
 'stepProject': "s::P.all().orders->project([o|$o.item, o|$o.qty], ['item', 'qty'])",
 'stepColSpec': "s::P.all().orders->project(~[item: o|$o.item, qty: o|$o.qty])",
 'stepConst': "s::P.all().orders->project([o|1], ['one'])",
 'stepGroup': "s::P.all().orders->groupBy([o|$o.item], [agg(o|$o.qty, y|$y->sum())], ['item', 'total'])",
 'stepNone': "s::P.all()->filter(p|$p.id == 2).orders->project([o|$o.item], ['item'])",
 'stepToOne': "s::P.all().firm->project([f|$f.name], ['name'])",
 'ownerCols': "s::P.all()->project([p|$p.id, p|$p.orders.item], ['id', 'item'])",
}
svc=[];args=[]
for n,q in Q.items():
    svc.append('''Service demo::S_%s
{
  pattern: '/demo/%s';
  documentation: 'x';
  execution: Single { query: |%s; mapping: s::M; runtime: s::R; }
  testSuites: [ s_%s: { tests: [ t: { serializationFormat: PURE; asserts: [ a: EqualToJson #{ expected: ExternalFormat #{ contentType: 'application/json'; data: '[]'; }#; }# ] } ] } ]
}
'''%(n,n.lower(),q,n)); args.append('--testable=demo::S_'+n)
open(P+'j.pure','w').write(MODEL%', '.join("'%s;'"%d for d in ddl)+'###Service\n'+''.join(svc))
open(P+'args','w').write(' '.join(args)); print(len(args),'questions')
