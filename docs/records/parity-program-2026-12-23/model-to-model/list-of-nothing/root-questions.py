# root-questions.py <folder>: a function of all the values a query reads (a query's root), of some values and of none,
# asked of legend-engine itself over tables. It writes j.pure and args for
#   bazel run --jobs=2 //tools/engine-runner:testable -- <folder>/j.pure $(cat <folder>/args) --report=<f> --dump=<dir>
# (and the same with <folder>/let.pure and <folder>/let-args: each list held in a let, then asked)
# Ann (id 1) has two orders and a firm; Bob (id 2) has no orders and no age; Cy (id 3) has no firm.
# legend-engine answers none of them (run 2027-01-01, answers.txt): its test runner cannot write one value read from
# tables. The same questions are asked of lite in core/src/test/resources/use-cases/list-of-nothing.txt (OneT/root*).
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
of=lambda who,read: 's::P.all()->filter(p|$p.id == %d)%s'%(who,read)
Q={}
for name,read in [('sum','.orders.qty->sum()'),('plus','.orders.qty->plus()'),('times','.orders.qty->times()'),
                  ('textplus','.orders.item->plus()'),('joinbare','.orders.item->joinStrings()'),
                  ('join',".orders.item->joinStrings(',')"),('joinpre',".orders.item->joinStrings('[', ',', ']')"),
                  ('and','.orders->map(o|$o.qty > 1)->and()'),('or','.orders->map(o|$o.qty > 1)->or()'),
                  ('max','.orders.qty->max()'),('size','.orders.qty->size()')]:
    Q[name+'Some']=of(1,read); Q[name+'None']=of(2,read)
Q['oneSumSome']=of(1,'.age->sum()'); Q['oneSumNone']=of(2,'.age->sum()')
Q['oneTextSome']=of(1,'.firm.city->plus()'); Q['oneTextNone']=of(3,'.firm.city->plus()')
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
# the same lists held in a let and then asked, as functions with a test each: let.pure and let-args
held=lambda who,read: "let q = s::P.all()->filter(p|$p.id == %d).orders.%s->from(s::M, s::R);\n  $q->%s;"%(who,read[0],read[1])
LET={'letSumNone':('Integer[1]',held(2,('qty','sum()')),'-7'),'letSumSome':('Integer[1]',held(1,('qty','sum()')),'-7'),
     'letTextNone':('String[1]',held(2,('item','plus()')),"'zz'"),'letJoinNone':('String[1]',held(2,('item',"joinStrings(',')")),"'zz'"),
     'letTimesNone':('Integer[1]',held(2,('qty','times()')),'-7')}
fs=[];largs=[]
for n,(ty,body,exp) in LET.items():
    fs.append('function demo::%s(): %s\n{\n  %s\n}\n{\n  t | %s() => %s;\n}\n'%(n,ty,body,n,exp))
    largs.append('--testable=demo::%s__%s_'%(n,ty.replace('[','_').replace(']','')))
open(P+'let.pure','w').write((MODEL%', '.join("'%s;'"%d for d in ddl)).replace('###Pure\n','###Pure\n'+''.join(fs),1))
open(P+'let-args','w').write(' '.join(largs)); print(len(largs),'questions of a list held in a let')
