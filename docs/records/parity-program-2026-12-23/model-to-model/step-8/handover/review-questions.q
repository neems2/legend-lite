The third review of the made objects that read their list's owner: an owner mapped by a union of tables, a function inside a function that tests against a list of the item, a list written in place inside a function, a joined text of a list read once for each value of another.
@@seed TWk
PE|1|Ann|1
PE|2|Bob|null
ORD|11|1|pen|2
ORD|12|1|ink|1
TG|1|x0
TG|1|y0
TG|2|x1
AL|1|z0
OT|11|ipen
OT|12|iink
OT|12|iink2
PT|21|11|nib
PT|22|11|cap
PT|23|12|jar
PTG|21|pnib
PTG|23|pjar
FM|1|Acme
FT|1|f1
FT|1|f2
@@model TWk
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,a=$o.tags)) } 
  *ask::S[u]: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(s1,s2) }
  ask::S[s1]: Relational { ~filter [ask::DB]F1 ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  ask::S[s2]: Relational { ~filter [ask::DB]F2 ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  *ask::SO[o]: Relational { ~primaryKey ([ask::DB]ORD.ID) ~mainTable [ask::DB]ORD id: [ask::DB]ORD.ID, item: [ask::DB]ORD.ITEM, qty: [ask::DB]ORD.QTY, tags: [ask::DB]@OT | OT.V, parts[p]: [ask::DB]@OP }
  *ask::SP[p]: Relational { ~primaryKey ([ask::DB]PT.ID) ~mainTable [ask::DB]PT p: [ask::DB]PT.P, tags: [ask::DB]@PTT | PTG.V }
  *ask::SF[f]: Relational { ~primaryKey ([ask::DB]FM.ID) ~mainTable [ask::DB]FM name: [ask::DB]FM.NAME, tags: [ask::DB]@FTT | FT.V }
)
###Relational
Database ask::DB ( Filter F1(PE.ID = 1) Filter F2(PE.ID > 1) Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20), FID INTEGER) Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(20), QTY INTEGER) Table TG (PID INTEGER, V VARCHAR(20)) Table AL (PID INTEGER, V VARCHAR(20)) Table OT (OID INTEGER, V VARCHAR(20)) Table PT (ID INTEGER PRIMARY KEY, OID INTEGER, P VARCHAR(20)) Table PTG (PID INTEGER, V VARCHAR(20)) Table FM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20)) Table FT (FID INTEGER, V VARCHAR(20))
 Join PO (PE.ID = ORD.PID) Join PT (PE.ID = TG.PID) Join PA (PE.ID = AL.PID) Join PF (PE.FID = FM.ID) Join OT (ORD.ID = OT.OID) Join OP (ORD.ID = PT.OID) Join PTT (PT.ID = PTG.PID) Join FTT (FM.ID = FT.FID) )
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ] ]; }
@@q TWk f ask::RT
ask::T.all()->graphFetch(#{ask::T{k}}#)->serialize(#{ask::T{k}}#)
@@seed TW3
PE|1|Ann|1
PE|2|Bob|null
ORD|11|1|pen|2
ORD|12|1|ink|1
TG|1|x0
TG|1|y0
TG|2|x1
AL|1|z0
OT|11|ipen
OT|12|iink
OT|12|iink2
PT|21|11|nib
PT|22|11|cap
PT|23|12|jar
PTG|21|pnib
PTG|23|pjar
FM|1|Acme
FT|1|f1
FT|1|f2
@@model TW3
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item+$src.first)) } 
  *ask::S[u]: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(s1,s2) }
  ask::S[s1]: Relational { ~filter [ask::DB]F1 ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  ask::S[s2]: Relational { ~filter [ask::DB]F2 ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  *ask::SO[o]: Relational { ~primaryKey ([ask::DB]ORD.ID) ~mainTable [ask::DB]ORD id: [ask::DB]ORD.ID, item: [ask::DB]ORD.ITEM, qty: [ask::DB]ORD.QTY, tags: [ask::DB]@OT | OT.V, parts[p]: [ask::DB]@OP }
  *ask::SP[p]: Relational { ~primaryKey ([ask::DB]PT.ID) ~mainTable [ask::DB]PT p: [ask::DB]PT.P, tags: [ask::DB]@PTT | PTG.V }
  *ask::SF[f]: Relational { ~primaryKey ([ask::DB]FM.ID) ~mainTable [ask::DB]FM name: [ask::DB]FM.NAME, tags: [ask::DB]@FTT | FT.V }
)
###Relational
Database ask::DB ( Filter F1(PE.ID = 1) Filter F2(PE.ID > 1) Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20), FID INTEGER) Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(20), QTY INTEGER) Table TG (PID INTEGER, V VARCHAR(20)) Table AL (PID INTEGER, V VARCHAR(20)) Table OT (OID INTEGER, V VARCHAR(20)) Table PT (ID INTEGER PRIMARY KEY, OID INTEGER, P VARCHAR(20)) Table PTG (PID INTEGER, V VARCHAR(20)) Table FM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20)) Table FT (FID INTEGER, V VARCHAR(20))
 Join PO (PE.ID = ORD.PID) Join PT (PE.ID = TG.PID) Join PA (PE.ID = AL.PID) Join PF (PE.FID = FM.ID) Join OT (ORD.ID = OT.OID) Join OP (ORD.ID = PT.OID) Join PTT (PT.ID = PTG.PID) Join FTT (FM.ID = FT.FID) )
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ] ]; }
@@q TW3 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i}}}#)->serialize(#{ask::T{k,l{i}}}#)
@@model JW3
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item+$src.first)) } 
)
###Relational
Database ask::DB ()
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ], ModelStore: [ json: #{ JsonModelConnection { class: ask::S; url: 'data:application/json,[{"id":1,"first":"Ann","tags":["x0","y0"],"alt":["z0"],"orders":[{"id":11,"item":"pen","qty":2,"tags":["ipen"],"parts":[{"p":"nib","tags":["pnib"]},{"p":"cap","tags":[]}]},{"id":12,"item":"ink","qty":1,"tags":["iink","iink2"],"parts":[{"p":"jar","tags":["pjar"]}]}],"firm":{"name":"Acme","tags":["f1","f2"]}},{"id":2,"first":"Bob","tags":["x1","y1"],"alt":["z1"],"orders":[]}]'; } }# ] ]; }
@@q JW3 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i}}}#)->serialize(#{ask::T{k,l{i}}}#)
@@seed TW8
PE|1|Ann|1
PE|2|Bob|null
ORD|11|1|pen|2
ORD|12|1|ink|1
TG|1|x0
TG|1|y0
TG|2|x1
AL|1|z0
OT|11|ipen
OT|12|iink
OT|12|iink2
PT|21|11|nib
PT|22|11|cap
PT|23|12|jar
PTG|21|pnib
PTG|23|pjar
FM|1|Acme
FT|1|f1
FT|1|f2
@@model TW8
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src } *ask::L: Pure { ~src ask::S i: $src.first, one: $src.tags->joinStrings(',') }
  *ask::S[u]: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(s1,s2) }
  ask::S[s1]: Relational { ~filter [ask::DB]F1 ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  ask::S[s2]: Relational { ~filter [ask::DB]F2 ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  *ask::SO[o]: Relational { ~primaryKey ([ask::DB]ORD.ID) ~mainTable [ask::DB]ORD id: [ask::DB]ORD.ID, item: [ask::DB]ORD.ITEM, qty: [ask::DB]ORD.QTY, tags: [ask::DB]@OT | OT.V, parts[p]: [ask::DB]@OP }
  *ask::SP[p]: Relational { ~primaryKey ([ask::DB]PT.ID) ~mainTable [ask::DB]PT p: [ask::DB]PT.P, tags: [ask::DB]@PTT | PTG.V }
  *ask::SF[f]: Relational { ~primaryKey ([ask::DB]FM.ID) ~mainTable [ask::DB]FM name: [ask::DB]FM.NAME, tags: [ask::DB]@FTT | FT.V }
)
###Relational
Database ask::DB ( Filter F1(PE.ID = 1) Filter F2(PE.ID > 1) Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20), FID INTEGER) Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(20), QTY INTEGER) Table TG (PID INTEGER, V VARCHAR(20)) Table AL (PID INTEGER, V VARCHAR(20)) Table OT (OID INTEGER, V VARCHAR(20)) Table PT (ID INTEGER PRIMARY KEY, OID INTEGER, P VARCHAR(20)) Table PTG (PID INTEGER, V VARCHAR(20)) Table FM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20)) Table FT (FID INTEGER, V VARCHAR(20))
 Join PO (PE.ID = ORD.PID) Join PT (PE.ID = TG.PID) Join PA (PE.ID = AL.PID) Join PF (PE.FID = FM.ID) Join OT (ORD.ID = OT.OID) Join OP (ORD.ID = PT.OID) Join PTT (PT.ID = PTG.PID) Join FTT (FM.ID = FT.FID) )
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ] ]; }
@@q TW8 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,one}}}#)->serialize(#{ask::T{k,l{i,one}}}#)
@@model JW8
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src } *ask::L: Pure { ~src ask::S i: $src.first, one: $src.tags->joinStrings(',') }
)
###Relational
Database ask::DB ()
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ], ModelStore: [ json: #{ JsonModelConnection { class: ask::S; url: 'data:application/json,[{"id":1,"first":"Ann","tags":["x0","y0"],"alt":["z0"],"orders":[{"id":11,"item":"pen","qty":2,"tags":["ipen"],"parts":[{"p":"nib","tags":["pnib"]},{"p":"cap","tags":[]}]},{"id":12,"item":"ink","qty":1,"tags":["iink","iink2"],"parts":[{"p":"jar","tags":["pjar"]}]}],"firm":{"name":"Acme","tags":["f1","f2"]}},{"id":2,"first":"Bob","tags":["x1","y1"],"alt":["z1"],"orders":[]}]'; } }# ] ]; }
@@q JW8 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,one}}}#)->serialize(#{ask::T{k,l{i,one}}}#)
@@model JR14
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,a=$src.orders->filter(z|$z.parts->exists(p|$p.p->in($o.parts.p))).item)) } 
)
###Relational
Database ask::DB ()
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ], ModelStore: [ json: #{ JsonModelConnection { class: ask::S; url: 'data:application/json,[{"id":1,"first":"Ann","tags":["x0","y0"],"alt":["z0"],"orders":[{"id":11,"item":"pen","qty":2,"tags":["ipen"],"parts":[{"p":"nib","tags":["pnib"]},{"p":"cap","tags":[]}]},{"id":12,"item":"ink","qty":1,"tags":["iink","iink2"],"parts":[{"p":"jar","tags":["pjar"]}]}],"firm":{"name":"Acme","tags":["f1","f2"]}},{"id":2,"first":"Bob","tags":["x1","y1"],"alt":["z1"],"orders":[]}]'; } }# ] ]; }
@@q JR14 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,a}}}#)->serialize(#{ask::T{k,l{i,a}}}#)
@@seed TR14
PE|1|Ann|1
PE|2|Bob|null
ORD|11|1|pen|2
ORD|12|1|ink|1
TG|1|x0
TG|1|y0
TG|2|x1
AL|1|z0
OT|11|ipen
OT|12|iink
OT|12|iink2
PT|21|11|nib
PT|22|11|cap
PT|23|12|jar
PTG|21|pnib
PTG|23|pjar
FM|1|Acme
FT|1|f1
FT|1|f2
@@model TR14
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,a=$src.orders->filter(z|$z.parts->exists(p|$p.p->in($o.parts.p))).item)) } 
  *ask::S[s]: Relational { ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  *ask::SO[o]: Relational { ~primaryKey ([ask::DB]ORD.ID) ~mainTable [ask::DB]ORD id: [ask::DB]ORD.ID, item: [ask::DB]ORD.ITEM, qty: [ask::DB]ORD.QTY, tags: [ask::DB]@OT | OT.V, parts[p]: [ask::DB]@OP }
  *ask::SP[p]: Relational { ~primaryKey ([ask::DB]PT.ID) ~mainTable [ask::DB]PT p: [ask::DB]PT.P, tags: [ask::DB]@PTT | PTG.V }
  *ask::SF[f]: Relational { ~primaryKey ([ask::DB]FM.ID) ~mainTable [ask::DB]FM name: [ask::DB]FM.NAME, tags: [ask::DB]@FTT | FT.V }
)
###Relational
Database ask::DB ( Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20), FID INTEGER) Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(20), QTY INTEGER) Table TG (PID INTEGER, V VARCHAR(20)) Table AL (PID INTEGER, V VARCHAR(20)) Table OT (OID INTEGER, V VARCHAR(20)) Table PT (ID INTEGER PRIMARY KEY, OID INTEGER, P VARCHAR(20)) Table PTG (PID INTEGER, V VARCHAR(20)) Table FM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20)) Table FT (FID INTEGER, V VARCHAR(20))
 Join PO (PE.ID = ORD.PID) Join PT (PE.ID = TG.PID) Join PA (PE.ID = AL.PID) Join PF (PE.FID = FM.ID) Join OT (ORD.ID = OT.OID) Join OP (ORD.ID = PT.OID) Join PTT (PT.ID = PTG.PID) Join FTT (FM.ID = FT.FID) )
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ] ]; }
@@q TR14 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,a}}}#)->serialize(#{ask::T{k,l{i,a}}}#)
@@model JP9
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,a=$o.parts->map(z|[$z.p,$src.first]))) } 
)
###Relational
Database ask::DB ()
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ], ModelStore: [ json: #{ JsonModelConnection { class: ask::S; url: 'data:application/json,[{"id":1,"first":"Ann","tags":["x0","y0"],"alt":["z0"],"orders":[{"id":11,"item":"pen","qty":2,"tags":["ipen"],"parts":[{"p":"nib","tags":["pnib"]},{"p":"cap","tags":[]}]},{"id":12,"item":"ink","qty":1,"tags":["iink","iink2"],"parts":[{"p":"jar","tags":["pjar"]}]}],"firm":{"name":"Acme","tags":["f1","f2"]}},{"id":2,"first":"Bob","tags":["x1","y1"],"alt":["z1"],"orders":[]}]'; } }# ] ]; }
@@q JP9 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,a}}}#)->serialize(#{ask::T{k,l{i,a}}}#)
@@seed TP9
PE|1|Ann|1
PE|2|Bob|null
ORD|11|1|pen|2
ORD|12|1|ink|1
TG|1|x0
TG|1|y0
TG|2|x1
AL|1|z0
OT|11|ipen
OT|12|iink
OT|12|iink2
PT|21|11|nib
PT|22|11|cap
PT|23|12|jar
PTG|21|pnib
PTG|23|pjar
FM|1|Acme
FT|1|f1
FT|1|f2
@@model TP9
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,a=$o.parts->map(z|[$z.p,$src.first]))) } 
  *ask::S[s]: Relational { ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  *ask::SO[o]: Relational { ~primaryKey ([ask::DB]ORD.ID) ~mainTable [ask::DB]ORD id: [ask::DB]ORD.ID, item: [ask::DB]ORD.ITEM, qty: [ask::DB]ORD.QTY, tags: [ask::DB]@OT | OT.V, parts[p]: [ask::DB]@OP }
  *ask::SP[p]: Relational { ~primaryKey ([ask::DB]PT.ID) ~mainTable [ask::DB]PT p: [ask::DB]PT.P, tags: [ask::DB]@PTT | PTG.V }
  *ask::SF[f]: Relational { ~primaryKey ([ask::DB]FM.ID) ~mainTable [ask::DB]FM name: [ask::DB]FM.NAME, tags: [ask::DB]@FTT | FT.V }
)
###Relational
Database ask::DB ( Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20), FID INTEGER) Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(20), QTY INTEGER) Table TG (PID INTEGER, V VARCHAR(20)) Table AL (PID INTEGER, V VARCHAR(20)) Table OT (OID INTEGER, V VARCHAR(20)) Table PT (ID INTEGER PRIMARY KEY, OID INTEGER, P VARCHAR(20)) Table PTG (PID INTEGER, V VARCHAR(20)) Table FM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20)) Table FT (FID INTEGER, V VARCHAR(20))
 Join PO (PE.ID = ORD.PID) Join PT (PE.ID = TG.PID) Join PA (PE.ID = AL.PID) Join PF (PE.FID = FM.ID) Join OT (ORD.ID = OT.OID) Join OP (ORD.ID = PT.OID) Join PTT (PT.ID = PTG.PID) Join FTT (FM.ID = FT.FID) )
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ] ]; }
@@q TP9 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,a}}}#)->serialize(#{ask::T{k,l{i,a}}}#)
@@model JP29
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,one=$o.parts->map(z|$src.tags)->joinStrings(','))) } 
)
###Relational
Database ask::DB ()
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ], ModelStore: [ json: #{ JsonModelConnection { class: ask::S; url: 'data:application/json,[{"id":1,"first":"Ann","tags":["x0","y0"],"alt":["z0"],"orders":[{"id":11,"item":"pen","qty":2,"tags":["ipen"],"parts":[{"p":"nib","tags":["pnib"]},{"p":"cap","tags":[]}]},{"id":12,"item":"ink","qty":1,"tags":["iink","iink2"],"parts":[{"p":"jar","tags":["pjar"]}]}],"firm":{"name":"Acme","tags":["f1","f2"]}},{"id":2,"first":"Bob","tags":["x1","y1"],"alt":["z1"],"orders":[]}]'; } }# ] ]; }
@@q JP29 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,one}}}#)->serialize(#{ask::T{k,l{i,one}}}#)
@@seed TP29
PE|1|Ann|1
PE|2|Bob|null
ORD|11|1|pen|2
ORD|12|1|ink|1
TG|1|x0
TG|1|y0
TG|2|x1
AL|1|z0
OT|11|ipen
OT|12|iink
OT|12|iink2
PT|21|11|nib
PT|22|11|cap
PT|23|12|jar
PTG|21|pnib
PTG|23|pjar
FM|1|Acme
FT|1|f1
FT|1|f2
@@model TP29
###Pure
Class ask::S { id: Integer[1]; first: String[1]; firm: ask::SF[0..1]; orders: ask::SO[*]; tags: String[*]; alt: String[*]; full(){$this.first+'!'}:String[1]; items(){$this.orders.item}:String[*]; }
Class ask::SF { name: String[1]; tags: String[*]; }
Class ask::SO { id: Integer[1]; item: String[1]; qty: Integer[1]; tags: String[*]; parts: ask::SP[*]; }
Class ask::SP { p: String[1]; tags: String[*]; }
Class ask::W { item: String[1]; own: String[0..1]; all: String[*]; os: ask::SO[*]; ps: ask::SP[*]; f: ask::SF[0..1]; ws: ask::W[*]; }
Class ask::N { v: String[1]; }
Class ask::X { a: String[*]; b: String[1]; ns: ask::N[*]; }
Class ask::L { i: String[1]; a: String[*]; ns: ask::N[*]; x: ask::X[0..1]; m: ask::X[*]; one: String[0..1]; d(){$this.i+'/'+$this.one->toOne()}:String[1]; }
Class ask::T { k: Integer[1]; l: ask::L[*]; }
###Mapping
Mapping ask::M
(
  *ask::T: Pure { ~src ask::S k: $src.id, l: $src.orders->map(o|^ask::L(i=$o.item,one=$o.parts->map(z|$src.tags)->joinStrings(','))) } 
  *ask::S[s]: Relational { ~primaryKey ([ask::DB]PE.ID) ~mainTable [ask::DB]PE id: [ask::DB]PE.ID, first: [ask::DB]PE.FI, tags: [ask::DB]@PT | TG.V, alt: [ask::DB]@PA | AL.V, orders[o]: [ask::DB]@PO, firm[f]: [ask::DB]@PF }
  *ask::SO[o]: Relational { ~primaryKey ([ask::DB]ORD.ID) ~mainTable [ask::DB]ORD id: [ask::DB]ORD.ID, item: [ask::DB]ORD.ITEM, qty: [ask::DB]ORD.QTY, tags: [ask::DB]@OT | OT.V, parts[p]: [ask::DB]@OP }
  *ask::SP[p]: Relational { ~primaryKey ([ask::DB]PT.ID) ~mainTable [ask::DB]PT p: [ask::DB]PT.P, tags: [ask::DB]@PTT | PTG.V }
  *ask::SF[f]: Relational { ~primaryKey ([ask::DB]FM.ID) ~mainTable [ask::DB]FM name: [ask::DB]FM.NAME, tags: [ask::DB]@FTT | FT.V }
)
###Relational
Database ask::DB ( Table PE (ID INTEGER PRIMARY KEY, FI VARCHAR(20), FID INTEGER) Table ORD (ID INTEGER PRIMARY KEY, PID INTEGER, ITEM VARCHAR(20), QTY INTEGER) Table TG (PID INTEGER, V VARCHAR(20)) Table AL (PID INTEGER, V VARCHAR(20)) Table OT (OID INTEGER, V VARCHAR(20)) Table PT (ID INTEGER PRIMARY KEY, OID INTEGER, P VARCHAR(20)) Table PTG (PID INTEGER, V VARCHAR(20)) Table FM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20)) Table FT (FID INTEGER, V VARCHAR(20))
 Join PO (PE.ID = ORD.PID) Join PT (PE.ID = TG.PID) Join PA (PE.ID = AL.PID) Join PF (PE.FID = FM.ID) Join OT (ORD.ID = OT.OID) Join OP (ORD.ID = PT.OID) Join PTT (PT.ID = PTG.PID) Join FTT (FM.ID = FT.FID) )
###Connection
RelationalDatabaseConnection ask::C { store: ask::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
###Runtime
Runtime ask::RT { mappings: [ ask::M ]; connections: [ ask::DB: [ c: ask::C ] ]; }
@@q TP29 f ask::RT
ask::T.all()->graphFetch(#{ask::T{k,l{i,one}}}#)->serialize(#{ask::T{k,l{i,one}}}#)
